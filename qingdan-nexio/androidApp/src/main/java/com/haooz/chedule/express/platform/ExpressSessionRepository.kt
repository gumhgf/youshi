// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express.platform

import android.content.Context
import com.haooz.chedule.express.platform.api.AppLog
import com.haooz.chedule.express.platform.api.PlatformAdapter
import com.haooz.chedule.express.platform.jd.JdAdapter
import com.haooz.chedule.express.platform.model.Credential
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.express.platform.model.PlatformLoginState
import com.haooz.chedule.express.platform.pdd.PddAdapter
import com.haooz.chedule.express.platform.pdd.PddAntiContent
import com.haooz.chedule.express.platform.sf.SfAdapter
import com.haooz.chedule.express.platform.taobao.TaobaoAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 四平台登录会话（0.8.x）。
 *
 * 对照 mashangqu 的 SessionRepository：去掉 Hilt（用 [ExpressCredentialStore] 直接构造）、
 * 去掉如意邻里（[Platform.entries] 只有四个），其余口径一致：
 * - 内存 [credentials] + 加密落盘，App 重启恢复；
 * - 启动时探测登录态，**串行错峰**（每平台间隔 200ms）降低风控压力；
 * - 10 分钟内不重复探测（手动刷新可 `force = true`）。
 *
 * 适配器实例是惰性单例——构造它们不发网络请求。
 */
class ExpressSessionRepository(context: Context) {

    private val appContext = context.applicationContext
    private val store = ExpressCredentialStore(appContext)

    /** 平台适配器（惰性，只构造一次）。 */
    private val adapters: Map<Platform, PlatformAdapter> by lazy {
        mapOf(
            Platform.SF to SfAdapter(),
            Platform.TAOBAO to TaobaoAdapter(),
            Platform.JD to JdAdapter(),
            Platform.PDD to PddAdapter(PddAntiContent(appContext)),
        )
    }

    private val _credentials = MutableStateFlow<Map<Platform, Credential>>(emptyMap())
    val credentials: StateFlow<Map<Platform, Credential>> = _credentials.asStateFlow()

    private val _loginStates = MutableStateFlow<Map<Platform, PlatformLoginState>>(emptyMap())
    val loginStates: StateFlow<Map<Platform, PlatformLoginState>> = _loginStates.asStateFlow()

    private val verifyMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 上次全量探测时间（10 分钟内不重复探测）。 */
    @Volatile
    private var lastVerifyAt = 0L

    init {
        restore()
    }

    /** 启动时从加密存储恢复。 */
    fun restore() {
        val restored = buildMap {
            for (p in Platform.entries) {
                store.load(p)?.let { put(p, it) }
            }
        }
        _credentials.value = restored
    }

    /** 取某个平台的 adapter（未登录时也可取，用于登录）。 */
    fun adapter(platform: Platform): PlatformAdapter? = adapters[platform]

    /**
     * 全平台登录态存活探测（串行错峰）。
     *
     * @param force true = 忽略 10 分钟节流（我的页手动刷新）
     */
    fun verifyAll(adapters: Map<Platform, PlatformAdapter>? = this.adapters, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastVerifyAt < 10 * 60_000) return
        lastVerifyAt = now
        scope.launch {
            verifyMutex.withLock {
                val creds = _credentials.value
                // 先用有无凭据占位，让 UI 立即知道未登录的平台
                _loginStates.value = Platform.entries.associateWith { p ->
                    _loginStates.value[p] ?: PlatformLoginState(p, loggedIn = false)
                }
                for (p in Platform.entries) {
                    val cred = creds[p] ?: continue
                    val adapter = adapters?.get(p) ?: continue
                    val alive = try {
                        adapter.checkAlive(cred)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        // 协程取消必须重抛：否则会被当成"登录失效"写进状态
                        throw e
                    } catch (e: Exception) {
                        AppLog.w("Session", "${p.label} checkAlive: ${e.message}")
                        false
                    }
                    _loginStates.value = _loginStates.value + (p to PlatformLoginState(
                        p,
                        loggedIn = alive,
                        needRelogin = !alive,
                        lastCheckAt = System.currentTimeMillis(),
                    ))
                    delay(200) // 错峰：降低多平台并发探测的风险
                }
            }
        }
    }

    fun invalidateLoginState(platform: Platform) {
        _loginStates.value = _loginStates.value - platform
    }

    /** 写入新凭据（登录成功后调用）。 */
    fun upsert(cred: Credential) {
        _credentials.value = _credentials.value + (cred.platform to cred)
        store.save(cred)
        invalidateLoginState(cred.platform)
        lastVerifyAt = 0L // 新凭据落库后，紧随其后的 verifyAll 必须真实探测
    }

    /** 退出登录。 */
    fun clear(platform: Platform) {
        _credentials.value = _credentials.value - platform
        store.clear(platform)
        invalidateLoginState(platform)
        lastVerifyAt = 0L
    }

    fun clearAll() {
        _credentials.value = emptyMap()
        store.clearAll()
        _loginStates.value = emptyMap()
        lastVerifyAt = 0L
    }
}
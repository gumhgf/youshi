// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.express.platform.ExpressSessionRepository
import com.haooz.chedule.express.platform.api.PlatformAdapter
import com.haooz.chedule.express.platform.model.Credential
import com.haooz.chedule.express.platform.model.IdentityCode
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.express.platform.model.PlatformError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 快递模块的界面控制器（0.8.x）：把四平台 adapter 的状态收敛成 Compose 可读的 State。
 *
 * 职责（只做编排，不做协议）：
 * - 身份码：各平台已登录的取码（[refreshCodes]），带 3 分钟节流；
 * - 登录态：复用 [ExpressSessionRepository] 的 StateFlow；
 * - 包裹刷新与本地仓库写入留给后续节点（[ExpressParcelPage] 现在用短信/手动数据）。
 */
class ExpressController(
    context: Context,
    private val scope: CoroutineScope,
) {
    val session = ExpressSessionRepository(context)

    /** 各平台身份码（成功取到的）。 */
    var codes by mutableStateOf<Map<Platform, IdentityCode>>(emptyMap()); private set
    /** 取码失败原因（按平台）。 */
    var codeErrors by mutableStateOf<Map<Platform, String>>(emptyMap()); private set
    var codesLoading by mutableStateOf(false); private set
    /** 淘宝菜鸟档案未建（waybill-5026）→ 提示去菜鸟激活。 */
    var needCainiaoActivate by mutableStateOf(false); private set

    private var lastRefreshAt = 0L

    /**
     * 刷新全部已登录平台的身份码。
     *
     * @param force false 时 30 秒内不重复拉（切页/回到前台自动调用）
     */
    fun refreshCodes(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastRefreshAt < 30_000) return
        lastRefreshAt = now
        val creds = session.credentials.value
        if (creds.isEmpty()) return
        scope.launch {
            codesLoading = true
            val ok = mutableMapOf<Platform, IdentityCode>()
            val err = mutableMapOf<Platform, String>()
            var activate = false
            for ((p, cred) in creds) {
                val adapter = session.adapter(p) ?: continue
                try {
                    ok[p] = withContext(Dispatchers.IO) { adapter.fetchIdentityCode(cred) }
                } catch (e: PlatformError.NeedActivate) {
                    activate = true
                    err[p] = e.message ?: "需要激活"
                } catch (e: PlatformError.NeedRelogin) {
                    err[p] = "登录已失效，请重新登录"
                } catch (e: Exception) {
                    err[p] = e.message ?: "取码失败"
                }
            }
            codes = ok
            codeErrors = err
            needCainiaoActivate = activate
            codesLoading = false
        }
    }

    fun dismissCainiaoActivate() {
        needCainiaoActivate = false
    }

    /** 登录入口（由各平台 UI 调用）：发码 / 验证码登录。 */
    suspend fun sendSmsCode(platform: Platform, phone: String): Result<Unit> =
        runCatching {
            val adapter = session.adapter(platform) ?: error("平台未接入")
            withContext(Dispatchers.IO) { adapter.sendSmsCode(phone) }
        }

    suspend fun loginWithSmsCode(platform: Platform, phone: String, sms: String): Result<Unit> =
        runCatching {
            val adapter = session.adapter(platform) ?: error("平台未接入")
            val cred = withContext(Dispatchers.IO) { adapter.loginWithSmsCode(phone, sms) }
            session.upsert(cred)
        }

    fun logout(platform: Platform) {
        session.clear(platform)
        codes = codes - platform
        codeErrors = codeErrors - platform
    }

    /** 该平台是否已登录。 */
    fun isLoggedIn(platform: Platform): Boolean = session.credentials.value.containsKey(platform)

    /** 是否有任一平台已登录。 */
    fun isLoggedInAny(): Boolean = session.credentials.value.isNotEmpty()
}
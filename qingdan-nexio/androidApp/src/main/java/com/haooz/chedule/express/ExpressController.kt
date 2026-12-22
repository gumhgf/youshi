// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.express.platform.ExpressSessionRepository
import com.haooz.chedule.express.platform.api.PlatformAdapter
import com.haooz.chedule.express.platform.model.Credential
import com.haooz.chedule.express.platform.model.ExpressDetail
import com.haooz.chedule.express.platform.model.ExpressItem
import com.haooz.chedule.express.platform.model.ExpressStatus
import com.haooz.chedule.express.platform.model.IdentityCode
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.express.platform.model.PlatformError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
    private val context: Context,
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
    /** 平台包裹（聚合四个平台，写入本地缓存后从库里读）。 */
    var parcels by mutableStateOf<List<ExpressParcel>>(emptyList()); private set
    var parcelsLoading by mutableStateOf(false); private set
    var parcelsErrors by mutableStateOf<Map<Platform, String>>(emptyMap()); private set

    private val repo = ExpressRepository(context)

    private var lastRefreshAt = 0L
    /** 上次拉包裹的时间（30 秒节流，与身份码同口径）。 */
    private var lastParcelRefreshAt = 0L
    /** 在途的包裹刷新（详情面板重新拉取时 join 等它完成，再自动重试详情）。 */
    private var parcelsRefreshJob: Job? = null

    /**
     * 本次刷新拉到的平台列表项（dedupeKey → 原始 [ExpressItem]）。
     *
     * 详情接口需要列表项的原始字段（淘宝 stationId/cpCode、拼多多 order_sn
     * 都只在 raw 里），本地缓存表不存 raw，所以内存里留一份映射；
     * 进程重启后只有缓存时用包裹字段重构 item，淘宝会降级、其余可查。
     */
    private val itemsByKey = mutableMapOf<String, ExpressItem>()

    /**
     * 详情内存缓存：运输中 60 秒、终态（已签收/过期）24 小时。
     * 上限 100 条，access-order LRU 淘汰最久未用，防长会话无限涨。
     */
    private data class CachedDetail(val detail: ExpressDetail, val at: Long, val terminal: Boolean)
    private val detailCache = object : LinkedHashMap<String, CachedDetail>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedDetail>) =
            size > 100
    }

    /** 详情面板商品图兜底：列表项的 imageUrl（详情 goodsImage 没有时用）。 */
    fun parcelImageUrl(parcel: ExpressParcel): String? =
        itemsByKey[parcel.dedupeKey]?.imageUrl?.takeIf { it.isNotBlank() }

    /** 面板初值用：缓存未过期直接给 Ok（不出骨架），过期/无缓存给 null。 */
    fun cachedDetail(parcel: ExpressParcel): DetailOutcome? {
        val cached = detailCache[parcel.dedupeKey] ?: return null
        val ttl = if (cached.terminal) 24 * 60 * 60_000L else 60_000L
        return if (System.currentTimeMillis() - cached.at < ttl) {
            DetailOutcome.Ok(cached.detail)
        } else {
            null
        }
    }

    sealed class DetailOutcome {
        data class Ok(val detail: ExpressDetail) : DetailOutcome()
        /**
         * 平台/数据本身不支持详情（京东无接口、顺丰无运单号、未登录等），面板明示原因。
         * [canRefresh] 为 true 时（淘宝缺列表 raw）面板挂「重新拉取」按钮：
         * 强制刷新包裹列表后自动重试一次详情；其余降级刷新也帮不上，不挂按钮。
         */
        data class Degraded(val reason: String, val canRefresh: Boolean = false) : DetailOutcome()
        /** 查询失败可重试。 */
        data class Failed(val reason: String) : DetailOutcome()
    }

    /**
     * 刷新全部已登录平台的身份码。
     *
     * @param force false 时 30 秒内不重复拉（切页/回到前台自动调用）
     */
    fun refreshCodes(force: Boolean = false) {
        // 防重入：已在取码时忽略（否则两个协程互相覆盖 codes）
        if (codesLoading) return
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
                } catch (e: kotlinx.coroutines.CancellationException) {
                    // 页面销毁/协程取消：必须重抛，否则会把取消当成失败写进错误态
                    codesLoading = false
                    throw e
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

    // ── 顺丰：极验四件套 → 发码；登录 ─────────────────────────────

    /** 顺丰发码（需先过极验滑块，gt 是四件套 JSON）。 */
    suspend fun sfSendSms(phone: String, gt: Map<String, String>?): Result<Unit> =
        runCatching {
            val adapter = session.adapter(Platform.SF)
            if (adapter !is com.haooz.chedule.express.platform.sf.SfAdapter) error("顺丰适配器未就绪")
            withContext(Dispatchers.IO) { adapter.sendSmsCode(phone, gt) }
        }

    suspend fun sfLogin(phone: String, sms: String): Result<Unit> =
        runCatching {
            val adapter = session.adapter(Platform.SF)
            if (adapter !is com.haooz.chedule.express.platform.sf.SfAdapter) error("顺丰适配器未就绪")
            val cred = withContext(Dispatchers.IO) { adapter.loginWithSmsCode(phone, sms) }
            session.upsert(cred)
        }

    // ── 京东：prepareSmsLogin → 滑块（WebView 截 vt）→ sendSmsWithVt → verifySmsCode ──

    /** 京东准备短信登录：返回滑块页 URL（需 WebView 加载并注入桥）。 */
    suspend fun jdPrepareSms(phone: String): Result<String> =
        runCatching {
            val adapter = session.adapter(Platform.JD)
            if (adapter !is com.haooz.chedule.express.platform.jd.JdAdapter) error("京东适配器未就绪")
            withContext(Dispatchers.IO) { adapter.prepareSmsLogin(phone) }
        }

    /** 京东滑块通过后发码（vt 由 WebView 截获）。 */
    suspend fun jdSendSmsWithVt(vt: String): Result<Unit> =
        runCatching {
            val adapter = session.adapter(Platform.JD)
            if (adapter !is com.haooz.chedule.express.platform.jd.JdAdapter) error("京东适配器未就绪")
            withContext(Dispatchers.IO) { adapter.sendSmsWithVt(vt) }
        }

    /** 京东提交短信验证码，换 pt_key/pin。 */
    suspend fun jdVerifySms(sms: String): Result<Unit> =
        runCatching {
            val adapter = session.adapter(Platform.JD)
            if (adapter !is com.haooz.chedule.express.platform.jd.JdAdapter) error("京东适配器未就绪")
            val cred = withContext(Dispatchers.IO) { adapter.verifySmsCode(sms) }
            session.upsert(cred)
        }

    /** 京东手动粘贴 Cookie（pt_key + pin），不校验直接落库（与 mashangqu 口径一致）。 */
    suspend fun jdLoginWithCookie(ptKey: String, pin: String): Result<Unit> =
        runCatching {
            val adapter = session.adapter(Platform.JD)
            if (adapter !is com.haooz.chedule.express.platform.jd.JdAdapter) error("京东适配器未就绪")
            val cred = withContext(Dispatchers.IO) { adapter.loginWithCookie(ptKey, pin) }
            session.upsert(cred)
        }

    // ── 淘宝：短信登录（可能多账号选择 / 风控页）──────────────────

    sealed class TbLoginOutcome {
        data object Done : TbLoginOutcome()
        data class NeedSelect(val accounts: List<com.haooz.chedule.express.platform.taobao.TbAccountOption>) : TbLoginOutcome()
        data class RiskCheck(val url: String) : TbLoginOutcome()
    }

    suspend fun tbSendSms(phone: String): Result<Unit> =
        runCatching {
            val adapter = session.adapter(Platform.TAOBAO) ?: error("平台未接入")
            withContext(Dispatchers.IO) { adapter.sendSmsCode(phone) }
        }

    suspend fun tbLogin(phone: String, sms: String): Result<TbLoginOutcome> =
        runCatching {
            val adapter = session.adapter(Platform.TAOBAO)
            if (adapter !is com.haooz.chedule.express.platform.taobao.TaobaoAdapter) error("淘宝适配器未就绪")
            when (val r = withContext(Dispatchers.IO) { adapter.smsLogin(phone, sms) }) {
                is com.haooz.chedule.express.platform.taobao.TaobaoAdapter.SmsLoginResult.Done -> {
                    session.upsert(r.cred); TbLoginOutcome.Done
                }
                is com.haooz.chedule.express.platform.taobao.TaobaoAdapter.SmsLoginResult.NeedSelect ->
                    TbLoginOutcome.NeedSelect(r.accounts)
                is com.haooz.chedule.express.platform.taobao.TaobaoAdapter.SmsLoginResult.RiskCheck ->
                    TbLoginOutcome.RiskCheck(r.url)
            }
        }

    /** 淘宝选账号后收尾。 */
    suspend fun tbSelectAccount(uniqId: String): Result<TbLoginOutcome> =
        runCatching {
            val adapter = session.adapter(Platform.TAOBAO)
            if (adapter !is com.haooz.chedule.express.platform.taobao.TaobaoAdapter) error("淘宝适配器未就绪")
            when (val r = withContext(Dispatchers.IO) { adapter.selectAccount(uniqId) }) {
                is com.haooz.chedule.express.platform.taobao.TaobaoAdapter.SelectResult.Done -> {
                    session.upsert(r.cred); TbLoginOutcome.Done
                }
                is com.haooz.chedule.express.platform.taobao.TaobaoAdapter.SelectResult.RiskCheck ->
                    TbLoginOutcome.RiskCheck(r.url)
            }
        }

    /** 淘宝风控页完成后用 WebView Cookie 收尾。 */
    suspend fun tbCompleteRiskCheck(cookieHeader: String): Result<Unit> =
        runCatching {
            val adapter = session.adapter(Platform.TAOBAO)
            if (adapter !is com.haooz.chedule.express.platform.taobao.TaobaoAdapter) error("淘宝适配器未就绪")
            val cred = withContext(Dispatchers.IO) { adapter.completeRiskCheck(cookieHeader) }
            session.upsert(cred)
        }

    // ── 拼多多：扫码登录 ────────────────────────────────────────

    /** 拼多多二维码客户端（懒构造，anti-content 依赖隐藏 WebView）。 */
    val pddQr: com.haooz.chedule.express.platform.pdd.PddQrClient by lazy {
        com.haooz.chedule.express.platform.pdd.PddQrClient(
            com.haooz.chedule.express.platform.pdd.PddAntiContent(context.applicationContext),
        )
    }

    /**
     * 刷新平台包裹（0.8.x）。
     *
     * 口径（对齐调研报告 §3.3.6 与用户定的「每页最多 3 次请求/平台」）：
     * - 只拉**第 1 页**（page=0），不做无限翻页；
     * - 每个平台独立 try：**一个平台失败不影响其它平台**（京东只有身份码，列表返回空）；
     * - 结果写入本地 `express_parcel` 表，UI 从库里读（离线可查）。
     *
     * 返回本次刷新的 [Job] 供调用方 join 等待（如详情面板重新拉取后自动重试详情）；
     * 已有刷新在途时返回在途的那个，节流/无凭据时返回已完成的 Job。
     */
    fun refreshParcels(force: Boolean = false): Job {
        parcelsRefreshJob?.takeIf { it.isActive }?.let { return it }
        // **先读缓存上屏**（离线可查、进页面不白屏）：网络失败时仍显示上次结果
        if (parcels.isEmpty()) parcels = repo.parcels()
        // 30 秒节流（与身份码同口径）：切页签/回到前台不重复打接口
        val nowMs = System.currentTimeMillis()
        if (!force && nowMs - lastParcelRefreshAt < 30_000) return Job().apply { complete() }
        val creds = session.credentials.value
        if (creds.isEmpty()) {
            parcels = repo.parcels()
            itemsByKey.clear()
            return Job().apply { complete() }
        }
        lastParcelRefreshAt = nowMs
        // 同步置 loading：join 的调用方与按钮禁用不依赖协程何时被调度
        parcelsLoading = true
        val job = scope.launch {
            try {
                val errs = mutableMapOf<Platform, String>()
                val freshKeys = mutableSetOf<String>()
                val succeeded = mutableSetOf<Platform>()
                for ((p, cred) in creds) {
                    val adapter = session.adapter(p) ?: continue
                    try {
                        val items = withContext(Dispatchers.IO) { adapter.fetchExpressList(cred, 0) }
                        val keyed = items.map { it ->
                            dedupeKeyOf(
                                p.name, it.trackingNo, it.pickupCode, it.station, itemId = it.id,
                            ) to it
                        }
                        keyed.forEach { (key, it) ->
                            itemsByKey[key] = it
                            freshKeys += key
                        }
                        withContext(Dispatchers.IO) {
                            keyed.forEach { (key, it) ->
                                repo.upsertParcel(
                                    ExpressParcel(
                                        dedupeKey = key,
                                        platform = p.name,
                                        trackingNo = it.trackingNo,
                                        pickupCode = it.pickupCode,
                                        station = it.station,
                                        status = it.status.toLocal(),
                                        carrier = p.label,
                                        goodsName = it.summary,
                                        arrivedAt = it.arrivedAt,
                                        rawUpdatedAt = System.currentTimeMillis(),
                                    ),
                                )
                            }
                        }
                        succeeded += p
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: PlatformError.NeedRelogin) {
                        errs[p] = "登录已失效"
                    } catch (e: Exception) {
                        errs[p] = e.message ?: "刷新失败"
                    }
                }
                // 每轮刷新后清理映射：成功平台只留本轮 keys（防旧包裹 raw 无限堆积），
                // 失败平台保留上次成功的映射（详情还能查），已登出平台的直接清掉。
                val failedNames = (creds.keys - succeeded).map { it.name }.toSet()
                itemsByKey.keys.retainAll { key ->
                    key in freshKeys || key.substringBefore('|') in failedNames
                }
                parcels = withContext(Dispatchers.IO) { repo.parcels() }
                parcelsErrors = errs
            } finally {
                parcelsLoading = false
            }
        }
        parcelsRefreshJob = job
        return job
    }

    /**
     * 平台包裹标已取 / 撤销（滑动或按钮触发）。
     *
     * 只改本地缓存的 status（不改服务端——平台没有"代取"接口），
     * 下次 refreshParcels 若服务端仍报 WAIT_PICKUP 会覆盖回来（如实：本地标记有有效期）。
     */
    fun markParcelPicked(parcel: ExpressParcel) {
        val next = if (parcel.status == ExpressParcelStatus.PICKED) {
            ExpressParcelStatus.WAIT_PICKUP
        } else {
            ExpressParcelStatus.PICKED
        }
        scope.launch {
            withContext(Dispatchers.IO) {
                repo.upsertParcel(parcel.copy(status = next, rawUpdatedAt = System.currentTimeMillis()))
                parcels = repo.parcels()
            }
        }
    }

    /**
     * 包裹详情懒加载（点卡打开面板时调）：缓存命中直接回，
     * 否则调对应平台 adapter 的 fetchDetail。凭据只经 session 取，不进日志。
     */
    suspend fun fetchParcelDetail(parcel: ExpressParcel, force: Boolean = false): DetailOutcome {
        val platform = Platform.entries.firstOrNull { it.name == parcel.platform }
            ?: return DetailOutcome.Degraded("该包裹没有可查的平台详情")
        if (platform == Platform.JD) return DetailOutcome.Degraded("京东暂不支持查轨迹，取件码在身份码页")
        if (parcel.trackingNo.isNullOrBlank()) {
            return DetailOutcome.Degraded(
                if (platform == Platform.SF) "顺丰校园件没有运单号，暂无轨迹" else "没有运单号，暂无轨迹",
            )
        }
        val terminal = parcel.status == ExpressParcelStatus.PICKED ||
            parcel.status == ExpressParcelStatus.TIMEOUT
        if (!force) {
            detailCache[parcel.dedupeKey]?.let { cached ->
                val ttl = if (cached.terminal) 24 * 60 * 60_000L else 60_000L
                if (System.currentTimeMillis() - cached.at < ttl) {
                    return DetailOutcome.Ok(cached.detail)
                }
            }
        }
        // 淘宝详情入参（stationId/cpCode）只在列表 raw 里；进程重启后 raw 没了，
        // 直接降级并挂重新拉取按钮（面板刷新列表后自动重试一次），
        // 不发注定失败的请求、也不报笼统的查询失败。
        if (platform == Platform.TAOBAO &&
            itemsByKey[parcel.dedupeKey]?.raw.isNullOrBlank()
        ) {
            return DetailOutcome.Degraded(
                "淘宝详情需要最新列表数据，点重新拉取试试",
                canRefresh = true,
            )
        }
        val cred = session.credentials.value[platform]
            ?: return DetailOutcome.Degraded("${platform.label}未登录，登录后可查轨迹")
        val adapter = session.adapter(platform)
            ?: return DetailOutcome.Degraded("${platform.label}暂不支持查轨迹")
        val item = itemsByKey[parcel.dedupeKey] ?: ExpressItem(
            id = parcel.dedupeKey,
            platform = platform,
            station = parcel.station,
            trackingNo = parcel.trackingNo,
            pickupCode = parcel.pickupCode,
            summary = parcel.goodsName,
            status = when (parcel.status) {
                ExpressParcelStatus.WAIT_PICKUP -> ExpressStatus.WAIT_PICKUP
                ExpressParcelStatus.IN_TRANSIT -> ExpressStatus.IN_TRANSIT
                ExpressParcelStatus.PICKED -> ExpressStatus.PICKED
                ExpressParcelStatus.TIMEOUT -> ExpressStatus.TIMEOUT
                ExpressParcelStatus.UNKNOWN -> ExpressStatus.UNKNOWN
            },
            arrivedAt = parcel.arrivedAt,
        )
        return try {
            val detail = withContext(Dispatchers.IO) { adapter.fetchDetail(cred, item) }
            if (detail == null) {
                DetailOutcome.Failed("轨迹查询失败，稍后再试")
            } else {
                detailCache[parcel.dedupeKey] =
                    CachedDetail(detail, System.currentTimeMillis(), terminal)
                DetailOutcome.Ok(detail)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: PlatformError.NeedRelogin) {
            DetailOutcome.Degraded("${platform.label}登录已失效，请重新登录")
        } catch (e: PlatformError.RateLimited) {
            DetailOutcome.Failed("查询太频繁，稍后再试")
        } catch (e: Exception) {
            DetailOutcome.Failed("轨迹查询失败，稍后再试")
        }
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

/**
 * 应用级常驻持有：页面退出销毁组合后控制器不丢（包裹/身份码/详情缓存都在内存），
 * 再进直接渲染缓存，首帧不重建。只常驻数据与状态，不常驻整页组合，内存量级
 * 为包裹列表+详情缓存（上限 100 条）。scope 独立于组合，刷新不因退出被取消；
 * context 只存 applicationContext，不持有 Activity。凭据仍走 session 加密存储。
 */
object ExpressControllerHolder {
    @Volatile private var instance: ExpressController? = null
    fun get(context: Context): ExpressController = instance ?: synchronized(this) {
        instance ?: ExpressController(
            context.applicationContext,
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        ).also { instance = it }
    }
}

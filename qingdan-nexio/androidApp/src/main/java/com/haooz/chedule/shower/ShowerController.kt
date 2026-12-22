package com.haooz.chedule.shower

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.shower.ble.BleInspection
import com.haooz.chedule.shower.ble.BleOpenResult
import com.haooz.chedule.shower.ble.BleSession
import com.haooz.chedule.shower.ble.ShowerBleController
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * 洗澡页的状态与操作（0.6.3）。
 *
 * 一条铁律：**任何可能开阀的请求发出之前，先把「我要控制哪台设备、用哪个账号」落盘**
 * （`store.pending(true, phone)` + `store.bleSession(session)`）。之后一切异常都只能
 * 「查询后确认」，绝不自动重发——开阀是会花钱、且设备侧有状态的动作。
 */
class ShowerController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val api = ShowerApi()
    private val store = ShowerStore(context)
    private val ble = ShowerBleController(context, api)
    private val scanner = ShowerScanner(context)

    private var auth: ShowerAuth? = store.auth()
    private var scanJob: Job? = null

    var loggedIn by mutableStateOf(auth != null); private set
    /** 手机号：登录前可在页面上直接编辑，登录成功后以服务端返回为准。 */
    var phone by mutableStateOf(store.phone())
    var secret by mutableStateOf("")
    var smsMode by mutableStateOf(true)
    var smsSeconds by mutableStateOf(0); private set
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    var isError by mutableStateOf(false); private set

    var devices by mutableStateOf(store.devices()); private set
    var selectedSn by mutableStateOf(store.selectedSn()); private set
    /** 云端/设备上确知有水在流。 */
    var active by mutableStateOf(false); private set
    /** 水是本人开的（能关、能结算）。 */
    var owner by mutableStateOf(false); private set
    var orderNo by mutableStateOf(""); private set
    /** 上一次控制结果未知（超时/中断）：此时**只能查询**，不能重发。 */
    var unknown by mutableStateOf(store.pending()); private set
    var confirming by mutableStateOf(false); private set

    /** 自动关停剩余秒数（0 = 未知）。由 [tick] 每秒刷新。 */
    var autoDisconSec by mutableStateOf(0); private set
    /** 常用设备（收藏，按显示顺序）。 */
    var favorites by mutableStateOf(store.favorites()); private set
    /** 绑定的寝室键（空 = 不筛选）。 */
    var boundRoom by mutableStateOf(store.boundRoom()); private set
    /** 账单列表（近 3 个月，0.8.0）。 */
    var bills by mutableStateOf<List<ShowerBill>>(emptyList()); private set
    /** 账单加载中 / 失败。 */
    var billsLoading by mutableStateOf(false); private set
    var billsError by mutableStateOf<String?>(null); private set
    /** 趋势时间范围（7天 / 本月）。 */
    var trendRange by mutableStateOf(TrendRange.LAST_7_DAYS)
    /** 已用水时长（秒）。 */
    var elapsedSec by mutableStateOf(0); private set

    var balance by mutableStateOf(store.cachedBalance()); private set
    var balanceError by mutableStateOf<String?>(null); private set
    var balanceUpdatedAt by mutableStateOf(store.balanceUpdatedAt()); private set

    var scanning by mutableStateOf(false); private set
    var scanCompleted by mutableStateOf(false); private set
    var nearby = mutableStateListOf<NearbyShower>()
    var scanError by mutableStateOf<String?>(null); private set

    val device: ShowerDevice? get() = devices.firstOrNull { it.sn == selectedSn }
    val validPhone: Boolean get() = phone.matches(Regex("1\\d{10}"))

    init {
        // 上次没结算完的交易：先把设备补回列表，界面才选得中。
        store.bleSession()?.let { session ->
            if (devices.none { it.sn == session.sn }) {
                devices = devices + ShowerDevice(session.sn, "当前用水设备", session.mac, bluetoothOnly = true)
            }
            selectedSn = session.sn
            active = !store.pending()
            owner = true
            orderNo = session.orderNo
        }
    }

    fun message(text: String) {
        message = text
        isError = true
    }

    fun clearMessage() {
        message = null
        isError = false
    }

    private fun action(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        clearMessage()
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is ShowerSessionExpired) {
                    auth = null
                    store.expire()
                    loggedIn = false
                    balance = null
                    balanceError = null
                    message = "登录已过期，请重新验证"
                    isError = true
                } else {
                    message = when (e) {
                        is java.net.UnknownHostException -> "无法连接洗澡服务，请检查网络"
                        is java.net.SocketTimeoutException -> "连接超时，请刷新状态后重试"
                        else -> e.message ?: "操作失败，请重试"
                    }
                    isError = true
                }
            } finally {
                busy = false
                confirming = false
            }
        }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    // ── 登录 ──────────────────────────────────────────────

    fun sendSms() {
        if (!validPhone || smsSeconds > 0) return
        action {
            io { api.sendSms(phone) }
            smsSeconds = 60
            message = "验证码已发送，请查收"
            isError = false
            val end = System.currentTimeMillis() + 60_000
            scope.launch {
                while (true) {
                    delay(1000)
                    val left = ((end - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)
                    smsSeconds = left
                    if (left <= 0) break
                }
            }
        }
    }

    fun login() {
        if (!validPhone || secret.isBlank()) return
        if ((store.pending() || store.bleSession() != null) && phone != store.controllingPhone()) {
            return message("请用当前用水账户的手机号重新登录")
        }
        val submitted = secret
        action {
            try {
                val account = io { api.login(phone, submitted, smsMode) }
                io { store.login(account) }
                auth = account
                loggedIn = true
                devices = store.devices()
                selectedSn = store.selectedSn()
                balance = null
                balanceError = null
                unknown = store.pending()
                refreshAll()
            } finally {
                secret = ""
            }
        }
    }

    fun logout() {
        if (busy) return
        // 有蓝牙会话 / 有活跃订单时要先结束用水——这两类能核对，不能放行。
        if (store.bleSession() != null || (active && owner)) {
            return message("请先关水并刷新确认，再退出账户")
        }
        action {
            // 只有 pending 而没有会话/设备时：那是「先落盘再发命令」的残留状态，
            // 无从核对，不能因此挡住退出登录（线上就是这么卡住的）。
            if (store.pending()) {
                io { store.pending(false) }
                unknown = false
                confirming = false
            }
            io { store.logout() }
            auth = null
            loggedIn = false
            devices = emptyList()
            selectedSn = ""
            active = false
            owner = false
            orderNo = ""
            unknown = false
            balance = null
            balanceError = null
            stopScan()
            ble.disconnect()
            message = "已退出洗澡账户"
            isError = false
        }
    }

    // ── 设备 ──────────────────────────────────────────────

    /**
     * 绑定水表。
     *
     * @param raw 手动输入的 12 位编号（也接受扫到的 MAC）
     *
     * 口径（学习 LinYu）：绑定失败**不能静默**——查不到就明说「没找到这台设备」，
     * 而不是什么都不发生（服务端「查无此设备」返回的是 success 且 data=null，不是报错）。
     */
    fun bind(raw: String) {
        val account = auth ?: return
        if (active) return message("请先结束当前用水或刷新确认状态")
        action {
            if (!clearStalePendingIfUnverifiable()) {
                message("请先结束当前用水或刷新确认状态")
                return@action
            }
            stopScan()
            // 先按候选 MAC 试（广播地址 ↔ 台账 MAC），手动输入的唯一编号也能命中
            val device = ShowerDeviceInfoCache.load(api, account, raw, force = true)
            if (device == null) {
                message = "没找到这台水表：请确认编号，或靠近设备重新扫描"
                isError = true
                return@action
            }
            io { store.addDevice(device) }
            devices = store.devices()
            selectedSn = device.sn
            message = "已绑定 ${device.name.ifBlank { device.sn }}"
            isError = false
            refreshDevice()
        }
    }

    /**
     * 绑定扫到的一台设备（带真实名 / sn，无需再查）。
     * 绑定入口从「附近设备」点卡片直接调用。
     */
    fun bindNearby(found: NearbyShower) {
        val account = auth ?: return
        if (active) return message("请先结束当前用水或刷新确认状态")
        if (found.sn.isBlank()) {
            message = "这台设备没能识别（不是本校区的表，或网络不通）"
            isError = true
            return
        }
        action {
            if (!clearStalePendingIfUnverifiable()) {
                message("请先结束当前用水或刷新确认状态")
                return@action
            }
            stopScan()
            val device = ShowerDeviceInfoCache.load(api, account, found.mac)
            val target = device ?: ShowerDevice(found.sn, found.deviceName.ifBlank { found.name }, found.mac)
            io { store.addDevice(target) }
            devices = store.devices()
            selectedSn = target.sn
            message = "已绑定 ${target.name.ifBlank { target.sn }}"
            isError = false
            refreshDevice()
        }
    }

    /**
     * 把**无从核对**的「未知状态」清掉。
     *
     * 什么时候会留下它：`startWater()` 在**发命令之前**就 `store.pending(true)`（防丢单），
     * 如果这几秒里进程被杀/App 被清，就只剩一个 pending=true，而 bleSession 从没写进去。
     *
     * 判断口径：`unknown` 只有在**有蓝牙会话**、或**有设备可查云端**时才有意义
     * （那两种情况都有地方可以核对）。两者都没有时它是残留——无从核对也无从结束，
     * 继续拦着只会让用户永远无法绑定/选设备（线上刚好卡在这一步：
     * pending=true + 无 session + 无设备）。
     *
     * @return true = 当前可以继续操作
     */
    private suspend fun clearStalePendingIfUnverifiable(): Boolean {
        if (!unknown) return true
        if (store.bleSession() != null) return false   // 有会话 → 可以核对，拦着
        if (device != null) return false               // 有设备 → 云端可查，拦着让 refresh 核对
        io { store.pending(false) }
        unknown = false
        confirming = false
        return true
    }

    fun select(sn: String) {
        if (active) return message("请先结束当前用水或刷新确认状态")
        if (devices.none { it.sn == sn }) return
        action {
            if (!clearStalePendingIfUnverifiable()) {
                message("请先结束当前用水或刷新确认状态")
                return@action
            }
            io { store.saveDevices(devices, sn) }
            selectedSn = sn
            active = false
            owner = false
            orderNo = ""
            refreshDevice()
        }
    }

    fun removeDevice(sn: String) {
        if (active) return message("请先结束当前用水或刷新确认状态")
        action {
            if (!clearStalePendingIfUnverifiable()) {
                message("请先结束当前用水或刷新确认状态")
                return@action
            }
            val rest = devices.filterNot { it.sn == sn }
            val next = if (selectedSn == sn) rest.firstOrNull()?.sn.orEmpty() else selectedSn
            io { store.saveDevices(rest, next) }
            devices = rest
            selectedSn = next
        }
    }

    /** 本轮扫描里已经发起过设备信息查询的 MAC（一轮只查一次，避免重复打接口）。 */
    private val queriedThisScan = mutableSetOf<String>()

    /**
     * 扫附近水表（学习自 LinYu 的流程）。
     *
     * 三处关键口径：
     * 1. **扫到就查设备信息**（`/device/info/mac`）：只拿广播名是不够的——真实设备名
     *    （「龙川北苑 3 号楼南 320房」）和 snCode 都在台账里；查不到就没法绑定。
     *    每台**一轮只查一次**（扫描回调对同一台每 ~200ms 就来一条，不设防会无限重查）。
     * 2. **扫描结束后才排序**：RSSI 一直在小幅波动，实时重排会让列表不停跳动，
     *    用户正要点的时候被挪走——澡堂里点错意味着替别人付水费。
     * 3. 5 秒自动结束（热水器广播间隔很短，再久只是让用户干等）。
     */
    fun scanNearby() {
        if (scanJob?.isActive == true || !loggedIn) return
        val account = auth ?: return
        scanning = true
        scanCompleted = false
        scanError = null
        nearby.clear()
        queriedThisScan.clear()
        scanJob = scope.launch {
            try {
                withTimeoutOrNull(5_000) {
                    scanner.scan().collect { found ->
                        val existing = nearby.firstOrNull { it.mac == found.mac }
                        if (existing == null) {
                            nearby.add(found)
                            // 每台一轮只查一次设备信息，拿到真实名与 sn
                            if (queriedThisScan.add(found.mac)) {
                                launch { fetchNearbyInfo(account, found.mac) }
                            }
                        } else if (kotlin.math.abs(existing.rssi - found.rssi) > 5) {
                            // 同设备再次扫到：只更新信号（抖动小于 5 不更新，减少重组）
                            val i = nearby.indexOf(existing)
                            nearby[i] = existing.copy(rssi = found.rssi)
                        }
                    }
                }
                // ⚠️ 扫描**结束后**才排序（实时排序会让列表跳，见方法注释）
                val sorted = nearby.sortedByDescending { it.rssi }
                nearby.clear()
                nearby.addAll(sorted)
                scanCompleted = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                scanError = e.message ?: "蓝牙扫描失败"
            } finally {
                scanning = false
            }
        }
    }

    /**
     * 给扫到的一台设备补真实信息（名称 / sn）。
     *
     * 查不到就保持广播名——不静默失败：界面会显示「未识别设备」并在点它时说明原因。
     * 内部按候选 MAC 逐个试（广播地址 ↔ 台账 MAC 差首字节最高两位）。
     */
    private suspend fun fetchNearbyInfo(account: ShowerAuth, mac: String) {
        val info = ShowerDeviceInfoCache.load(api, account, mac) ?: return
        val i = nearby.indexOfFirst { it.mac == mac }
        if (i >= 0) {
            nearby[i] = nearby[i].copy(deviceName = info.name, sn = info.sn)
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
    }

    // ── 状态刷新 ──────────────────────────────────────────

    fun refresh() {
        if (auth == null) return
        action { refreshAll() }
    }

    fun enter(refreshState: Boolean = true) {
        if (!busy) {
            auth = store.auth()
            loggedIn = auth != null
            devices = store.devices()
            selectedSn = store.bleSession()?.sn ?: store.selectedSn()
            unknown = store.pending()
            phone = store.phone()
        }
        balance = store.cachedBalance()
        balanceUpdatedAt = store.balanceUpdatedAt()
        if (refreshState && auth != null) action { refreshAll(forceBalance = false) }
    }

    private suspend fun refreshAll(forceBalance: Boolean = true) {
        refreshDevice()
        val account = auth ?: return
        if (!forceBalance && !store.shouldRefreshBalance()) return
        store.markBalanceAttempt()
        runCatching {
            balance = io { api.balance(account).also { store.saveBalance(account, it) } }
        }
            .onSuccess { balanceError = null; balanceUpdatedAt = store.balanceUpdatedAt() }
            .onFailure {
                if (it is CancellationException) throw it
                balanceError = "余额读取失败，请稍后重试"
            }
    }

    private suspend fun refreshDevice() {
        val account = auth ?: return
        val device = device
        if (device == null) {
            // 没有任何水表：上次「先落盘再发命令」留下的 pending 无从核对（也没有蓝牙会话）。
            // 不清掉的话 unknown 永远为 true，绑定/选设备会被永久挡住。
            if (store.bleSession() == null && store.pending()) {
                io { store.pending(false) }
                unknown = false
                confirming = false
            }
            io { api.validate(account) }
            return
        }
        val session = store.bleSession()
        if (session == null && device.mac.isNotBlank()) {
            // 设备信息可能被后台改过（换表），顺便刷新一次。
            runCatching { io { api.device(account, device.mac) } }
                .onSuccess { fresh ->
                    if (fresh.sn == device.sn) {
                        val updated = devices.map { if (it.sn == fresh.sn) fresh else it }
                        io { store.saveDevices(updated, selectedSn) }
                        devices = updated
                    }
                }
        }
        if (session != null) {
            when (val inspection = ble.inspect(session, account)) {
                BleInspection.Running -> {
                    io { store.pending(false) }
                    active = true
                    owner = true
                    orderNo = session.orderNo
                    unknown = false
                }
                BleInspection.Settled -> {
                    ble.disconnect()
                    io { store.bleSession(null); store.pending(false) }
                    active = false
                    owner = false
                    orderNo = ""
                    unknown = false
                }
                is BleInspection.Pending -> {
                    // 蓝牙核对没结果（设备没响应 / 结算未完成）：保持 unknown 等下次核对，
                    // confirming 由 action 的 finally 统一清掉，不会卡在「正在确认」。
                    unknown = true
                    message = inspection.message
                    isError = true
                }
            }
        } else {
            val cloud = try {
                io { api.query(account, device.sn) }
            } catch (e: ShowerSessionExpired) {
                throw e
            } catch (_: IOException) {
                ShowerOrder(false, false, "")
            }
            io { store.pending(false) }
            active = cloud.active
            owner = cloud.owner
            orderNo = cloud.number
            unknown = false
        }
    }

    // ── 开水 / 关水 ────────────────────────────────────────

    fun start() {
        if (active || unknown) return
        action { startWater() }
    }

    /**
     * 记下本次用水起始时间（算「已用多久」）；同一设备已存在则不覆盖。
     * 时间戳方式持久化，App 重启后仍能算对。
     */
    private fun markStarted(sn: String) {
        if (store.startedAt(sn) <= 0L) store.setStartedAt(sn, System.currentTimeMillis())
    }

    /**
     * 取自动关停秒数。
     *
     * ⚠️ 这条只能走云端 `downRateResult`（BLE 的 rateOrder 响应里没有该字段）；
     * 拿不到就保持未知（0），**不编造**。只在开阀成功后查一次，不做轮询。
     */
    private fun fetchAutoDiscon(sn: String) {
        val account = auth ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.downRateResult(account, sn) } }
                .getOrNull()
                ?.autoDisConTime
                ?.takeIf { it > 0 }
                ?.let { seconds ->
                    // 只在没有现有截止时间时写入：恢复订单时传入的是「剩余秒数」，
                    // 无条件覆盖会把它当成全新时长，倒计时越恢复越长。
                    if (store.autoDisconRemain(sn) <= 0) {
                        store.setAutoDisconRemain(sn, seconds)
                        autoDisconSec = seconds
                    }
                }
        }
    }

    /** 每秒刷新倒计时与已用时长（只读本地时间戳，不发请求）。 */
    /**
     * 拉近 3 个自然月的账单（0.8.0）。
     *
     * 并发限制：一次只发 3 个请求（每批 3 个月），避免一次性打爆。
     * 失败不覆盖已有列表（保留上一次结果）。
     */
    fun loadBills() {
        val account = auth ?: return
        if (billsLoading) return
        scope.launch {
            billsLoading = true
            billsError = null
            runCatching {
                withContext(Dispatchers.IO) {
                    val now = java.time.YearMonth.now()
                    val months = (0L..2L).map { now.minusMonths(it).toString() }
                    months.chunked(3).flatMap { batch ->
                        coroutineScope {
                            batch.map { m -> async { api.billList(account, m) } }.awaitAll()
                        }.flatten()
                    }
                }
            }.onSuccess { bills = it }
                .onFailure { billsError = it.message ?: "账单加载失败" }
            billsLoading = false
        }
    }

    /** 当前趋势汇总（按 [trendRange] 现算，不额外请求）。 */
    fun trendSummary(): SpendingSummary =
        SpendingAnalytics.summarize(bills, trendRange)

    /** 收藏 / 取消收藏。 */
    fun toggleFavorite(sn: String) {
        val list = store.favorites().toMutableList()
        if (!list.remove(sn)) list.add(sn)
        store.setFavorites(list)
        favorites = store.favorites()
    }

    /** 常用设备上移/下移。 */
    fun moveFavorite(sn: String, up: Boolean) {
        favorites = store.moveFavorite(sn, up)
    }

    /** 绑定寝室（空串 = 取消绑定）。函数名避开属性 setter 的 JVM 签名。 */
    fun bindRoom(key: String) {
        store.setBoundRoom(key)
        boundRoom = store.boundRoom()
    }

    /** 按绑定的寝室过滤设备（不绑定则全部显示）。 */
    fun visibleDevices(): List<ShowerDevice> {
        val bound = boundRoom
        if (bound.isBlank()) return devices
        return devices.filter { ShowerRoomKey.inSameRoom(bound, it.name) }
    }

    fun tick() {
        val sn = selectedSn
        if (sn.isBlank()) return
        val before = autoDisconSec
        autoDisconSec = store.autoDisconRemain(sn)
        // 倒计时刚走到 0：设备那边会自动关水，给用户一条提醒（只发一次）。
        if (before > 0 && autoDisconSec == 0 && active) {
            ShowerNotifier.notifyCountdownFinished(context)
        }
        val startedAt = store.startedAt(sn)
        elapsedSec = if (startedAt > 0L) ((System.currentTimeMillis() - startedAt) / 1000).toInt() else 0
    }

    private suspend fun startWater() {
        val device = device ?: return message("请先绑定水表")
        val account = auth ?: return
        if (active || unknown) return
        io { store.invalidateBalance() }
        // 先落盘，再发命令。
        io { store.pending(true, account.phone) }
        unknown = true
        confirming = true
        when (val result = ble.open(device, account, store.bleSession()) { prepared -> store.bleSession(prepared) }) {
            is BleOpenResult.Opened, is BleOpenResult.Resumed -> {
                val session = if (result is BleOpenResult.Opened) result.session else (result as BleOpenResult.Resumed).session
                io { store.bleSession(session); store.pending(false) }
                active = true
                owner = true
                orderNo = session.orderNo
                unknown = false
                confirming = false
                // 0.8.0：记下起始时间（算用水时长）并尝试取一次自动关停秒数。
                io { markStarted(device.sn) }
                fetchAutoDiscon(device.sn)
                if (ShowerNotifyPrefs.monitorEnabled(context)) ShowerWaterService.start(context)
                message = "已开水，用完记得在设备旁关水"
                isError = false
            }
            is BleOpenResult.Recovered -> {
                ble.disconnect()
                io { store.bleSession(null); store.pending(false) }
                active = false
                owner = false
                unknown = false
                confirming = false
                message = result.message
                isError = false
            }
            is BleOpenResult.Unconfirmed -> {
                val session = store.bleSession()
                val running = session != null && awaitOpening { ble.confirmRunning(session, account) }
                if (!running) throw IOException(result.message)
                io { store.pending(false) }
                active = true
                owner = true
                orderNo = session!!.orderNo
                unknown = false
                confirming = false
                io { markStarted(device.sn) }
                fetchAutoDiscon(device.sn)
                message = "已开水"
                isError = false
            }
            is BleOpenResult.Failed -> {
                ble.disconnect()
                io { store.pending(false) }
                unknown = false
                confirming = false
                throw IOException(result.message)
            }
        }
    }

    fun stop() {
        if (!active || !owner) return
        action {
            stopWater()
            // 关水后清掉倒计时与起始时间（下次开水重新计时）。
            selectedSn.takeIf { it.isNotBlank() }?.let { sn ->
                store.clearAutoDiscon(sn)
                store.clearStartedAt(sn)
            }
            autoDisconSec = 0
            elapsedSec = 0
            // 关水后不再需要保活
            runCatching { ShowerWaterService.stop(context) }
        }
    }

    private suspend fun stopWater() {
        val account = auth ?: return
        val session = store.bleSession()
        if (session != null) {
            io { store.pending(true, account.phone) }
            unknown = true
            confirming = true
            when (val result = ble.close(session, account)) {
                BleInspection.Settled -> {
                    ble.disconnect()
                    io { store.bleSession(null); store.pending(false) }
                    active = false
                    owner = false
                    orderNo = ""
                    unknown = false
                    confirming = false
                    message = "已关水并完成结算"
                    isError = false
                    runCatching { balance = io { api.balance(account).also { store.saveBalance(account, it) } } }
                    balanceUpdatedAt = store.balanceUpdatedAt()
                }
                BleInspection.Running -> throw IOException("设备仍在出水，请靠近后重试")
                is BleInspection.Pending -> throw IOException(result.message)
            }
            return
        }
        // 没有本机蓝牙会话：这笔单子是云端开的（旧版本/别的手机），走云端关闭。
        val device = device ?: return
        val current = io { api.query(account, device.sn) }
        if (!current.active) {
            active = false
            owner = false
            orderNo = ""
            return
        }
        if (!current.owner) throw IOException("该设备正在被他人使用")
        val number = current.number.ifBlank { orderNo }
        if (number.isBlank()) throw IOException("订单号暂未返回，请刷新后再关水")
        io { store.pending(true, account.phone) }
        unknown = true
        confirming = true
        try {
            io { api.stop(account, device.sn, number) }
        } catch (e: ShowerSessionExpired) {
            throw e
        } catch (_: Exception) {
            throw IOException("关水结果未确认，请查看设备并刷新状态")
        }
        var closed = false
        repeat(5) {
            if (!closed) {
                delay(800)
                if (!io { api.query(account, device.sn) }.active) {
                    io { store.pending(false) }
                    active = false
                    owner = false
                    orderNo = ""
                    unknown = false
                    confirming = false
                    closed = true
                }
            }
        }
        if (!closed) throw IOException("关水请求已受理，状态尚未更新，请查看设备后刷新")
        message = "已结束用水"
        isError = false
        io { store.invalidateBalance() }
    }

    /** 只观察、限时；取消绝不等于成功。 */
    private suspend fun awaitOpening(timeoutMs: Long = 5_000, pollMs: Long = 1_000, probe: suspend () -> Boolean): Boolean =
        withTimeoutOrNull(timeoutMs) {
            while (!probe()) delay(pollMs)
            true
        } == true

    fun disconnectBle() = ble.disconnect()
}

/**
 * 应用级常驻持有：页面退出后控制器不丢（设备/余额/账单缓存都在内存），再进
 * 直接渲染缓存。只常驻数据不常驻整页组合；BLE 扫描与连接仍由页面退出时
 * stopScan/disconnectBle 收尾，常驻不等于蓝牙常开。scope 独立于组合；
 * context 只存 applicationContext。凭据仍走 store 既有存储，不进日志。
 */
object ShowerControllerHolder {
    @Volatile private var instance: ShowerController? = null
    fun get(context: Context): ShowerController = instance ?: synchronized(this) {
        instance ?: ShowerController(
            context.applicationContext,
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        ).also { instance = it }
    }
}

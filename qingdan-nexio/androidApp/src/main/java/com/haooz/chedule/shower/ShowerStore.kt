package com.haooz.chedule.shower

import android.content.Context
import com.haooz.chedule.data.CampusRefreshPolicy
import com.haooz.chedule.shower.ble.BleSession
import org.json.JSONArray
import org.json.JSONObject

/**
 * 洗澡账号、设备与**未完成交易**的本机存储（0.6.3）。
 *
 * 三类数据分开放，理由不同：
 * - 账号 `loginCode/userId/accountId/projectId/phone`：凭据 → [ShowerCrypto] 加密；
 * - 设备 `snCode/deviceName/macAddress/...`：不含凭据，明文即可；
 * - 蓝牙会话 `BleSession`（sn/mac/consumeDate/orderNo）：**已经开水但还没结算**
 *   时必须落盘——进程被杀、手机没电、用户走开，下次进来还要能把它结算掉，
 *   否则钱扣了、表还在 `state=3`（设备正在使用中）谁也开不了。
 *
 * 本文件既不在统一备份的 pref 白名单命名空间，也不在附件目录，
 * 所以**天然不进备份包**（与教务凭据同口径）。
 */
class ShowerStore(context: Context) {

    private val prefs = context.getSharedPreferences("shower_account", Context.MODE_PRIVATE)

    // ── 账号 ──────────────────────────────────────────────

    fun auth(): ShowerAuth? = runCatching {
        prefs.getString(K_AUTH, null)
            ?.let { ShowerCrypto.decrypt(it) }
            ?.let { ShowerAuth.from(JSONObject(it)) }
    }.getOrNull()

    fun phone(): String = prefs.getString(K_PHONE, "").orEmpty()

    fun cachedBalance(): ShowerBalance? {
        val account = auth() ?: return null
        return runCatching {
            val payload = prefs.getString("balance_cache", null)
                ?.let { ShowerCrypto.decrypt(it) }?.let(::JSONObject) ?: return null
            if (payload.optString("account") != account.accountId) return null
            ShowerBalance(payload.getString("amount"), payload.optString("source"))
        }.getOrNull()
    }

    fun balanceUpdatedAt(): Long = if (cachedBalance() != null) prefs.getLong("balance_updated_at", 0L) else 0L

    fun shouldRefreshBalance(now: Long = System.currentTimeMillis()): Boolean =
        CampusRefreshPolicy.shouldRefreshBalance(now, balanceUpdatedAt(), prefs.getLong("balance_attempt_at", 0L))

    fun markBalanceAttempt() {
        prefs.edit().putLong("balance_attempt_at", System.currentTimeMillis()).apply()
    }

    fun saveBalance(account: ShowerAuth, balance: ShowerBalance) {
        if (auth()?.accountId != account.accountId) return
        val payload = JSONObject().put("account", account.accountId)
            .put("amount", balance.amount).put("source", balance.source)
        check(prefs.edit().putString("balance_cache", ShowerCrypto.encrypt(payload.toString()))
            .putLong("balance_updated_at", System.currentTimeMillis()).commit()) { "余额缓存保存失败" }
    }

    fun invalidateBalance() {
        prefs.edit().remove("balance_updated_at").remove("balance_attempt_at").apply()
    }

    fun login(auth: ShowerAuth) {
        // 正在用水时不允许换成别的账号——结算要用开水时那个账号的凭据。
        check(!(pending() || bleSession() != null) || controllingPhone() == auth.phone) {
            "请使用当前用水账户的手机号登录"
        }
        val editor = prefs.edit()
            .putString(K_AUTH, ShowerCrypto.encrypt(auth.json().toString()))
            .putString(K_PHONE, auth.phone)
        if (phone() != auth.phone || this.auth()?.accountId != auth.accountId) {
            editor.remove(K_DEVICES).remove(K_SELECTED).remove("balance_cache")
                .remove("balance_updated_at").remove("balance_attempt_at")
        }
        check(editor.commit()) { "登录信息保存失败" }
    }

    /** 会话过期：只清凭据，**保留设备与未完成交易**。 */
    fun expire() {
        check(prefs.edit().remove(K_AUTH).commit()) { "账户状态保存失败" }
    }

    fun logout() {
        check(
            prefs.edit().remove(K_AUTH).remove(K_PHONE).remove(K_DEVICES).remove(K_SELECTED)
                .remove(K_PENDING).remove(K_CONTROL_PHONE).remove(K_BLE_SESSION).commit(),
        ) { "退出账户失败" }
        prefs.edit().remove("balance_cache").remove("balance_updated_at").remove("balance_attempt_at").apply()
    }

    // ── 设备 ──────────────────────────────────────────────

    fun devices(): List<ShowerDevice> = runCatching {
        val arr = JSONArray(prefs.getString(K_DEVICES, "[]").orEmpty())
        (0 until arr.length()).mapNotNull { i ->
            runCatching { ShowerDevice.from(arr.getJSONObject(i)) }.getOrNull()
        }
    }.getOrDefault(emptyList())

    fun selectedSn(): String = prefs.getString(K_SELECTED, "").orEmpty()

    fun selected(): ShowerDevice? = devices().firstOrNull { it.sn == selectedSn() }

    fun saveDevices(devices: List<ShowerDevice>, selected: String) {
        val arr = JSONArray()
        devices.distinctBy { it.sn }.forEach { arr.put(it.json()) }
        check(prefs.edit().putString(K_DEVICES, arr.toString()).putString(K_SELECTED, selected).commit()) {
            "设备保存失败"
        }
    }

    fun addDevice(device: ShowerDevice) {
        saveDevices(devices().filterNot { it.sn == device.sn } + device, device.sn)
    }

    // ── 常用设备 / 绑定寝室 / 待对账（0.8.0）──────────────────

    /** 常用设备（收藏，按添加顺序）。 */
    fun favorites(): List<String> = runCatching {
        prefs.getString(K_FAVORITES, "").orEmpty().split(",").map(String::trim).filter { it.isNotEmpty() }
    }.getOrDefault(emptyList())

    fun setFavorites(sns: List<String>) {
        prefs.edit().putString(K_FAVORITES, sns.distinct().joinToString(",")).apply()
    }

    /** 上移/下移常用设备（顺序即显示顺序）。 */
    fun moveFavorite(sn: String, up: Boolean): List<String> {
        val list = favorites().toMutableList()
        val i = list.indexOf(sn)
        if (i < 0) return list
        val j = if (up) i - 1 else i + 1
        if (j < 0 || j >= list.size) return list
        list[i] = list[j].also { list[j] = list[i] }
        setFavorites(list)
        return list
    }

    /**
     * 绑定寝室（寝室键，来自 [com.haooz.chedule.shower.ShowerRoomKey.roomKey]）。
     * 空串 = 不筛选。
     */
    fun boundRoom(): String = prefs.getString(K_BOUND_ROOM, "").orEmpty()

    fun setBoundRoom(key: String) {
        if (key.isBlank()) prefs.edit().remove(K_BOUND_ROOM).apply()
        else prefs.edit().putString(K_BOUND_ROOM, key).apply()
    }

    /**
     * 待对账的结算记录（关阀后金额未确认时保留，等账单回来了再对账）。
     * 存 JSON 数组：`[{"sn":"…","orderNo":"…","amount":1.23,"time":169…}]`。
     */
    fun pendingSettlements(): List<PendingSettlement> = runCatching {
        val raw = prefs.getString(K_PENDING_SETTLEMENTS, null) ?: return@runCatching emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            PendingSettlement(
                sn = o.optString("sn"),
                orderNo = o.optString("orderNo"),
                amount = o.optDouble("amount", 0.0).takeUnless { it.isNaN() } ?: 0.0,
                timeMs = o.optLong("time", 0L),
            )
        }
    }.getOrDefault(emptyList())

    fun savePendingSettlements(items: List<PendingSettlement>) {
        val arr = JSONArray()
        items.forEach { i ->
            arr.put(JSONObject().put("sn", i.sn).put("orderNo", i.orderNo)
                .put("amount", i.amount).put("time", i.timeMs))
        }
        prefs.edit().putString(K_PENDING_SETTLEMENTS, arr.toString()).apply()
    }

    /** 记一条待对账（同 sn 覆盖，避免重复累积）。 */
    fun recordPendingSettlement(item: PendingSettlement) {
        savePendingSettlements(pendingSettlements().filterNot { it.sn == item.sn } + item)
    }

    // ── 未完成交易 ─────────────────────────────────────────

    /** 控制请求发出前先落盘；超时或进程重启后一律「先查询、不重发」。 */
    fun pending(): Boolean = prefs.getBoolean(K_PENDING, false)

    /**
     * 是否**真在用水**（首页/卡片状态口径，0.8.x 修 stale）。
     *
     * 只看蓝牙会话：有会话 = 开了阀、有条子（运行中或待结算）。
     * 不能拿 [pending] 当「用水进行中」——它只是「命令已发、等核对」的落盘标记，
     * 进程被杀/网络失败后会**残留**，用它会导致首页一直显示「用水进行中」而实际没用水。
     */
    fun usingWater(): Boolean = bleSession() != null

    /**
     * 有「命令已发但没拿到结果」的残留标记（无蓝牙会话）。
     *
     * 这种状态既不能算「用水进行中」，也不该当「空闲」——界面应显示「状态待确认」，
     * 由下一次进入洗澡页的核对把它清掉。
     */
    fun awaitingVerify(): Boolean = pending() && bleSession() == null

    fun pending(value: Boolean, accountPhone: String? = null) {
        val editor = prefs.edit().putBoolean(K_PENDING, value)
        if (value && accountPhone != null) editor.putString(K_CONTROL_PHONE, accountPhone)
        if (!value && bleSession() == null) editor.remove(K_CONTROL_PHONE)
        check(editor.commit()) { "用水状态保存失败" }
    }

    fun controllingPhone(): String = prefs.getString(K_CONTROL_PHONE, null)
        ?: bleSession()?.accountPhone?.takeIf { it.isNotBlank() }
        ?: phone()

    fun bleSession(): BleSession? = runCatching {
        prefs.getString(K_BLE_SESSION, null)
            ?.let { ShowerCrypto.decrypt(it) }
            ?.let { BleSession.from(JSONObject(it)) }
    }.getOrNull()

    fun bleSession(value: BleSession?) {
        val editor = prefs.edit()
        if (value == null) {
            editor.remove(K_BLE_SESSION)
            if (!pending()) editor.remove(K_CONTROL_PHONE)
        } else {
            editor.putString(K_BLE_SESSION, ShowerCrypto.encrypt(value.json().toString()))
            if (value.accountPhone.isNotBlank()) editor.putString(K_CONTROL_PHONE, value.accountPhone)
        }
        check(editor.commit()) { "蓝牙用水状态保存失败" }
    }

    // ── 自动关停倒计时 / 用水起始（0.8.0）─────────────────────

    /** 剩余秒数（由持久化截止时间戳算，不会因为协程延迟而走偏）；无记录返回 0。 */
    fun autoDisconRemain(sn: String): Int {
        val deadline = prefs.getLong(K_AUTO_DISCON_PREFIX + sn, 0L)
        if (deadline <= 0L) return 0
        val remain = ((deadline - System.currentTimeMillis()) / 1000).toInt()
        return if (remain > 0) remain else 0
    }

    /** 写截止时间戳（秒 → 绝对毫秒）。传 0 清除。 */
    fun setAutoDisconRemain(sn: String, seconds: Int) {
        if (seconds <= 0) prefs.edit().remove(K_AUTO_DISCON_PREFIX + sn).apply()
        else prefs.edit().putLong(K_AUTO_DISCON_PREFIX + sn, System.currentTimeMillis() + seconds * 1000L).apply()
    }

    fun clearAutoDiscon(sn: String) {
        prefs.edit().remove(K_AUTO_DISCON_PREFIX + sn).apply()
    }

    /** 用水起始时间戳（算用水时长）。 */
    fun startedAt(sn: String): Long = prefs.getLong(K_STARTED_PREFIX + sn, 0L)

    fun setStartedAt(sn: String, v: Long) {
        prefs.edit().putLong(K_STARTED_PREFIX + sn, v).apply()
    }

    fun clearStartedAt(sn: String) {
        prefs.edit().remove(K_STARTED_PREFIX + sn).apply()
    }

    private companion object {
        const val K_AUTH = "auth"
        const val K_PHONE = "phone"
        const val K_DEVICES = "devices"
        const val K_SELECTED = "selected"
        const val K_PENDING = "pending"
        const val K_CONTROL_PHONE = "control_phone"
        const val K_BLE_SESSION = "ble_session"

        /**
         * 自动关停倒计时（毫秒截止时间戳，App 重启后可恢复）。
         * 键形如 `autoDiscon_<snCode>`——按设备分，换设备不串。
         */
        const val K_AUTO_DISCON_PREFIX = "autoDiscon_"

        /** 使用起始时间戳（算用水时长）；键形如 `startedAt_<snCode>`。 */
        const val K_STARTED_PREFIX = "startedAt_"
        const val K_FAVORITES = "favorites"
        const val K_BOUND_ROOM = "bound_room"
        const val K_PENDING_SETTLEMENTS = "pending_settlements"
    }
}

/** 待对账的结算记录：关阀后金额未确认时先记下，等账单回来再对账（0.8.0）。 */
data class PendingSettlement(
    val sn: String,
    val orderNo: String,
    val amount: Double,
    val timeMs: Long,
)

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

    // ── 未完成交易 ─────────────────────────────────────────

    /** 控制请求发出前先落盘；超时或进程重启后一律「先查询、不重发」。 */
    fun pending(): Boolean = prefs.getBoolean(K_PENDING, false)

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

    private companion object {
        const val K_AUTH = "auth"
        const val K_PHONE = "phone"
        const val K_DEVICES = "devices"
        const val K_SELECTED = "selected"
        const val K_PENDING = "pending"
        const val K_CONTROL_PHONE = "control_phone"
        const val K_BLE_SESSION = "ble_session"
    }
}

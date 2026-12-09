// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus.power

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 空调电费 · 数据层（管理源 guanliyuan.vip）。
 *
 * 只做三件事：
 * 1. openid 的**密码级**本地存储（Keystore AES-GCM，独立密钥别名）；
 * 2. 登录 / 令牌刷新（token 过期或 30002~30004 时用 openid 自动重登一次）；
 * 3. HTTP 请求 + 包络 `{code,message,localMessage,data}` 解析。
 *
 * 接口事实为实测所得，详见各方法注释。**不写死任何业务数据**，取不到就抛异常由页面降级。
 */

/** 空调电表设备（`/devices/list` 的 list 元素）。 */
data class AcDevice(
    val deviceId: String,
    val deviceName: String,
    val deviceNumber: String,
    val online: Boolean,
)

/** 设备详情（`/devices/details`）。今日 / 本月口径都走这里。 */
data class AcDeviceDetails(
    val deviceName: String,
    val deviceNumber: String,
    /** 今日用电量（kWh），口径与页面「今日」统一。 */
    val dayConsume: Double?,
    /** 本月用电量（kWh）。 */
    val monthConsume: Double?,
    val productName: String,
    val rechargeType: Int,
)

/** 设备实时状态（`/devices/state`）。 */
data class AcState(
    /** 剩余电量，单位 kWh。 */
    val remainKwh: Double?,
    val switchOn: Boolean?,
    val active: Boolean?,
)

/** 走势图的一个点。[label] 已是 +08:00 还原后的本地展示文案。 */
data class AcUsagePoint(val label: String, val value: Double)

/** 充值记录（`/finance/rechargelist`）。 */
data class AcRecharge(
    val id: String,
    val money: Double,
    val time: String,
    /** 0=未支付 1=成功 4=超时。 */
    val payStatus: Int,
    val deviceName: String,
    val deviceNumber: String,
    val orderCodes: List<String>,
)

data class AcRechargePage(val items: List<AcRecharge>) {
    val hasUnpaid: Boolean get() = items.any { it.payStatus == 0 }
}

/** 用量历史粒度。年粒度无独立接口，由 12 条月数据求和。 */
enum class AcGranularity(val title: String) {
    Hour("时"),
    Day("日"),
    Month("月"),
    Year("年"),
}

/** 本地已无 openid：需要用户重新绑定。 */
class AcPowerLoginRequired(message: String = "尚未绑定 openid") : IOException(message)

/** 服务端判定令牌失效（30002~30004）且重登后仍失败。 */
class AcPowerSessionExpired : IOException("空调电费登录已失效，请重新绑定 openid")

// ────────────────────────────────────────────────────────────────────────────
// openid 加密存储
// ────────────────────────────────────────────────────────────────────────────

/**
 * openid 的本地加密（与 shower 的 [ShowerCrypto] 同款 Keystore AES-GCM，
 * 但**独立密钥别名**——两套账号互不牵连）。明文永不落盘，也不进备份命名空间。
 */
private object AcSecure {
    private const val KEY_ALIAS = "youshi_ac_power_openid_aes"

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore",
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + body, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String? = runCatching {
        val raw = Base64.decode(encoded, Base64.NO_WRAP)
        if (raw.size <= 12) return@runCatching null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        String(cipher.doFinal(raw.copyOfRange(12, raw.size)), Charsets.UTF_8)
    }.getOrNull()
}

/**
 * 本机存储。
 *
 * - `ac_power_secure`：openid，Keystore 加密后写入（密码级）；
 * - `ac_power`：令牌缓存与所选设备，明文即可（令牌可随时用 openid 重登换新）。
 */
class AcPowerStore(context: Context) {

    private val secure = context.getSharedPreferences(SECURE_FILE, Context.MODE_PRIVATE)
    private val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)

    fun openid(): String = runCatching {
        secure.getString(K_OPENID, null)?.let { AcSecure.decrypt(it) }
    }.getOrNull().orEmpty()

    fun hasOpenid(): Boolean = openid().isNotBlank()

    fun saveOpenid(raw: String): Boolean = runCatching {
        secure.edit().putString(K_OPENID, AcSecure.encrypt(raw.trim())).commit()
    }.getOrDefault(false)

    fun clearOpenid() {
        secure.edit().remove(K_OPENID).commit()
        clearToken()
    }

    fun accessToken(): String = prefs.getString(K_ACCESS, "").orEmpty()
    fun refreshToken(): String = prefs.getString(K_REFRESH, "").orEmpty()
    fun expiresAt(): Long = prefs.getLong(K_EXPIRES, 0L)

    fun saveToken(accessToken: String, refreshToken: String, expiresAt: Long) {
        prefs.edit().putString(K_ACCESS, accessToken).putString(K_REFRESH, refreshToken)
            .putLong(K_EXPIRES, expiresAt).commit()
    }

    fun clearToken() {
        prefs.edit().remove(K_ACCESS).remove(K_REFRESH).remove(K_EXPIRES).commit()
    }

    fun selectedDeviceId(): String = prefs.getString(K_SELECTED, "").orEmpty()

    fun saveSelectedDeviceId(deviceId: String) {
        prefs.edit().putString(K_SELECTED, deviceId).commit()
    }

    private companion object {
        const val SECURE_FILE = "ac_power_secure"
        const val PREF_FILE = "ac_power"
        const val K_OPENID = "openid"
        const val K_ACCESS = "access_token"
        const val K_REFRESH = "refresh_token"
        const val K_EXPIRES = "expires_at"
        const val K_SELECTED = "selected_device_id"
    }
}

// ────────────────────────────────────────────────────────────────────────────
// HTTP 客户端
// ────────────────────────────────────────────────────────────────────────────

/**
 * 管理源空调电费协议客户端。
 *
 * 基址 `https://www.guanliyuan.vip/mp/client/apis`，全部 JSON；
 * 响应包络 `{code,message,localMessage,data}`，`code==0` 成功，
 * `30002~30004` 为令牌失效。
 *
 * 请求克制由调用方保证（页面打开一次性拉齐、不轮询）；本类只保证：
 * 令牌过期自动重登、失效码自动重登**一次**。
 */
class AcPowerApi(
    private val store: AcPowerStore,
    private val baseUrl: String = BASE_URL,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .retryOnConnectionFailure(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build(),
) {

    // ── 登录 / 令牌 ────────────────────────────────────────

    /**
     * 用 openid 登录：`POST /users/login`，body `{"account":openid,"password":md5(openid)}`。
     * 返回 accessToken / refreshToken 并缓存，expiresAt = now + accessTokenExpiresInSecond*1000。
     */
    fun login() {
        val openid = store.openid()
        if (openid.isBlank()) throw AcPowerLoginRequired()
        val root = try {
            postRaw("/users/login", JSONObject().put("account", openid).put("password", md5(openid)), token = null)
        } catch (e: IOException) {
            throw e
        }
        if (root.optInt("code", -1) != 0) {
            // openid 被判无效：清令牌，让页面回到绑定态。
            store.clearToken()
            throw AcPowerLoginRequired(envelopeMessage(root))
        }
        val data = root.optJSONObject("data") ?: JSONObject()
        val access = data.str("accessToken")
        if (access.isBlank()) throw AcPowerLoginRequired("登录未返回令牌")
        val expiresIn = data.dbl("accessTokenExpiresInSecond")?.toLong() ?: 7200L
        store.saveToken(
            accessToken = access,
            refreshToken = data.str("refreshToken"),
            expiresAt = System.currentTimeMillis() + expiresIn * 1000L,
        )
    }

    /** token 过期（预留 60s 余量）则用 openid 重登。 */
    private fun ensureToken() {
        if (store.accessToken().isNotBlank() && System.currentTimeMillis() < store.expiresAt() - 60_000L) return
        login()
    }

    // ── 业务接口 ──────────────────────────────────────────

    /** 设备列表 `GET /devices/list?page=1&size=20&category=1`。 */
    fun devices(): List<AcDevice> {
        val data = call("GET", "/devices/list", mapOf("page" to "1", "size" to "20", "category" to "1"))
        val arr = data.optJSONArray("list") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.str("deviceId")
            if (id.isBlank()) return@mapNotNull null
            AcDevice(
                deviceId = id,
                deviceName = o.str("deviceName").ifBlank { o.str("deviceNumber") },
                deviceNumber = o.str("deviceNumber"),
                online = o.bool("online") ?: false,
            )
        }
    }

    /**
     * 设备详情 `GET /devices/details`。
     *
     * `fromTime` 必须是**完整日期**（`YYYY-MM-DD+08:00`）——只给月份会 500/30017。
     */
    fun details(deviceId: String): AcDeviceDetails {
        val today = LocalDate.now(SHANGHAI)
        val fromTime = String.format(Locale.US, "%04d-%02d-%02d+08:00", today.year, today.monthValue, today.dayOfMonth)
        val data = call("GET", "/devices/details", mapOf("deviceId" to deviceId, "fromTime" to fromTime))
        return AcDeviceDetails(
            deviceName = data.str("deviceName"),
            deviceNumber = data.str("deviceNumber"),
            dayConsume = data.dbl("dayConsume"),
            monthConsume = data.dbl("monthConsume"),
            productName = data.str("productName"),
            rechargeType = data.int("rechargeType") ?: -1,
        )
    }

    /** 剩余电量 `GET /devices/state?keys=...`；未知 key 服务端会静默丢弃。 */
    fun state(deviceId: String): AcState {
        val data = call(
            "GET", "/devices/state",
            mapOf(
                "deviceId" to deviceId,
                "keys" to "total_energy_combination_active,switch_on,remain_capacity",
            ),
        )
        val arr = data.optJSONArray("states") ?: JSONArray()
        val values = HashMap<String, String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.bool("success") == false) continue
            values[o.str("key")] = o.str("value")
        }
        return AcState(
            remainKwh = values["remain_capacity"]?.trim()?.toDoubleOrNull(),
            switchOn = values["switch_on"]?.let { parseSwitch(it) },
            active = values["total_energy_combination_active"]?.let { parseSwitch(it) },
        )
    }

    /**
     * 用量历史。时 / 日 / 月三个 POST 接口；`time` 是 **UTC 桶起点**，
     * 展示前统一 +08:00 还原。年粒度 = 12 条月数据求和。
     */
    fun usage(granularity: AcGranularity, deviceId: String): List<AcUsagePoint> {
        val today = LocalDate.now(SHANGHAI)
        return when (granularity) {
            AcGranularity.Hour -> parseHistory(
                history(
                    "/devices/hourly/consume/history",
                    String.format(Locale.US, "%04d-%02d-%02d+08:00", today.year, today.monthValue, today.dayOfMonth),
                    deviceId,
                ),
                AcGranularity.Hour,
            )
            AcGranularity.Day -> parseHistory(
                history("/devices/daily/consume/history", String.format(Locale.US, "%04d-%02d+08:00", today.year, today.monthValue), deviceId),
                AcGranularity.Day,
            )
            AcGranularity.Month -> parseHistory(
                history("/devices/monthly/consume/history", String.format(Locale.US, "%04d+08:00", today.year), deviceId),
                AcGranularity.Month,
            )
            AcGranularity.Year -> yearUsage(deviceId, today.year)
        }
    }

    /** 充值记录 `GET /finance/rechargelist?page=1&size=20`。 */
    fun recharges(): AcRechargePage {
        val data = call("GET", "/finance/rechargelist", mapOf("page" to "1", "size" to "20"))
        val arr = data.optJSONArray("list") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val logArr = o.optJSONArray("deviceRechargeLogList") ?: JSONArray()
            val codes = (0 until logArr.length()).mapNotNull {
                logArr.optJSONObject(it)?.str("code")?.takeIf(String::isNotBlank)
            }
            AcRecharge(
                id = o.str("deviceRechargeId"),
                money = o.dbl("money") ?: 0.0,
                time = o.str("time"),
                payStatus = o.int("payStatus") ?: -1,
                deviceName = o.str("deviceName"),
                deviceNumber = o.str("deviceNumber"),
                orderCodes = codes,
            )
        }
        return AcRechargePage(items)
    }

    /** 充值详情 `GET /finance/rechargeDetails?rechargeId=`（页面暂未用，留作入口）。 */
    fun rechargeDetails(rechargeId: String): JSONObject =
        call("GET", "/finance/rechargeDetails", mapOf("rechargeId" to rechargeId))

    // ── 内部 ──────────────────────────────────────────────

    private fun history(path: String, fromTime: String, deviceId: String): JSONArray {
        val body = JSONObject().put("deviceId", deviceId).put("fromTime", fromTime)
        val data = call("POST", path, jsonBody = body)
        return data.optJSONArray("history") ?: JSONArray()
    }

    private fun yearUsage(deviceId: String, currentYear: Int): List<AcUsagePoint> {
        val out = ArrayList<AcUsagePoint>(3)
        // 无年接口：对最近三年分别取 12 条月数据求和。
        for (year in currentYear - 2..currentYear) {
            val arr = history("/devices/monthly/consume/history", String.format(Locale.US, "%04d+08:00", year), deviceId)
            if (arr.length() == 0) continue
            var sum = 0.0
            for (i in 0 until arr.length()) sum += arr.optJSONObject(i)?.dbl("consume") ?: 0.0
            out += AcUsagePoint("${year}年", sum)
        }
        return out
    }

    private fun parseHistory(arr: JSONArray, granularity: AcGranularity): List<AcUsagePoint> {
        val fmt = when (granularity) {
            AcGranularity.Hour -> DateTimeFormatter.ofPattern("HH:mm")
            AcGranularity.Day -> DateTimeFormatter.ofPattern("MM-dd")
            AcGranularity.Month -> DateTimeFormatter.ofPattern("M月")
            AcGranularity.Year -> DateTimeFormatter.ofPattern("yyyy")
        }
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val utc = o.str("time")
            val local = runCatching {
                Instant.parse(utc).atZone(SHANGHAI).format(fmt)
            }.getOrNull()
            AcUsagePoint(local ?: utc, o.dbl("consume") ?: 0.0)
        }
    }

    /** 带令牌的请求；遇到 30002~30004 重登一次后再试。返回包络里的 `data` 对象。 */
    private fun call(
        method: String,
        path: String,
        query: Map<String, String> = emptyMap(),
        jsonBody: JSONObject? = null,
    ): JSONObject {
        ensureToken()
        var relogged = false
        while (true) {
            val root = request(method, path, query, jsonBody, store.accessToken())
            val code = root.optInt("code", -1)
            if (code in TOKEN_INVALID_CODES) {
                if (!relogged) {
                    relogged = true
                    login()
                    continue
                }
                throw AcPowerSessionExpired()
            }
            if (code != 0) throw IOException(envelopeMessage(root))
            return root.optJSONObject("data") ?: JSONObject()
        }
    }

    private fun postRaw(path: String, body: JSONObject, token: String?): JSONObject =
        request("POST", path, emptyMap(), body, token)

    private fun request(
        method: String,
        path: String,
        query: Map<String, String>,
        jsonBody: JSONObject?,
        token: String?,
    ): JSONObject {
        val urlBuilder = (baseUrl.trimEnd('/') + path).toHttpUrl().newBuilder()
        query.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val builder = Request.Builder().url(urlBuilder.build()).header("Accept", "application/json")
        if (token != null && token.isNotBlank()) builder.header("IOT-Token", token)
        val media = JSON_MEDIA
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post((jsonBody?.toString() ?: "{}").toRequestBody(media))
            else -> builder.method(method, (jsonBody?.toString() ?: "{}").toRequestBody(media))
        }
        return client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("空调电费服务连接失败（${response.code}）")
            val text = response.body?.string().orEmpty()
            if (text.isBlank()) throw IOException("服务返回为空")
            try {
                JSONObject(text)
            } catch (e: Exception) {
                throw IOException("服务返回格式异常")
            }
        }
    }

    companion object {
        const val BASE_URL = "https://www.guanliyuan.vip/mp/client/apis"
        private val SHANGHAI: ZoneId = ZoneId.of("Asia/Shanghai")
        private val TOKEN_INVALID_CODES = 30002..30004
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        internal fun md5(value: String): String =
            MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        private fun envelopeMessage(root: JSONObject): String {
            val local = root.str("localMessage")
            if (local.isNotBlank()) return local
            val msg = root.str("message")
            return msg.ifBlank { "请求失败（code=${root.optInt("code", -1)}）" }
        }

        private fun parseSwitch(raw: String): Boolean? {
            val v = raw.trim().lowercase()
            return when (v) {
                "1", "true", "on", "open", "yes" -> true
                "0", "false", "off", "close", "no" -> false
                else -> null
            }
        }
    }
}

// JSON 取值小工具：服务端数字/字符串混用，统一兜底。
private fun JSONObject.str(key: String): String {
    if (!has(key) || isNull(key)) return ""
    return get(key)?.toString().orEmpty()
}

private fun JSONObject.dbl(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    return when (val v = get(key)) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }
}

private fun JSONObject.int(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    return when (val v = get(key)) {
        is Number -> v.toInt()
        is String -> v.trim().toIntOrNull()
        else -> null
    }
}

private fun JSONObject.bool(key: String): Boolean? {
    if (!has(key) || isNull(key)) return null
    return when (val v = get(key)) {
        is Boolean -> v
        is Number -> v.toInt() != 0
        is String -> when (v.trim().lowercase()) {
            "1", "true", "yes", "on" -> true
            "0", "false", "no", "off" -> false
            else -> null
        }
        else -> null
    }
}

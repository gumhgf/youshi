package com.haooz.chedule.shower

import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.math.BigDecimal
import com.haooz.chedule.shower.ble.BleSignBuilder
import com.haooz.chedule.shower.ble.DeviceQueryState

/** 官方客户端版本号（6.5.31 起蓝牙协议与签名都换了，这个值要跟上）。 */
internal const val QZXY_CLIENT_VERSION = "6.5.31"

data class ShowerAuth(val loginCode: String, val userId: String, val accountId: String, val projectId: String, val phone: String) {
    fun json() = JSONObject().put("loginCode", loginCode).put("userId", userId).put("accountId", accountId).put("projectId", projectId).put("phone", phone)
    fun fields() = mapOf("loginCode" to loginCode, "userId" to userId, "accountId" to accountId,
        "projectId" to projectId, "telephone" to phone, "telPhone" to phone, "phoneSystem" to "android", "version" to QZXY_CLIENT_VERSION)
    companion object {
        fun from(json: JSONObject) = ShowerAuth(json.getString("loginCode"), json.getString("userId"), json.getString("accountId"), json.getString("projectId"), json.getString("phone"))
    }
}

data class ShowerDevice(val sn: String, val name: String, val mac: String, val bluetoothOnly: Boolean = false,
    val deviceId: Int = 0, val bigTypeId: Int = 0, val smallTypeId: Int = 0, val realMac: String = "") {
    val controlMac: String get() = realMac.ifBlank { mac }.replace(":", "").replace("-", "").uppercase()
    fun json() = JSONObject().put("snCode", sn).put("deviceName", name).put("macAddress", mac).put("isBle", bluetoothOnly)
        .put("deviceId", deviceId).put("bigTypeId", bigTypeId).put("smallTypeId", smallTypeId).put("realMac", realMac)
    companion object {
        fun from(json: JSONObject): ShowerDevice {
            val sn = json.optString("snCode").takeUnless { it == "null" }.orEmpty()
            require(sn.isNotBlank()) { "设备信息不完整，请重新扫码" }
            return ShowerDevice(sn, json.optString("deviceName", "浴室热水器").takeUnless { it == "null" }.orEmpty(),
                json.optString("macAddress").takeUnless { it == "null" }.orEmpty(), json.optBoolean("isBle", false),
                json.optInt("deviceId"), json.optInt("bigTypeId"), json.optInt("smallTypeId"),
                json.optString("realMac").takeUnless { it == "null" }.orEmpty())
        }
    }
}
data class ShowerOrder(val active: Boolean, val owner: Boolean, val number: String)

/**
 * `/order/tcpDevice/query/downRateResult` 的 `data`（0.8.0）。
 *
 * 这个接口同时承担两件事：
 * 1. **确认开阀是否成功**（`state` / `result` / `orderNo`）；
 * 2. **带出自动关停秒数**（`autoDisConTime`）——界面倒计时的唯一来源。
 *
 * 字段一律可空：服务端在不同学校/版本可能少给字段，声明成非空会在缺字段时炸。
 */
data class ShowerDownRateResult(
    val orderNo: String? = null,
    /** 自动关停秒数，如 600 = 10 分钟。0 或 null 表示未知。 */
    val autoDisConTime: Int? = null,
    /** 0 通常表示开阀成功。 */
    val state: Int? = null,
    val result: Int? = null,
    val preDeductMoney: Double? = null,
    val rate: Double? = null,
    val snCode: String? = null,
) {
    /** 三个判据任一成立即视为开阀已成功（与上游口径一致）。 */
    val opened: Boolean
        get() = orderNo.isNullOrBlank().not() || state == 0 || result == 0
}
data class ShowerBalance(val amount: String, val source: String)
data class ShowerBleRate(val data: ByteArray, val consumeDate: String, val orderNo: String)
data class ShowerBleUpload(val clData: String)

/**
 * 一条洗澡账单（`/order/query/account/bill/list` 的 `consumeBillDTO`，0.8.0）。
 *
 * ⚠️ 两个 id 别混：`orderId` 是 7 位账单序号；`orderNo` 是 20 位订单号（关阀用）。
 * 上游注释里写过混用导致「结束通知永远显示无消费」。
 *
 * ⚠️ `consumeMoney` 是**字符串**（如 "0.04"），不是数字。
 */
data class ShowerBill(
    val orderId: String,
    val orderNo: String?,
    val consumeDate: String,
    val consumeMoney: String,
    val description: String,
    val deviceTypeName: String? = null,
    val deviceDescription: String? = null,
    val sourceProjectId: String? = null,
    val sourceAccountId: String? = null,
) {
    /** 金额（元），解析失败返回 null。 */
    val amount: Double? get() = consumeMoney.toDoubleOrNull()

    /**
     * 设备名（如「龙川北苑 3号楼南 320房」）。
     *
     * `description` 形如 `设备:龙川北苑 3号楼南 320房`（冒号前是字段名），
     * 取冒号后的部分显示；没有冒号就用原文。
     */
    val deviceName: String get() {
        val name = description.substringAfter(":", "")
        return name.ifBlank { description }
    }

    /** 设备类型标签：洗手台热水器 / 卫生间热水器 / 饮水机（口径对齐 LinYu 的 deviceTypeLabel）。 */
    val deviceTypeLabel: String get() {
        val all = listOf(description, deviceTypeName.orEmpty(), deviceDescription.orEmpty())
        return when {
            all.any { it.contains("饮水") || it.contains("直饮") || it.contains("冷水") } -> "饮水机"
            description.contains("洗手台") || deviceTypeName.orEmpty().contains("洗手台") -> "洗手台热水器"
            else -> "卫生间热水器"
        }
    }

    /** 设备类型图标（热水器用 Default 图标，不学上游的 emoji）。 */
    val isDrinkingWater: Boolean get() = deviceTypeLabel == "饮水机"
}
class ShowerSessionExpired : IOException("洗澡账户登录已失效，请重新登录")

/**
 * 趣智校园协议客户端。移植自 MIT 许可的 youwu（梧州学院「有梧」，f3ngka0/youwu）
 * 与 yehu-imei/linyu 的 ble 协议实现，版权声明见工程根 THIRD-PARTY-NOTICES.md。
 * 控制请求禁止自动重试：取 rate 与上传结算都是一次性交易。
 */
class ShowerApi(private val baseUrl: String = "https://v3-api.china-qzxy.cn",
    private val client: OkHttpClient = OkHttpClient.Builder().retryOnConnectionFailure(false)
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS).build()) {
    private fun call(path: String, fields: Map<String, String>, post: Boolean, auth: ShowerAuth? = null,
        allowUsing: Boolean = false, acceptedCodes: Set<Int> = emptySet()): JSONObject {
        val url = (baseUrl.trimEnd('/') + path).toHttpUrl().newBuilder()
        val all = (auth?.fields().orEmpty() + fields)
        val builder = Request.Builder().header("Accept", "application/json")
        if (auth != null) builder.header("Config-Project", auth.projectId).header("Config-Keys",
            "module_list,advertise_type,question_list,service_phone_list,banner_list_app,activity_list_app,aliCard_popup_config")
        if (post) builder.post(FormBody.Builder().apply { all.forEach { (k, v) -> add(k, v) } }.build())
        else all.forEach { (k, v) -> url.addQueryParameter(k, v) }
        return client.newCall(builder.url(url.build()).build()).execute().use { response ->
            if (auth != null && response.code in listOf(401, 403)) throw ShowerSessionExpired()
            if (!response.isSuccessful) throw IOException("洗澡服务连接失败（${response.code}）")
            val json = JSONObject(response.body?.string() ?: throw IOException("服务返回为空"))
            if (!json.optBoolean("success")) {
                if ((allowUsing && json.optInt("errorCode") == 307) || json.optInt("errorCode") in acceptedCodes) return@use json
                val message = json.optString("errorMessage").takeUnless { it.isBlank() || it == "null" }
                    ?: json.optString("msg", "操作失败").takeUnless { it == "null" } ?: "操作失败"
                if (auth != null && (message.contains("登录") || message.contains("token", true) || message.contains("认证") || message.contains("过期"))) throw ShowerSessionExpired()
                throw IOException(message)
            }
            json
        }
    }
    fun sendSms(phone: String) {
        call(
            "/user/verification/code/get",
            mapOf(
                "telephone" to phone, "secret" to smsSecret(phone),
                "typeId" to "3", "platform" to "1",
                "phoneSystem" to "android", "version" to QZXY_CLIENT_VERSION,
            ),
            false,
        )
    }
    fun login(phone: String, secret: String, sms: Boolean): ShowerAuth {
        val fields = mapOf("telephone" to phone, "phoneSystem" to "android", "version" to QZXY_CLIENT_VERSION, "type" to if (sms) "5" else "0") +
            if (sms) mapOf("smsCode" to secret) else mapOf("password" to passwordHash(secret))
        val data = call(if (sms) "/user/registerAndLogin" else "/user/login", fields, true).getJSONObject("data")
        val account = data.getJSONObject("userAccount")
        // 新版登录响应把会话密钥放在 v3LoginCode（旧字段保留兼容部分学校）。
        val loginCode = data.optString("v3LoginCode").takeUnless { it.isBlank() || it == "null" }
            ?: data.optString("loginCode")
        val auth = ShowerAuth(loginCode, data.optString("userId"), account.optString("accountId"), account.optString("projectId"), phone)
        require(listOf(auth.loginCode, auth.userId, auth.accountId, auth.projectId).all { it.isNotBlank() && it != "null" && it != "0" }) { "登录信息不完整，请先在趣智校园完成学校账户绑定" }
        return auth
    }
    fun validate(auth: ShowerAuth) { call("/account/info", emptyMap(), false, auth) }
    /**
     * 余额：**只查趣智校园钱包**（0.8.0）。
     *
     * 原先会先打 `/settlement/campus/userInfo` 探一卡通，失败再回落到钱包——
     * 临大没有一卡通，那一次请求是**每次都白打**的，已去掉。
     * 其他学校若需要一卡通，可在此处补分支（目前按用户确认的口径只保留钱包）。
     */
    fun balance(auth: ShowerAuth): ShowerBalance {
        val data = call("/account/wallet", emptyMap(), false, auth).optJSONObject("data")
        val amount = money(data?.optString("money")) ?: throw IOException("服务未返回余额，请稍后重试")
        return ShowerBalance(amount, "趣智校园钱包余额")
    }
    /**
     * 账单列表（近 N 个自然月）。
     *
     * @param month 形如 `2026-12`
     */
    fun billList(auth: ShowerAuth, month: String): List<ShowerBill> {
        val json = call("/order/query/account/bill/list", mapOf("month" to month, "billRequestType" to "2"), false, auth)
        val list = json.optJSONArray("data") ?: return emptyList()
        val out = mutableListOf<ShowerBill>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val dto = item.optJSONObject("consumeBillDTO") ?: item
            val orderId = dto.optString("orderId").takeUnless { it == "null" }.orEmpty()
            if (orderId.isBlank()) continue
            out += ShowerBill(
                orderId = orderId,
                orderNo = dto.optString("orderNo").takeUnless { it == "null" || it.isBlank() },
                consumeDate = dto.optString("consumeDate").orEmpty(),
                consumeMoney = dto.optString("consumeMoney").orEmpty(),
                description = dto.optString("description").orEmpty(),
                deviceTypeName = dto.optString("deviceTypeName").takeUnless { it == "null" || it.isBlank() },
                deviceDescription = dto.optString("deviceDescription").takeUnless { it == "null" || it.isBlank() },
                sourceProjectId = item.optString("sourceProjectId").takeUnless { it == "null" || it.isBlank() },
                sourceAccountId = item.optString("sourceAccountId").takeUnless { it == "null" || it.isBlank() },
            )
        }
        return out
    }

    /** 账单详情（传 orderId + consumeDate）。 */
    fun billDetail(auth: ShowerAuth, orderId: String, consumeDate: String): JSONObject? =
        call("/order/query/account/bill/detail", mapOf("orderId" to orderId, "consumeDate" to consumeDate), false, auth)
            .optJSONObject("data")

    fun device(auth: ShowerAuth, mac: String) = ShowerDevice.from(call("/device/info/mac", mapOf("macAddress" to mac), false, auth).getJSONObject("data"))
    fun query(auth: ShowerAuth, sn: String): ShowerOrder {
        val json = call("/order/tcpDevice/query/rateOrder/using", mapOf("xfModel" to "0", "snCode" to sn), true, auth, true)
        val data = json.optJSONObject("data")
        val number = data?.optString("orderNo")?.takeUnless { it == "null" }.orEmpty()
        val active = json.optInt("errorCode") == 307 || number.isNotBlank()
        // 缺少归属时不能把他人的用水订单认作本人的。
        return ShowerOrder(active, data?.optBoolean("isOwner", false) == true, number)
    }
    fun start(auth: ShowerAuth, sn: String) { call("/order/tcpDevice/downRate/rateOrder", mapOf("xfModel" to "0", "snCode" to sn), true, auth) }
    fun opened(auth: ShowerAuth, sn: String): String? = downRateResult(auth, sn)?.takeIf { it.opened }?.orderNo

    /**
     * 查开阀结果（含自动关停秒数）。
     *
     * @return 无 data 时返回 null（网络层异常仍抛 IOException，由调用方决定是否忽略）
     */
    fun downRateResult(auth: ShowerAuth, sn: String): ShowerDownRateResult? {
        val data = call("/order/tcpDevice/query/downRateResult", mapOf("snCode" to sn), true, auth)
            .optJSONObject("data") ?: return null
        fun optIntOrNull(k: String): Int? = data.optString(k).takeIf { it.isNotBlank() && it != "null" }
            ?.toIntOrNull() ?: data.optInt(k, -1).takeIf { data.has(k) && data.optInt(k, -1) >= 0 }
        return ShowerDownRateResult(
            orderNo = data.optString("orderNo").takeUnless { it == "null" || it.isBlank() },
            autoDisConTime = optIntOrNull("autoDisConTime")?.takeIf { it > 0 },
            state = optIntOrNull("state"),
            result = optIntOrNull("result"),
            preDeductMoney = data.optDouble("preDeductMoney").takeUnless { it.isNaN() },
            rate = data.optDouble("rate").takeUnless { it.isNaN() },
            snCode = data.optString("snCode").takeUnless { it == "null" || it.isBlank() },
        )
    }
    fun stop(auth: ShowerAuth, sn: String, order: String) { call("/order/tcpDevice/closeOrder", mapOf("snCode" to sn, "orderNo" to order), true, auth) }
    fun bleRate(auth: ShowerAuth, device: ShowerDevice, state: DeviceQueryState): ShowerBleRate {
        require(device.deviceId > 0 && device.controlMac.matches(Regex("[0-9A-F]{12}"))) { "设备信息不完整，请重新绑定" }
        val signature = BleSignBuilder.signRateOrder(auth.loginCode, auth.phone, device.deviceId.toString(), "0", state.randomNumber)
            ?: throw IOException("蓝牙请求签名失败")
        val data = call("/order/bluetooth/app/downRate/rateOrder", mapOf(
            "deviceId" to device.deviceId.toString(), "macAddress" to device.controlMac,
            "macType" to BleSignBuilder.macType(state.devType, state.a1),
            "bigTypeId" to device.bigTypeId.toString(), "smallTypeId" to device.smallTypeId.toString(),
            "protocolType" to state.protocolType, "randomNumber" to state.randomNumber.lowercase(),
            "xfModel" to "0", "signature" to signature), true, auth).optJSONObject("data")
            ?: throw IOException("服务未返回蓝牙费率")
        val raw = com.haooz.chedule.shower.ble.BleFrame.fromHex(data.optString("downData"))
            ?.takeIf { it.isNotEmpty() } ?: throw IOException("服务返回的蓝牙费率无效")
        return ShowerBleRate(raw, data.optString("consumeDate"),
            data.optString("orderNo").takeUnless { it == "null" }.orEmpty().ifBlank { data.optString("liquidOrderNo").takeUnless { it == "null" }.orEmpty() })
    }
    fun bleUpload(
        auth: ShowerAuth,
        state: DeviceQueryState,
        payload: ByteArray,
        rawFrameText: String? = null,
    ): ShowerBleUpload {
        // SDK consumption bodies are at least 42 bytes; device errors are not billing data.
        if (payload.size < 42 || payload[0].toInt() and 0xFF != 0x80)
            throw IOException("设备返回的消费数据无效，请靠近设备后重试")
        // 新版 /order/bluetooth/app/upload/data 要求 xfData 是带 `#` 前缀的完整线上帧文本
        // （不含 \n），并且**上传值与参与签名的大小写必须一致**。
        val xfData = (rawFrameText?.takeIf { it.startsWith("#") }
            ?: com.haooz.chedule.shower.ble.BleFrame.frameTextForPayload(
                com.haooz.chedule.shower.ble.BleController.CMD_COLLECT,
                payload,
            )).lowercase()
        val signature = BleSignBuilder.signUpload(auth.loginCode, auth.phone, xfData) ?: throw IOException("结算签名失败")
        val data = call("/order/bluetooth/app/upload/data", mapOf(
            "protocolType" to state.protocolType, "randomNumber" to state.randomNumber.lowercase(),
            "xfData" to xfData, "signature" to signature), true, auth, acceptedCodes = setOf(206, 209))
            .optJSONObject("data") ?: throw IOException("服务未返回结算数据")
        return ShowerBleUpload(data.optString("clData"))
    }
    fun bleFail(auth: ShowerAuth, consumeDate: String) {
        if (consumeDate.isBlank()) return
        val signature = BleSignBuilder.signFail(auth.loginCode, auth.phone, consumeDate) ?: return
        call("/order/bluetooth/muti/upload/fail", mapOf("consumeDate" to consumeDate, "signature" to signature), true, auth)
    }
    companion object {
        private fun money(value: String?): String? = runCatching {
            value?.takeIf { it.isNotBlank() && it != "null" }?.let { BigDecimal(it).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() }
        }.getOrNull()
        private fun md5(value: String) = MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        fun passwordHash(password: String) = md5(password).takeLast(10).uppercase()
        fun smsSecret(phone: String): String {
            require(phone.matches(Regex("1\\d{10}"))) { "请输入正确的手机号" }
            return md5(phone.take(3) + phone.takeLast(4) + "klcx")
        }
        fun deviceCode(raw: String): String? {
            val code = raw.trim().substringAfterLast(',').replace(":", "").uppercase()
            return code.takeIf { it.matches(Regex("[0-9A-F]{12}")) }
        }
    }
}

// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus.power

import android.content.Context
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

/**
 * 宿舍电费（电精灵）数据层。
 *
 * 全部走 `HttpURLConnection` + `org.json`，不引入任何新依赖；网络调用统一在
 * [Dispatchers.IO] 执行，同一操作序列内串行。接口事实见任务说明，逐条对应：
 * 会话建立（`/?id=57` 302 取 connect.sid → `/selectarea`）→ 级联 `getB` →
 * `/login` + `GET /selectmeter` 取表号 → `/phonejcbd` 解绑 → 新会话
 * `/selectmeter`(POST) → `GET /meter_main` 解析余额 → `/electricbill` → `/electricdetail`。
 */

/** 临沂大学 areaId。 */
const val DORM_AREA_ID = "57"

/** 临沂大学 areaName（拼 buildingInfo 时用）。 */
const val DORM_AREA_NAME = "临沂大学"

private const val PREFS = "dorm_power_prefs"
private const val SAMPLES_PREFS = "dorm_power_samples"
private const val KEY_THRESHOLD = "low_threshold_yuan"
private const val KEY_METERS = "meters_json"
private const val KEY_SELECTED = "selected_meter"
private const val KEY_ROOM_LABEL = "room_label"
private const val KEY_SAMPLES = "samples"

private const val UA =
    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Version/4.0 Chrome/116.0.0.0 Mobile Safari/537.36 MicroMessenger/8.0.47.2560(0x28002F30) WeChat/arm64"

// ── 数据模型 ──────────────────────────────────────────────────────────

/** 楼栋 / 楼层 / 房间统一节点。 */
data class DormNode(val id: String, val name: String)

/** 一次电表主页解析结果。字段可能因页面缺失而为 null，不编造。 */
data class DormMeterReading(
    val comAddress: String,
    val prepaidYuan: Double?,
    val subsidyYuan: Double?,
    val totalYuan: Double?,
    val cumulativeKwh: Double?,
    val meterStatus: String,
    val readAt: String,
    val pricePerKwh: Double?,
) {
    /** 主数字口径：总余额优先，退化到预付费余额。 */
    val balanceYuan: Double? get() = totalYuan ?: prepaidYuan
}

/** 当月账单。未结算时后四个字段为 null（对应接口的空字符串）。 */
data class DormMonthBill(
    val month: String,
    val startKwh: Double?,
    val endKwh: Double?,
    val usedKwh: Double?,
    val usedYuan: Double?,
)

/** 日明细一条。 */
data class DormDailyUsage(
    val date: String,
    val usedKwh: Double?,
    val usedYuan: Double?,
)

/** 一次刷新拿到的完整数据。 */
data class DormDashboard(
    val reading: DormMeterReading,
    val bill: DormMonthBill,
    val daily: List<DormDailyUsage>,
)

/** 一个房间的配置：可对应多个表号（本期单表）。 */
data class DormRoomConfig(
    val roomLabel: String,
    val meters: List<String>,
    val selectedIndex: Int = 0,
)

/** 余额按天采样。 */
data class DormSample(val epochDay: Long, val balanceYuan: Double)

// ── HTTP 客户端 ──────────────────────────────────────────────────────

/**
 * 电精灵协议客户端。
 *
 * 会话是内存 CookieJar（Map）；每次「操作序列」内部通过 [runSequence] 串行执行，
 * 遇 IOException / JSONException / 5xx 会清空 Cookie 并整段重试一次（自动重建会话）。
 */
class DormPowerApi(private val baseUrl: String = "http://bd.bdfairy.cn") {

    private val jar = LinkedHashMap<String, String>()
    private var sessionStarted = false

    // ── 会话 ──

    /** 第 1–2 步：取 connect.sid，再选临沂大学。 */
    private fun startSession() {
        jar.clear()
        sessionStarted = false
        get("/?id=$DORM_AREA_ID", followRedirects = false)
        if (jar.isEmpty()) throw IOException("无法建立宿舍电费会话")
        val res = postJson(
            "/selectarea",
            JSONObject().put("areaId", DORM_AREA_ID).put("areaName", DORM_AREA_NAME),
        )
        if (res.code >= 500) throw IOException("宿舍电费服务繁忙（${res.code}）")
        sessionStarted = true
    }

    private fun ensureSession() {
        if (!sessionStarted || jar.isEmpty()) startSession()
    }

    /**
     * 在一个操作序列内执行 [block]；失败自动重建会话后重试一次。
     * 只捕获网络 / 解析异常，不吞协程取消。
     */
    private fun <T> runSequence(block: () -> T): T {
        var lastError: Exception? = null
        for (attempt in 0 until 2) {
            try {
                return block()
            } catch (e: IOException) {
                lastError = e
                sessionStarted = false
                jar.clear()
            } catch (e: JSONException) {
                lastError = e
                sessionStarted = false
                jar.clear()
            }
        }
        throw lastError ?: IOException("宿舍电费服务请求失败")
    }

    // ── 级联（同一 session） ──

    /** 第 3 步：楼栋。 */
    fun buildings(): List<DormNode> = runSequence {
        startSession()
        val res = postJson("/getB", JSONObject().put("bID", "001001"))
        if (res.code >= 500) throw IOException("楼栋数据查询失败（${res.code}）")
        parseNodes(res.body, "floor")
    }

    /** 第 3 步：楼层（复用当前 session，保持级联）。 */
    fun floors(buildingId: String): List<DormNode> = runSequence {
        ensureSession()
        val res = postJson("/getB", JSONObject().put("fID", buildingId))
        if (res.code >= 500) throw IOException("楼层数据查询失败（${res.code}）")
        parseNodes(res.body, "room")
    }

    /** 第 3 步：房间（复用当前 session）。 */
    fun rooms(floorId: String): List<DormNode> = runSequence {
        ensureSession()
        val res = postJson("/getB", JSONObject().put("rID1", floorId))
        if (res.code >= 500) throw IOException("房间数据查询失败（${res.code}）")
        parseNodes(res.body, "room1")
    }

    // ── 绑房取表号 ──

    /**
     * 第 4–5 步：绑定房间 → 从 `/selectmeter` HTML 抓 comAddress → 必须解绑。
     * 返回该房间下的表号列表（通常一个）。
     */
    fun bindRoom(buildingInfo: String, roomId: String): List<String> = runSequence {
        startSession()
        val login = postJson(
            "/login",
            JSONObject().put("buildingInfo", buildingInfo).put("buildingID", roomId),
        )
        if (login.code >= 400) throw IOException("房间绑定失败（${login.code}）")
        val page = get("/selectmeter")
        if (page.code >= 500 || page.body.contains("errorApp")) throw IOException("读取电表号失败（${page.code}）")
        val meters = parseComAddress(page.body)
        if (meters.isEmpty()) throw IOException("未能从页面解析电表号")
        // 必须解绑，否则后续余额接口 500；失败不影响已拿到的表号。
        runCatching { postJson("/phonejcbd", JSONObject()) }
        meters
    }

    // ── 余额 / 账单 / 日明细（同一新会话序列） ──

    /**
     * 第 5–8 步：新开会话 → `/selectmeter`(POST) → `GET /meter_main` → 账单 → 日明细。
     */
    fun loadMeter(comAddress: String, month: String): DormDashboard = runSequence {
        startSession()
        val sel = postJson(
            "/selectmeter",
            JSONObject().put("comAddress", comAddress).put("hidType", "电表").put("room", ""),
        )
        if (sel.code >= 500) throw IOException("电表数据查询失败（${sel.code}）")
        val url = runCatching { JSONObject(sel.body).optString("url") }.getOrDefault("").ifBlank { "/meter_main" }
        val page = get(url)
        if (page.code >= 500 || page.body.contains("errorApp")) throw IOException("电表数据查询失败（${page.code}）")
        val reading = parseMeterMain(page.body, comAddress)
        val bill = monthBillInternal(comAddress, month)
        val daily = dailyDetailInternal(comAddress, month)
        DormDashboard(reading, bill, daily)
    }

    private fun monthBillInternal(comAddress: String, month: String): DormMonthBill {
        val res = postJson(
            "/electricbill",
            JSONObject().put("month", month).put("comAddress", comAddress),
        )
        if (res.code >= 500 || res.body.contains("errorApp")) throw IOException("电费账单查询失败（${res.code}）")
        val data = runCatching { JSONObject(res.body).optJSONObject("data") }.getOrNull()
            ?: return DormMonthBill(month, null, null, null, null)
        return DormMonthBill(
            month = data.optString("sj").ifBlank { month },
            startKwh = data.optString("qcdl").toDoubleOrNull(),
            endKwh = data.optString("qmdl").toDoubleOrNull(),
            usedKwh = data.optString("ydl").toDoubleOrNull(),
            usedYuan = data.optString("ydje").toDoubleOrNull(),
        )
    }

    private fun dailyDetailInternal(comAddress: String, month: String): List<DormDailyUsage> {
        val res = postForm(
            "/electricdetail",
            "month=" + urlEncode(month) + "&comAddress=" + urlEncode(comAddress),
        )
        if (res.code >= 500 || res.body.contains("errorApp")) throw IOException("用电明细查询失败（${res.code}）")
        return parseDaily(res.body)
    }

    // ── 解析 ──

    private fun parseNodes(body: String, key: String): List<DormNode> {
        val arr = runCatching { JSONObject(body).optJSONArray(key) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = firstString(o, "BuildingID", "FloorID", "RoomID", "ID", "id", "value")
            val name = firstString(o, "BuildingName", "FloorName", "RoomName", "Name", "name", "label")
            if (id.isBlank() && name.isBlank()) null else DormNode(id = id, name = name.ifBlank { id })
        }
    }

    private fun firstString(o: JSONObject, vararg keys: String): String {
        for (k in keys) {
            val v = o.optString(k)
            if (v.isNotBlank() && v != "null") return v.trim()
        }
        return ""
    }

    private val nearComAddress = Regex("comAddress[^0-9]{0,60}?(\\d{8,})", RegexOption.IGNORE_CASE)
    private val anyLongDigits = Regex("\\d{8,}")

    private fun parseComAddress(html: String): List<String> {
        val found = ArrayList<String>()
        nearComAddress.findAll(html).forEach { found.add(it.groupValues[1]) }
        if (found.isEmpty()) {
            anyLongDigits.findAll(html).map { it.value }.filter { it.length in 8..24 }.forEach { found.add(it) }
        }
        return found.distinct()
    }

    private val refRegex = Regex(
        "([A-Za-z_][A-Za-z0-9_]*)\\s*=\\s*ref\\(\\s*(?:'([^']*)'|\"([^\"]*)\"|([^)]*?))\\s*\\)",
        RegexOption.DOT_MATCHES_ALL,
    )

    private fun parseMeterMain(html: String, comAddress: String): DormMeterReading {
        val map = LinkedHashMap<String, String>()
        refRegex.findAll(html).forEach { m ->
            val name = m.groupValues[1]
            val value = m.groupValues[2]
                .ifBlank { m.groupValues[3].ifBlank { m.groupValues[4] } }
                .trim()
            map[name] = value
        }
        fun str(k: String): String? = map[k]?.takeIf { it.isNotBlank() && it != "null" }
        fun dbl(k: String): Double? = str(k)?.toDoubleOrNull()

        // price 在页面里是 `const price = ref(parseFloat('0.54'))`，上面那条只认 ref('...')，
        // 这里补一条包了 parseFloat/Number 的写法（0.7.3 修复「电价显示 —」）。
        val wrappedRef = Regex(
            "([A-Za-z_][A-Za-z0-9_]*)\\s*=\\s*ref\\(\\s*(?:parseFloat|Number|parseInt)\\(\\s*['\"]([^'\"]*)['\"]\\s*\\)\\s*\\)",
        )
        wrappedRef.findAll(html).forEach { m ->
            val k = m.groupValues[1]
            if (map[k].isNullOrBlank()) map[k] = m.groupValues[2].trim()
        }

        val prepaid = dbl("yffye")
        val total = dbl("zye")
        if (total == null && prepaid == null) throw IOException("未能解析电表余额")
        return DormMeterReading(
            comAddress = comAddress,
            prepaidYuan = prepaid,
            subsidyYuan = dbl("bzdye"),
            totalYuan = total,
            cumulativeKwh = dbl("zydl"),
            meterStatus = str("dbzt").orEmpty(),
            readAt = str("cbsj").orEmpty(),
            pricePerKwh = dbl("price"),
        )
    }

    private val commentsRegex = Regex(
        "comments\\s*=\\s*ref\\(\\s*JSON\\.parse\\(\\s*(['\"])(.*?)\\1\\s*\\)",
        RegexOption.DOT_MATCHES_ALL,
    )

    private fun parseDaily(html: String): List<DormDailyUsage> {
        val m = commentsRegex.find(html) ?: return emptyList()
        val raw = m.groupValues[2]
        if (raw.isBlank()) return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val sj = o.optString("sj").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            DormDailyUsage(
                date = sj,
                usedKwh = o.optString("ydl").toDoubleOrNull(),
                usedYuan = o.optString("ydje").toDoubleOrNull(),
            )
        }
    }

    // ── 底层 HTTP ──

    private class HttpResult(val code: Int, val body: String)

    private fun openConnection(path: String, method: String, followRedirects: Boolean): HttpURLConnection {
        val conn = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = followRedirects
            setRequestProperty("User-Agent", UA)
            setRequestProperty("X-Requested-With", "com.tencent.mm")
            setRequestProperty("Accept", "text/html,application/json,application/xhtml+xml,*/*")
            if (jar.isNotEmpty()) {
                setRequestProperty("Cookie", jar.entries.joinToString("; ") { "${it.key}=${it.value}" })
            }
        }
        return conn
    }

    private fun exchange(conn: HttpURLConnection, writeBody: (HttpURLConnection) -> Unit): HttpResult {
        try {
            writeBody(conn)
            val code = conn.responseCode
            captureCookies(conn)
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return HttpResult(code, body)
        } finally {
            conn.disconnect()
        }
    }

    private fun captureCookies(conn: HttpURLConnection) {
        val fields = conn.headerFields ?: return
        for ((key, values) in fields) {
            if (key == null || !key.equals("Set-Cookie", ignoreCase = true)) continue
            for (raw in values ?: emptyList()) {
                val pair = raw.substringBefore(';').trim()
                val idx = pair.indexOf('=')
                if (idx <= 0) continue
                val name = pair.substring(0, idx).trim()
                val value = pair.substring(idx + 1).trim()
                if (name.isNotEmpty()) jar[name] = value
            }
        }
    }

    private fun get(path: String, followRedirects: Boolean = true): HttpResult {
        val conn = openConnection(path, "GET", followRedirects)
        return exchange(conn) { }
    }

    private fun postJson(path: String, json: JSONObject): HttpResult {
        val conn = openConnection(path, "POST", true)
        conn.doOutput = true
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        conn.setRequestProperty("Content-Type", "application/json;charset=UTF-8")
        return exchange(conn) { c ->
            c.setFixedLengthStreamingMode(bytes.size)
            c.outputStream.use { it.write(bytes) }
        }
    }

    private fun postForm(path: String, encoded: String): HttpResult {
        val conn = openConnection(path, "POST", true)
        conn.doOutput = true
        val bytes = encoded.toByteArray(Charsets.UTF_8)
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
        return exchange(conn) { c ->
            c.setFixedLengthStreamingMode(bytes.size)
            c.outputStream.use { it.write(bytes) }
        }
    }

    private fun urlEncode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
}

// ── 本地存储 ──────────────────────────────────────────────────────────

/** 阈值、房间配置与余额采样（SharedPreferences）。 */
class DormPowerStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val samplePrefs =
        context.applicationContext.getSharedPreferences(SAMPLES_PREFS, Context.MODE_PRIVATE)
    private val dashboardPrefs = context.applicationContext.getSharedPreferences("dorm_dashboard_cache", Context.MODE_PRIVATE)

    fun cachedDashboard(month: String): DormDashboard? = runCatching {
        val config = loadConfig() ?: return null
        val meter = config.meters.getOrNull(config.selectedIndex) ?: return null
        val raw = dashboardPrefs.getString("$meter:$month", null) ?: return null
        Gson().fromJson(raw, DormDashboard::class.java)
    }.getOrNull()

    fun saveDashboard(month: String, dashboard: DormDashboard) {
        dashboardPrefs.edit().putString("${dashboard.reading.comAddress}:$month", Gson().toJson(dashboard))
            .putLong("${dashboard.reading.comAddress}:$month:at", System.currentTimeMillis()).apply()
    }

    fun dashboardUpdatedAt(month: String): Long {
        val config = loadConfig() ?: return 0L
        val meter = config.meters.getOrNull(config.selectedIndex) ?: return 0L
        return dashboardPrefs.getLong("$meter:$month:at", 0L)
    }

    /** 低余额阈值（元），默认 5f。 */
    var lowThresholdYuan: Float
        get() = prefs.getFloat(KEY_THRESHOLD, 5f)
        set(value) = prefs.edit().putFloat(KEY_THRESHOLD, value).apply()

    fun loadConfig(): DormRoomConfig? {
        val raw = prefs.getString(KEY_METERS, null) ?: return null
        val meters = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
        if (meters.isEmpty()) return null
        val selected = prefs.getInt(KEY_SELECTED, 0).coerceIn(0, meters.lastIndex)
        return DormRoomConfig(
            roomLabel = prefs.getString(KEY_ROOM_LABEL, "").orEmpty(),
            meters = meters,
            selectedIndex = selected,
        )
    }

    fun saveConfig(config: DormRoomConfig) {
        val arr = JSONArray()
        config.meters.forEach { arr.put(it) }
        prefs.edit()
            .putString(KEY_METERS, arr.toString())
            .putInt(KEY_SELECTED, config.selectedIndex.coerceAtLeast(0))
            .putString(KEY_ROOM_LABEL, config.roomLabel)
            .apply()
    }

    fun selectMeter(index: Int) {
        val cfg = loadConfig() ?: return
        if (index in cfg.meters.indices) saveConfig(cfg.copy(selectedIndex = index))
    }

    /** 全部按天采样，按 epochDay 升序。 */
    fun samples(): List<DormSample> {
        val raw = samplePrefs.getString(KEY_SAMPLES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                DormSample(o.optLong("d"), o.optDouble("b"))
            }.filter { !it.balanceYuan.isNaN() }.sortedBy { it.epochDay }
        }.getOrDefault(emptyList())
    }

    /** 写入/覆盖当天的余额采样，返回更新后的全量样本。 */
    fun appendSample(epochDay: Long, balanceYuan: Double): List<DormSample> {
        val list = samples().filterNot { it.epochDay == epochDay }.toMutableList()
        list.add(DormSample(epochDay, balanceYuan))
        list.sortBy { it.epochDay }
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("d", it.epochDay).put("b", it.balanceYuan)) }
        samplePrefs.edit().putString(KEY_SAMPLES, arr.toString()).apply()
        return list
    }
}

// ── 仓储：组合网络与存储，网络全部在 IO 线程 ──────────────────────────

/** 页面用的仓储入口。所有网络调用都在 [Dispatchers.IO]，调用方直接 suspend 使用。 */
class DormPowerRepository(context: Context) {

    private val api = DormPowerApi()
    val store = DormPowerStore(context)

    // 同一 API 实例的会话（CookieJar）不可并发访问，所有请求在这里串行化。
    private val mutex = Mutex()

    /** 刷新当前选中表号的余额 / 账单 / 日明细，成功写一条当天采样。 */
    suspend fun refresh(month: String): DormDashboard = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cfg = store.loadConfig() ?: throw IOException("尚未配置宿舍电表")
            val meter = cfg.meters.getOrNull(cfg.selectedIndex) ?: cfg.meters.firstOrNull()
                ?: throw IOException("电表号为空")
            val dashboard = api.loadMeter(meter, month)
            store.saveDashboard(month, dashboard)
            dashboard.reading.balanceYuan?.let { store.appendSample(LocalDate.now().toEpochDay(), it) }
            dashboard
        }
    }

    suspend fun buildings(): List<DormNode> = withContext(Dispatchers.IO) {
        mutex.withLock { api.buildings() }
    }

    suspend fun floors(buildingId: String): List<DormNode> = withContext(Dispatchers.IO) {
        mutex.withLock { api.floors(buildingId) }
    }

    suspend fun rooms(floorId: String): List<DormNode> = withContext(Dispatchers.IO) {
        mutex.withLock { api.rooms(floorId) }
    }

    suspend fun bindRoom(buildingInfo: String, roomId: String): List<String> = withContext(Dispatchers.IO) {
        mutex.withLock { api.bindRoom(buildingInfo, roomId) }
    }
}

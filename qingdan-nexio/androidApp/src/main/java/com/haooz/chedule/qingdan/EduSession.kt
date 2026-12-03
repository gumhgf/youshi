package com.haooz.chedule.qingdan

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

/**
 * 教务会话与成绩抓取（0.6.0，临沂大学正方 V9）。
 *
 * 会话模型：与原版教务导入共用同一个 WebView CookieManager 会话
 * （WebVPN 层 + 正方层都在 sdp.lyu.edu.cn 一个域下）。本服务用 OkHttp
 * 发请求、Cookie 与 CookieManager 双向同步——WebView 里登录（手动或
 * 自动）的成果，原生抓取立刻可用；反之亦然。
 *
 * 头号坑（规格 §1）：正方会话过期不返回 401，而是 HTTP 200 + 登录页
 * HTML。所有响应先分类：JSON 才当数据；HTML 按特征分层判过期
 * （WebVPN 层 / 正方层），绝不把登录页当数据解析。
 *
 * 接口定版（真机抓包，见 research_notes/linyi-grade-capture-fields.md）：
 * POST cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005，
 * xnm（学年）/ xqm（3=第一学期，12=第二学期）/ kcbj（课程标记）+
 * queryModel 分页（默认 15 条/页，必须取全）。
 *
 * 个人字段（xh/xm/bj/sfzh）在解析时直接丢弃，不进模型、不落缓存、
 * 不进备份。
 */

/** 会话失效分层：WebVPN 层与正方层的续登顺序不同（先 VPN 后正方）。 */
enum class EduExpireLayer { WEBVPN, ZHENGFANG }

data class EduGrade(
    val kcmc: String,
    val cj: String,
    val bfzcj: String,
    val xf: String,
    val jd: String,
    val xfjd: String,
    val kch: String,
    val kcxzmc: String,
    /** 考试性质文本（ksxzmc 优先，缺失时回落 ksxz 代码字段，联调对表点）。 */
    val ksxzText: String,
    val jxbmc: String,
    val jsxm: String,
    val xnmmc: String,
    val xqmmc: String,
    val xnm: String,
    val xqm: String,
    val kclbmc: String,
    val khfsmc: String,
    val kcbj: String,
) {
    /** 学期分组键与标题（xnmmc 形如 2025-2026、xqmmc 为 1/2）。 */
    /**
     * 人话学期名。正方的 `xqmmc` 实际给的是代码（3 / 12 / 16），直接拼会变成
     * 「第 3 学期」这种鬼话；能换算就换算，换算不了再退回原始字段。
     */
    val termLabel: String
        get() {
            val year = xnm.toIntOrNull()
            val quarter = when (xqm.trim()) {
                "3" -> "第一学期"
                "12" -> "第二学期"
                "16" -> "第三学期"
                else -> ""
            }
            return if (year != null && quarter.isNotEmpty()) {
                "$year-${year + 1} 学年 · $quarter"
            } else {
                "${xnmmc} 学年 · 第 ${xqmmc} 学期"
            }
        }

    val creditValue: Double get() = xf.toDoubleOrNull() ?: 0.0

    /** 不合格判定：百分制 <60、数字成绩 <60、或等级为不及格/不合格。 */
    val isFail: Boolean
        get() {
            bfzcj.toDoubleOrNull()?.let { return it < 60.0 }
            cj.toDoubleOrNull()?.let { return it < 60.0 }
            return cj == "不及格" || cj == "不合格"
        }

    val isMakeupOrRetake: Boolean
        get() = ksxzText.contains("补考") || ksxzText.contains("重修")

    /** 补考/重修且及格 → 页面口径标蓝。 */
    val isMakeupPass: Boolean get() = isMakeupOrRetake && !isFail
}

sealed interface EduGradesResult {
    data class Success(
        val items: List<EduGrade>,
        val totalResult: Int,
        val fetchedAt: Long,
    ) : EduGradesResult

    data class SessionExpired(val layer: EduExpireLayer) : EduGradesResult
    data class NetworkFailure(val message: String) : EduGradesResult
    data class ParseFailure(val message: String) : EduGradesResult
}

sealed interface EduProbeResult {
    data object Valid : EduProbeResult
    data class Expired(val layer: EduExpireLayer) : EduProbeResult
    data class NetworkFailure(val message: String) : EduProbeResult
}

object EduSession {
    /** 临沂大学 WebVPN 改写后的正方基址（哈希段为临沂部署固定标识）。 */
    const val JW_BASE =
        "https://sdp.lyu.edu.cn/https/webvpn3146b55e2aeee09087ebc4ebe6dbd770/jwglxt/"

    /** WebVPN 入口（自动登录的起点；登录链以真机页面为准，多策略定位）。 */
    const val WEBVPN_ENTRY = "https://sdp.lyu.edu.cn/"

    const val GRADES_PAGE_URL =
        JW_BASE + "cjcx/cjcx_cxDgXscj.html?gnmkdm=N305005&layout=default"
    private const val GRADES_QUERY_URL =
        JW_BASE + "cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005"
    const val LOGIN_URL = JW_BASE + "xtgl/login_slogin.html"

    private const val PAGE_SIZE = 100
    private const val MAX_PAGES = 25

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    @Volatile
    private var userAgent: String? = null

    /**
     * 教务（WebVPN）对移动 UA 不友好：同样的会话，手机 UA 常常拿到 500 或空壳页。
     * 一律用桌面 UA，与手动登录页的「桌面版」保持一致。
     */
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private fun ua(context: Context): String {
        userAgent?.let { return it }
        val value = DESKTOP_UA
        return value
    }

    // ── Cookie 桥（OkHttp ↔ CookieManager 双向同步）────────────

    private fun execute(context: Context, request: Request): Response {
        val url = request.url
        val cookieManager = CookieManager.getInstance()
        val builder = request.newBuilder()
            .header("User-Agent", ua(context))
        cookieManager.getCookie(url.toString())?.takeIf { it.isNotBlank() }?.let {
            builder.header("Cookie", it)
        }
        val response = client.newCall(builder.build()).execute()
        response.headers("Set-Cookie").forEach { setCookie ->
            cookieManager.setCookie(url.toString(), setCookie)
        }
        cookieManager.flush()
        return response
    }

    // ── 登录页分类 ────────────────────────────────────────────

    /**
     * 判断一份 HTML 是不是登录页、是哪一层。返回 null = 不像登录页。
     * 正方登录页特征：login_slogin 引用 / yhm+mm 输入框组合；
     * WebVPN 登录页特征：已跳出 /jwglxt/ 改写路径且页面含登录表单。
     */
    private fun classifyLoginPage(html: String, finalUrl: String): EduExpireLayer? {
        if (html.contains("login_slogin") ||
            (html.contains("id=\"yhm\"") && html.contains("type=\"password\""))
        ) {
            return EduExpireLayer.ZHENGFANG
        }
        val url = finalUrl.lowercase()
        if (!finalUrl.contains("/jwglxt/") &&
            (url.contains("login") || html.contains("type=\"password\""))
        ) {
            return EduExpireLayer.WEBVPN
        }
        return null
    }

    // ── 会话探活 ──────────────────────────────────────────────

    fun probe(context: Context): EduProbeResult {
        return try {
            val request = Request.Builder().url(GRADES_PAGE_URL).get().build()
            execute(context, request).use { response ->
                val body = response.body?.string().orEmpty()
                val finalUrl = response.request.url.toString()
                val layer = classifyLoginPage(body, finalUrl)
                if (layer != null) EduProbeResult.Expired(layer)
                else EduProbeResult.Valid
            }
        } catch (e: Exception) {
            EduProbeResult.NetworkFailure(e.message ?: "网络异常")
        }
    }

    /**
     * 取任意教务页面的 HTML（带会话 Cookie + 登录页识别）。
     *
     * 学业分析（v0.6.7）用：`xsxyqk_cxXsxyqkIndex.html` 的学分树是服务端写在
     * 内联脚本里的模板片段，所以拿到 HTML 就能直接正则解析，不需要跑 JS。
     * 返回 null = 网络失败或又被打回登录页。
     */
    fun fetchPage(context: Context, url: String): String? {
        return try {
            val request = Request.Builder().url(url).get().build()
            execute(context, request).use { response ->
                val body = response.body?.string().orEmpty()
                val layer = classifyLoginPage(body, response.request.url.toString())
                if (layer != null || !response.isSuccessful) null else body
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * POST 一个表单接口（学业情况的课程明细接口用）。
     *
     * 这两个接口（`xsxyqk_cxJxzxjhxfyqKcxx/FKcxx.html`）返回的就是 JSON 数组：
     * 每门课 17 个字段（课号/课名/学分/学时/性质/类别/修读状态/计划学年学期/
     * 实际学年学期/成绩/最高分/绩点/是否计划课程…）。会话过期时仍会 200 回
     * 一个登录页 HTML，所以这里照旧用 [classifyLoginPage] 兜底。
     */
    fun postForm(context: Context, url: String, form: FormBody): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Referer", GRADES_PAGE_URL)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .post(form)
                .build()
            execute(context, request).use { response ->
                val body = response.body?.string().orEmpty()
                val layer = classifyLoginPage(body, response.request.url.toString())
                if (layer != null || !response.isSuccessful) null else body
            }
        } catch (e: Exception) {
            null
        }
    }

    // ── 成绩查询（取全部分页）────────────────────────────────

    fun fetchGrades(
        context: Context,
        xnm: Int?,
        xqm: Int?,
        kcbj: String?,
    ): EduGradesResult {
        val collected = mutableListOf<EduGrade>()
        var total = -1
        var page = 1
        while (page <= MAX_PAGES) {
            val form = FormBody.Builder()
                .add("xnm", xnm?.toString() ?: "")
                .add("xqm", xqm?.toString() ?: "")
                .add("kcbj", kcbj ?: "")
                .add("queryModel.showCount", PAGE_SIZE.toString())
                .add("queryModel.currentPage", page.toString())
                .add("queryModel.sortName", "xnmmc asc,xqmmc asc,kch asc")
                .add("queryModel.sortOrder", "asc")
                .add("_search", "false")
                .add("nd", System.currentTimeMillis().toString())
                .add("time", "1")
                .build()
            val request = Request.Builder()
                .url(GRADES_QUERY_URL)
                .header("Referer", GRADES_PAGE_URL)
                .header("X-Requested-With", "XMLHttpRequest")
                .post(form)
                .build()
            val body: String
            val finalUrl: String
            try {
                execute(context, request).use { response ->
                    body = response.body?.string().orEmpty()
                    finalUrl = response.request.url.toString()
                }
            } catch (e: Exception) {
                return EduGradesResult.NetworkFailure(e.message ?: "网络异常")
            }
            val trimmed = body.trimStart()
            if (!trimmed.startsWith("{")) {
                // 非 JSON：先判是不是登录页（200 伪装过期），再判解析失败
                classifyLoginPage(body, finalUrl)?.let {
                    return EduGradesResult.SessionExpired(it)
                }
                return EduGradesResult.ParseFailure("教务返回了非成绩数据（可能页面已改版）")
            }
            val root = runCatching { JSONObject(trimmed) }.getOrNull()
                ?: return EduGradesResult.ParseFailure("成绩数据解析失败")
            if (total < 0) total = root.optInt("totalResult", -1)
            val pageItems = parseItems(root.optJSONArray("items"))
            if (pageItems.isEmpty()) break
            collected += pageItems
            if (total >= 0 && collected.size >= total) break
            page++
        }
        if (total < 0) {
            return EduGradesResult.ParseFailure("成绩数据缺少 totalResult")
        }
        return EduGradesResult.Success(
            items = collected,
            totalResult = total,
            fetchedAt = System.currentTimeMillis(),
        )
    }

    /** 把正方的 items 数组解析成模型（个人字段在此丢弃）。0.6.3 起网页外壳复用同一条路径。 */
    fun parseItems(array: JSONArray?): List<EduGrade> {
        if (array == null) return emptyList()
        val result = mutableListOf<EduGrade>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            // 个人字段（xh/xm/bj/sfzh）在此丢弃，永不进入模型与缓存
            result += EduGrade(
                kcmc = o.optString("kcmc"),
                cj = o.optString("cj"),
                bfzcj = o.optString("bfzcj"),
                xf = o.optString("xf"),
                jd = o.optString("jd"),
                xfjd = o.optString("xfjd"),
                kch = o.optString("kch"),
                kcxzmc = o.optString("kcxzmc"),
                ksxzText = o.optString("ksxzmc").ifEmpty { o.optString("ksxz") },
                jxbmc = o.optString("jxbmc"),
                jsxm = o.optString("jsxm"),
                xnmmc = o.optString("xnmmc"),
                xqmmc = o.optString("xqmmc"),
                xnm = o.optString("xnm"),
                xqm = o.optString("xqm"),
                kclbmc = o.optString("kclbmc"),
                khfsmc = o.optString("khfsmc"),
                kcbj = o.optString("kcbj"),
            )
        }
        return result
    }

    /** 退出教务登录：清掉 WebView 会话 Cookie（导入链路同受影响，页面有说明）。 */
    fun clearSessionCookies() {
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies(null)
        cookieManager.flush()
    }
}

/**
 * 成绩本地缓存（离线看上次结果）：只存 EduGrade 字段（个人字段已在
 * 解析时丢弃）。落 filesDir 独立文件——统一备份只打包 backup.json /
 * manifest / 说明 / attachments 目录，本文件永不入包。
 */
object EduGradeCache {
    private const val FILE_NAME = "edu_grades_cache.json"

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    fun save(context: Context, items: List<EduGrade>, fetchedAt: Long) {
        runCatching {
            val array = JSONArray()
            items.forEach { g ->
                array.put(
                    JSONObject()
                        .put("kcmc", g.kcmc).put("cj", g.cj).put("bfzcj", g.bfzcj)
                        .put("xf", g.xf).put("jd", g.jd).put("xfjd", g.xfjd)
                        .put("kch", g.kch).put("kcxzmc", g.kcxzmc)
                        .put("ksxzText", g.ksxzText).put("jxbmc", g.jxbmc)
                        .put("jsxm", g.jsxm).put("xnmmc", g.xnmmc)
                        .put("xqmmc", g.xqmmc).put("xnm", g.xnm).put("xqm", g.xqm)
                        .put("kclbmc", g.kclbmc).put("khfsmc", g.khfsmc)
                        .put("kcbj", g.kcbj),
                )
            }
            val root = JSONObject().put("fetchedAt", fetchedAt).put("items", array)
            file(context).writeText(root.toString())
        }
    }

    /** 返回 (成绩列表, 同步时间)；无缓存或损坏返回 null。 */
    fun load(context: Context): Pair<List<EduGrade>, Long>? = runCatching {
        val target = file(context)
        if (!target.isFile) return null
        val root = JSONObject(target.readText())
        val array = root.optJSONArray("items") ?: return null
        val items = mutableListOf<EduGrade>()
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            items += EduGrade(
                kcmc = o.optString("kcmc"), cj = o.optString("cj"),
                bfzcj = o.optString("bfzcj"), xf = o.optString("xf"),
                jd = o.optString("jd"), xfjd = o.optString("xfjd"),
                kch = o.optString("kch"), kcxzmc = o.optString("kcxzmc"),
                ksxzText = o.optString("ksxzText"), jxbmc = o.optString("jxbmc"),
                jsxm = o.optString("jsxm"), xnmmc = o.optString("xnmmc"),
                xqmmc = o.optString("xqmmc"), xnm = o.optString("xnm"),
                xqm = o.optString("xqm"), kclbmc = o.optString("kclbmc"),
                khfsmc = o.optString("khfsmc"), kcbj = o.optString("kcbj"),
            )
        }
        items to root.optLong("fetchedAt", 0L)
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}

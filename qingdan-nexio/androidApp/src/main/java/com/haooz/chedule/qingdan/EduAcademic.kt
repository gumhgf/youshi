package com.haooz.chedule.qingdan

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 学业分析（v0.6.7）：解析「学生学业情况查询」页（N105515）的培养方案学分树。
 *
 * 学校这个页面是服务端把整棵树塞进内联脚本、再由 jQuery 拼成 DOM 的，
 * 所以**不需要跑 JS**：HTML 里每个节点都是一段
 * `<li id='liXXX' …><p class='title1' yxxf='16.0' yqzdxf='29' sftg='0'>"通识必修课&nbsp;"…`
 * 的模板片段，直接正则抽 `yxxf`（获得学分）、`yqzdxf`（要求学分）、`sftg`（是否达标）
 * 与节点名、父节点 id 即可复现页面上那棵树（真机实测 26 个节点与渲染结果一致）。
 *
 * 页面顶部还有一段纯文本统计：GPA、计划课程门数、通过/未通过/未修/在读、计划外通过。
 * 二者合起来就能做「还差多少学分、哪块必须修、哪块要自己选」的预测。
 */
object EduAcademic {

    const val PAGE_URL =
        EduSession.JW_BASE + "xsxy/xsxyqk_cxXsxyqkIndex.html?gnmkdm=N105515&layout=default"

    /** 树上的一个节点（培养方案模块）。 */
    data class Module(
        val id: String,
        val parentId: String?,
        val name: String,
        val required: Double,
        val earned: Double,
        val satisfied: Boolean,
        /** 判定方式：`and` = 全部满足、`or` = 满足其一、空 = 叶子 */
        val op: String,
    )

    /** 页面顶部统计。 */
    data class Summary(
        val gpa: Double? = null,
        val planCount: Int? = null,
        val passed: Int? = null,
        val failed: Int? = null,
        val notTaken: Int? = null,
        val inProgress: Int? = null,
        val extraPassed: Int? = null,
        val extraFailed: Int? = null,
        val statTime: String? = null,
    )

    data class Data(
        val summary: Summary,
        val modules: List<Module>,
        val savedAt: Long,
        /** 页面里就有 `<input name="xh_id" value="…">`，拿它去查课程明细，不用再问一次账号。 */
        val studentId: String? = null,
    )

    /**
     * 培养方案里的一门课（课程明细接口返回的一条，17 个字段里我们保留 12 个）。
     *
     * `status`：`1` 在读、`2` 未通过、`3` 未修、`4` 通过。
     * `planTerm` 是「教学运行学年学期」——**未修的课也有**，所以能排出
     * 「这门课本来安排在哪学期」，这是做未来规划的关键。
     */
    data class Course(
        val kch: String,
        val name: String,
        val credit: Double,
        val status: String,
        val planTerm: String,
        val realTerm: String,
        val score: String,
        val gpa: Double?,
        val kind: String,
        val category: String,
        val hours: String,
        val inPlan: Boolean,
        val nodeId: String,
    ) {
        val passed: Boolean get() = status == "4"
        val failed: Boolean get() = status == "2"
        val inProgress: Boolean get() = status == "1"
        val notTaken: Boolean get() = status == "3"
    }

    // ── 解析 ──────────────────────────────────────────────

    private val nodeBlock = Regex("<li id='(li[A-Z0-9]+)'([\\s\\S]*?)(?=<li id='li[A-Z0-9]+'|\\z)")
    private val creditAttr = Regex("yxxf='([\\d.]*)' yqzdxf='([\\d.]*)' sftg='([\\d]*)'")
    private val namePattern = Regex("sftg='\\d+' ?>[\\s\\S]{0,200}?\"([^\"&<]{2,40})&nbsp;\"")
    private val parentPattern = Regex("appendTo\\(\\$\\(\"#(li[A-Z0-9]*)\"\\)\\)")

    /** 学号：页面把 `<input name="xh_id" value="…" id="xh_id"/>` 直接写死在 HTML 里。 */
    private val studentIdInput = Regex("<input[^>]*[\"' ]xh_id[\"' ][^>]*>")
    private val valueAttr = Regex("value=\"([^\"]+)\"")

    private fun parseStudentId(html: String): String? =
        studentIdInput.find(html)?.value?.let { valueAttr.find(it)?.groupValues?.get(1)?.trim() }

    fun parse(html: String, savedAt: Long = System.currentTimeMillis()): Data {
        val modules = LinkedHashMap<String, Module>()
        for (m in nodeBlock.findAll(html)) {
            val id = m.groupValues[1]
            if (modules.containsKey(id)) continue
            val body = m.groupValues[2]
            val attrs = creditAttr.find(body) ?: continue
            val name = namePattern.find(body)?.groupValues?.get(1)?.trim()
            if (name.isNullOrBlank()) continue
            val parentId = parentPattern.find(body)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
            modules[id] = Module(
                id = id,
                parentId = parentId,
                name = name,
                required = attrs.groupValues[2].toDoubleOrNull() ?: 0.0,
                earned = attrs.groupValues[1].toDoubleOrNull() ?: 0.0,
                satisfied = attrs.groupValues[3] == "1",
                op = when {
                    body.contains("并且") -> "and"
                    body.contains("或者") -> "or"
                    else -> ""
                },
            )
        }
        return Data(
            summary = parseSummary(html),
            modules = modules.values.toList(),
            savedAt = savedAt,
            studentId = parseStudentId(html),
        )
    }

    private fun parseSummary(html: String): Summary {
        // 只取 <script> 之前的可见文本，避免把模板字符串里的话误判成统计
        // 页头统计夹在 HTML 里、四周全是 <script> 模板；先把脚本块剔掉再剥标签，
        // 否则「计划总课程 148 门」这类文字会被模板里的同名片段污染。
        val head = html.replace(Regex("<script[\\s\\S]*?</script>"), " ")
            .replace(Regex("<[^>]+>"), " ")
        val text = head.replace("&nbsp;", " ").replace(Regex("\\s+"), " ")
        fun i(pattern: String): Int? =
            Regex(pattern).find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()

        return Summary(
            gpa = Regex("平均学分绩点\\s*（GPA）：\\s*([\\d.]+)")
                .find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull(),
            planCount = i("计划总课程\\s*(\\d+)\\s*门"),
            passed = i("通过\\s*(\\d+)\\s*门"),
            failed = i("未通过\\s*(\\d+)\\s*门"),
            notTaken = i("未修\\s*(\\d+)\\s*门"),
            inProgress = i("在读\\s*(\\d+)\\s*门"),
            extraPassed = Regex("计划外\\s*：\\s*通过\\s*(\\d+)\\s*门")
                .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull(),
            extraFailed = Regex("计划外\\s*：\\s*通过\\s*\\d+\\s*门\\s*，\\s*未通过\\s*(\\d+)\\s*门")
                .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull(),
            statTime = Regex("统计时间\\s*([\\d\\-:\\s]{10,20}?)之前有效")
                .find(text)?.groupValues?.getOrNull(1)?.trim(),
        )
    }

    // ── 获取 / 缓存 ───────────────────────────────────────

    private fun cacheFile(context: Context) = File(context.filesDir, "edu_academic.json")

    suspend fun fetch(context: Context): Data? = withContext(Dispatchers.IO) {
        val html = EduSession.fetchPage(context, PAGE_URL) ?: return@withContext null
        if (html.isBlank() || html.contains("login_slogin")) return@withContext null
        val data = parse(html)
        if (data.modules.isEmpty()) return@withContext null
        runCatching { cacheFile(context).writeText(encode(data)) }
        data
    }

    fun loadCached(context: Context): Data? = runCatching {
        val file = cacheFile(context)
        if (!file.exists()) return null
        decode(file.readText())
    }.getOrNull()

    private fun encode(data: Data): String = JSONObject().apply {
        put("savedAt", data.savedAt)
        data.studentId?.let { put("studentId", it) }
        put("summary", JSONObject().apply {
            data.summary.gpa?.let { put("gpa", it) }
            data.summary.planCount?.let { put("planCount", it) }
            data.summary.passed?.let { put("passed", it) }
            data.summary.failed?.let { put("failed", it) }
            data.summary.notTaken?.let { put("notTaken", it) }
            data.summary.inProgress?.let { put("inProgress", it) }
            data.summary.extraPassed?.let { put("extraPassed", it) }
            data.summary.extraFailed?.let { put("extraFailed", it) }
            data.summary.statTime?.let { put("statTime", it) }
        })
        put("modules", JSONArray().apply {
            data.modules.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    m.parentId?.let { put("parentId", it) }
                    put("name", m.name)
                    put("required", m.required)
                    put("earned", m.earned)
                    put("satisfied", m.satisfied)
                    put("op", m.op)
                })
            }
        })
    }.toString()

    private fun decode(raw: String): Data {
        val obj = JSONObject(raw)
        val summary = obj.optJSONObject("summary")
        val modules = buildList {
            val array = obj.optJSONArray("modules") ?: JSONArray()
            for (index in 0 until array.length()) {
                val m = array.optJSONObject(index) ?: continue
                add(
                    Module(
                        id = m.optString("id"),
                        parentId = m.optString("parentId").takeIf { it.isNotBlank() },
                        name = m.optString("name"),
                        required = m.optDouble("required", 0.0),
                        earned = m.optDouble("earned", 0.0),
                        satisfied = m.optBoolean("satisfied"),
                        op = m.optString("op"),
                    ),
                )
            }
        }
        return Data(
            summary = Summary(
                gpa = summary?.optDoubleOrNull("gpa"),
                planCount = summary?.optIntOrNull("planCount"),
                passed = summary?.optIntOrNull("passed"),
                failed = summary?.optIntOrNull("failed"),
                notTaken = summary?.optIntOrNull("notTaken"),
                inProgress = summary?.optIntOrNull("inProgress"),
                extraPassed = summary?.optIntOrNull("extraPassed"),
                extraFailed = summary?.optIntOrNull("extraFailed"),
                statTime = summary?.optString("statTime")?.takeIf { it.isNotBlank() },
            ),
            modules = modules,
            savedAt = obj.optLong("savedAt", 0L),
            studentId = obj.optString("studentId").takeIf { it.isNotBlank() },
        )
    }

    // ── 课程明细（v0.6.8）────────────────────────────────────
    //
    // 学业情况页的课程明细不在 HTML 里：点模块时页面发两个 POST
    //（`xsxyqk_cxJxzxjhxfyqKcxx/FKcxx.html`），各回一个 JSON 数组。
    // 实抓 150 门与页头统计逐项对上（148 计划内 + 2 计划外），所以这条路是完整的。

    private fun coursesFile(context: Context) = File(context.filesDir, "edu_academic_courses.json")

    /** 教学运行学年学期：9–1 月属第一学期（xq=3），2–8 月属第二学期（xq=12）。 */
    private fun runTerm(today: LocalDate): Pair<Int, Int> = when (today.monthValue) {
        9, 10, 11, 12 -> today.year to 3
        1 -> today.year - 1 to 3
        else -> today.year - 1 to 12
    }

    suspend fun fetchCourses(
        context: Context,
        data: Data,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): List<Course>? = withContext(Dispatchers.IO) {
        // 旧缓存可能是 parseStudentId 修好之前写下的（studentId 为空），
        // 这时重新抓一次页面把学号补上，而不是直接放弃。
        var studentId = data.studentId
        if (studentId.isNullOrBlank()) {
            studentId = fetch(context)?.studentId
        }
        if (studentId.isNullOrBlank()) {
            android.util.Log.w("EduAcademic", "fetchCourses: 拿不到学号，放弃")
            return@withContext null
        }
        val (xn, xq) = runTerm(LocalDate.now())
        val collected = LinkedHashMap<String, Course>()
        // 只对叶子模块发请求：父模块的响应会把整棵子树的课都吐回来，
        // 既浪费请求又会让同一门课在父/子两级重复出现。
        val parentIds = data.modules.mapNotNull { it.parentId }.toSet()
        val nodes = data.modules.filter { it.id.isNotBlank() && it.id !in parentIds }
        nodes.forEachIndexed { index, module ->
            fetchModuleCourses(context, module.id, studentId, xn, xq).forEach { course ->
                collected.putIfAbsent(course.kch.ifBlank { course.name }, course)
            }
            withContext(Dispatchers.Main) { onProgress(index + 1, nodes.size) }
        }
        android.util.Log.d("EduAcademic", "fetchCourses: nodes=${nodes.size} courses=${collected.size} xn=$xn xq=$xq")
        if (collected.isEmpty()) return@withContext null
        val list = collected.values.toList()
        runCatching { coursesFile(context).writeText(encodeCourses(list)) }
        list
    }

    private fun fetchModuleCourses(
        context: Context,
        nodeId: String,
        studentId: String,
        xn: Int,
        xq: Int,
    ): List<Course> {
        // 页面里 li 的 id 是 `li<方案节点 id>`，接口要的是不带前缀的那个
        val form = FormBody.Builder()
            .add("xfyqjd_id", nodeId.removePrefix("li"))
            .add("xh_id", studentId)
            .add("cjlrxn", xn.toString())
            .add("cjlrxq", xq.toString())
            .add("bkcjlrxn", xn.toString())
            .add("bkcjlrxq", xq.toString())
            .add("xscjcxkz", "0")
            .add("cjcxkzzt", "0")
            .add("cjztkz", "0")
            .add("cjzt", "")
            .build()
        val urls = listOf(
            EduSession.JW_BASE + "xsxy/xsxyqk_cxJxzxjhxfyqKcxx.html?gnmkdm=N105515",
            EduSession.JW_BASE + "xsxy/xsxyqk_cxJxzxjhxfyqFKcxx.html?gnmkdm=N105515",
        )
        return urls.flatMap { url ->
            val body = EduSession.postForm(context, url, form) ?: return@flatMap emptyList()
            val parsed = parseCourses(body, nodeId)
            android.util.Log.d(
                "EduAcademic",
                "module=" + nodeId.removePrefix("li").take(8) + " bodyLen=" + body.length + " parsed=" + parsed.size,
            )
            parsed
        }
    }

    private fun parseCourses(json: String, nodeId: String): List<Course> {
        val array = runCatching { JSONArray(json.trim()) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val name = o.optString("KCMC").trim()
                if (name.isEmpty()) continue
                add(
                    Course(
                        kch = o.optString("KCH").trim(),
                        name = name,
                        credit = o.optString("XF").toDoubleOrNull() ?: 0.0,
                        status = o.optString("XDZT").trim(),
                        planTerm = termLabel(
                            o.optString("JYXDXNMC").ifBlank { o.optString("XNMC") },
                            o.optString("JYXDXQM").ifBlank { o.optString("XQM") },
                        ),
                        realTerm = termLabel(o.optString("XNMC"), o.optString("XQM")),
                        score = o.optString("CJ").trim(),
                        gpa = o.optString("JD").toDoubleOrNull(),
                        kind = o.optString("KCXZMC").trim(),
                        category = o.optString("KCLBMC").trim(),
                        hours = o.optString("XSXXXX").trim(),
                        inPlan = o.optString("SFJHKC").trim() != "否",
                        nodeId = nodeId,
                    ),
                )
            }
        }
    }

    /** `2025-2026` + `1` → `2025-2026 第 1 学期`；学期代码 3/12 归一成 1/2。 */
    fun termLabel(year: String, term: String): String {
        if (year.isBlank()) return ""
        val no = when (term) {
            "3" -> "1"
            "12" -> "2"
            else -> term
        }
        return "$year 第 $no 学期"
    }

    fun loadCoursesCached(context: Context): List<Course>? = runCatching {
        val file = coursesFile(context)
        if (!file.exists()) return null
        decodeCourses(file.readText())
    }.getOrNull()

    private fun encodeCourses(courses: List<Course>): String = JSONArray().apply {
        courses.forEach { c ->
            put(JSONObject().apply {
                put("kch", c.kch)
                put("name", c.name)
                put("credit", c.credit)
                put("status", c.status)
                put("planTerm", c.planTerm)
                put("realTerm", c.realTerm)
                put("score", c.score)
                c.gpa?.let { put("gpa", it) }
                put("kind", c.kind)
                put("category", c.category)
                put("hours", c.hours)
                put("inPlan", c.inPlan)
                put("nodeId", c.nodeId)
            })
        }
    }.toString()

    private fun decodeCourses(raw: String): List<Course> {
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                add(
                    Course(
                        kch = o.optString("kch"),
                        name = o.optString("name"),
                        credit = o.optDouble("credit", 0.0),
                        status = o.optString("status"),
                        planTerm = o.optString("planTerm"),
                        realTerm = o.optString("realTerm"),
                        score = o.optString("score"),
                        gpa = o.optDoubleOrNull("gpa"),
                        kind = o.optString("kind"),
                        category = o.optString("category"),
                        hours = o.optString("hours"),
                        inPlan = o.optBoolean("inPlan", true),
                        nodeId = o.optString("nodeId"),
                    ),
                )
            }
        }
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? =
        if (has(key) && !isNull(key)) optDouble(key) else null

    private fun JSONObject.optIntOrNull(key: String): Int? =
        if (has(key) && !isNull(key)) optInt(key) else null

    // ── 分析 ──────────────────────────────────────────────

    /** 需要全部满足的模块（必修 / 只有一个分支的实践环节）。 */
    private val mandatoryWords = listOf("必修", "学科基础", "专业核心", "专业综合实践")

    /** 可自主选择的模块。 */
    private val electiveWords = listOf("选修", "任选", "素质拓展")

    data class Row(
        val name: String,
        val required: Double,
        val earned: Double,
        val kind: Kind,
        val children: List<Row> = emptyList(),
        val note: String? = null,
    )

    enum class Kind(val label: String) { MANDATORY("必修"), ELECTIVE("选修"), OTHER("其他") }

    data class Analysis(
        val totalRequired: Double,
        val totalEarned: Double,
        val gap: Double,
        val mandatoryGap: Double,
        val electiveGap: Double,
        val rows: List<Row>,
        val semestersLeft: Int,
        val perSemester: Double,
        val tips: List<String>,
        val progress: Float,
    )

    /** 培养方案里的四条外语线，实际只走一条。 */
    val LANGUAGES = listOf("英语", "日语", "俄语", "西班牙语")

    /**
     * 按「外语主修」算出要从统计里剔除的模块 id（含其子节点）。
     * 页面把四条线都列成 9 学分，全算进来就会凭空多出 27 学分缺口，
     * 而学生只需要修自己那条。
     */
    fun excludedModules(data: Data, language: String?): Set<String> {
        if (language.isNullOrBlank()) return emptySet()
        val byParent = data.modules.groupBy { it.parentId }
        val seeds = data.modules
            .filter { module ->
                module.name.isNotBlank() &&
                    LANGUAGES.any { module.name.contains(it) } &&
                    !module.name.contains(language)
            }
            .map { it.id }
        fun walk(id: String): List<String> =
            listOf(id) + byParent[id].orEmpty().flatMap { walk(it.id) }
        return seeds.flatMap { walk(it) }.toSet()
    }

    /**
     * 按外语主修把「大学外语」这条线的已获学分改成所选语言那一支的学分，
     * 并把差额沿父链传上去（否则 51 分里会混着别的语种的 4.5 分）。
     */
    fun applyLanguage(data: Data, language: String?): Pair<List<Module>, Double> {
        if (language.isNullOrBlank()) return data.modules to 0.0
        val byParent = data.modules.groupBy { it.parentId }
        val extra = HashMap<String, Double>()
        var delta = 0.0
        data.modules.filter { it.name.contains("外语") }.forEach { parent ->
            val kids = byParent[parent.id].orEmpty()
            val chosen = kids.filter { it.name.contains(language) }
            val others = kids.filter { k -> LANGUAGES.any { k.name.contains(it) } && !k.name.contains(language) }
            if (chosen.isNotEmpty() && others.isNotEmpty()) {
                val d = chosen.sumOf { it.earned } - parent.earned
                delta += d
                extra[parent.id] = (extra[parent.id] ?: 0.0) + d
                var cur = data.modules.firstOrNull { it.id == parent.parentId }
                var guard = 0
                while (cur != null && guard++ < 8) {
                    extra[cur.id] = (extra[cur.id] ?: 0.0) + d
                    cur = data.modules.firstOrNull { it.id == cur.parentId }
                }
            }
        }
        if (extra.isEmpty()) return data.modules to delta
        val mods = data.modules.map { m -> extra[m.id]?.let { m.copy(earned = (m.earned + it).coerceAtLeast(0.0)) } ?: m }
        return mods to delta
    }

    fun analyze(
        data: Data,
        today: LocalDate = LocalDate.now(),
        language: String? = null,
    ): Analysis {
        val allModules = applyLanguage(data, language).first
        val byParent = allModules.groupBy { it.parentId }
        // 根节点判定：父 id 为空、或是解析时残留的 "li"、或父节点根本不在集合里。
        // （早先只认 parentId == null，结果根节点被漏掉，173 学分算成了 0。）
        val ids = allModules.map { it.id }.toSet()
        val root = allModules.firstOrNull {
            it.parentId.isNullOrBlank() || it.parentId == "li" || it.parentId !in ids
        }
        val topModules = if (root != null) byParent[root.id].orEmpty() else emptyList()

        fun kindOf(module: Module): Kind = when {
            electiveWords.any { module.name.contains(it) } -> Kind.ELECTIVE
            mandatoryWords.any { module.name.contains(it) } -> Kind.MANDATORY
            else -> Kind.MANDATORY
        }

        fun toRow(module: Module): Row {
            val kids = byParent[module.id].orEmpty().map { toRow(it) }
            return Row(
                name = module.name,
                required = module.required,
                earned = module.earned,
                kind = kindOf(module),
                children = kids,
                note = when (module.op) {
                    "and" -> "全部满足"
                    "or" -> "满足其一"
                    else -> null
                },
            )
        }

        val rows = topModules.map { toRow(it) }
        val totalRequired = topModules.sumOf { it.required }
        // 父链已经在 applyLanguage 里逐级改过，这里不能再加一次 delta。
        val totalEarned = root?.earned ?: topModules.sumOf { it.earned }
        val gap = (totalRequired - totalEarned).coerceAtLeast(0.0)

        // 缺口按必修 / 选修拆开：叶子节点里 sftg=0 的都算缺口
        val excluded = excludedModules(data, language)
        val leaves = allModules.filter { module ->
            module.id !in excluded && byParent[module.id].isNullOrEmpty()
        }
        val mandatoryGap = leaves
            .filter { kindOf(it) == Kind.MANDATORY }
            .sumOf { (it.required - it.earned).coerceAtLeast(0.0) }
        var electiveGap = leaves
            .filter { kindOf(it) == Kind.ELECTIVE }
            .sumOf { (it.required - it.earned).coerceAtLeast(0.0) }

        // 门类必修/选修的缺口之和会大于总缺口：日语/俄语/西班牙语、工业自动化/智能感知
        // 这类「多条线选一条」的叶子被重复计入。按总缺口等比缩放，保证两块加起来等于总数。
        var mandatoryGapOut = mandatoryGap
        val rawSum = mandatoryGapOut + electiveGap
        if (rawSum > gap && rawSum > 0.0) {
            val scale = gap / rawSum
            mandatoryGapOut *= scale
            electiveGap *= scale
        }

        // 学制按 4 年、入学年从培养方案名里取（"2025自动化(本科)" → 2025 年 9 月入学）
        val enrollYear = Regex("(\\d{4})").find(root?.name.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
        val graduation = LocalDate.of((enrollYear ?: today.year) + 4, 6, 30)
        val monthsLeft = ChronoUnit.MONTHS.between(today.withDayOfMonth(1), graduation.withDayOfMonth(1))
        val semestersLeft = ((monthsLeft / 6).toInt() + 1).coerceIn(1, 12)
        val perSemester = if (semestersLeft > 0) gap / semestersLeft else gap

        val tips = buildList {
            add("距离 ${graduation.year} 年 6 月毕业还有约 $semestersLeft 个学期，缺口 ${fmt(gap)} 学分" +
                " → 平均每学期要修 ${fmt(perSemester)} 学分。")
            val pending = leaves
                .filter { it.required - it.earned >= 0.5 }
                .sortedByDescending { it.required - it.earned }
            pending.take(4).forEach {
                add("${it.name}：还差 ${fmt(it.required - it.earned)} 学分（要求 ${fmt(it.required)}，已获 ${fmt(it.earned)}）")
            }
            leaves.firstOrNull { it.name.contains("专业核心") && it.earned < 0.1 }?.let {
                add("专业核心 ${fmt(it.required)} 学分一门都还没拿，这部分通常排在大二、大三，别拖到最后一年。")
            }
            leaves.firstOrNull { it.name.contains("艺术鉴赏") && it.required - it.earned >= 0.5 }?.let {
                add("通识选修里的「艺术鉴赏与审美体验」有 ${fmt(it.required)} 学分下限，只能在这类课程里选，普通通识课顶不了。")
            }
            leaves.firstOrNull { it.name.contains("创新创业") && it.required - it.earned >= 0.5 }?.let {
                add("「创新创业与职业素养」另外要求 ${fmt(it.required)} 学分，和艺术类一样是分类下限。")
            }
            data.summary.failed?.takeIf { it > 0 }?.let {
                add("有 $it 门挂科：不重修就一直是缺口，下一轮选课记得先补上。")
            }
            data.summary.inProgress?.takeIf { it > 0 && it >= 10 }?.let {
                add("正在修 $it 门：这学期结束后再看一次，缺口会变小。")
            }
        }

        return Analysis(
            totalRequired = totalRequired,
            totalEarned = totalEarned,
            gap = gap,
            mandatoryGap = mandatoryGapOut,
            electiveGap = electiveGap,
            rows = rows,
            semestersLeft = semestersLeft,
            perSemester = perSemester,
            tips = tips,
            progress = if (totalRequired > 0f) (totalEarned / totalRequired).toFloat().coerceIn(0f, 1f) else 0f,
        )
    }

    fun fmt(value: Double): String {
        val rounded = Math.round(value * 10) / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
    }

    // ── 备份（0.6.9 起随统一备份包走）────────────────────────
    //
    // 学业分析是纯缓存，技术上可以重抓；但换机后没登录教务就什么都看不到，
    // 所以整段落进 qingdan 段的 `edu` 子对象（`academic` + `courses` 两项）。
    // 导出时剔掉 studentId：抓课明细时它只是请求参数，恢复后由 fetchCourses
    // 自己回退重抓，没必要把学号带进包里。

    fun exportBackup(context: Context): org.json.JSONObject? {
        val data = loadCached(context) ?: return null
        val academic = runCatching { JSONObject(encode(data)) }.getOrNull() ?: return null
        academic.remove("studentId")
        val courses = loadCoursesCached(context)
        return org.json.JSONObject().apply {
            put("academic", academic)
            if (courses != null) put("courses", org.json.JSONArray(encodeCourses(courses)))
        }
    }

    fun importBackup(context: Context, root: org.json.JSONObject) {
        root.optJSONObject("academic")?.let { o ->
            runCatching { cacheFile(context).writeText(o.toString()) }
        }
        root.optJSONArray("courses")?.let { arr ->
            runCatching { coursesFile(context).writeText(arr.toString()) }
        }
    }
}

/** 「学业分析」的显示偏好（不是敏感信息，用普通 SharedPreferences 存）。 */
object EduAcademicPrefs {
    private const val PREFS = "edu_academic_prefs"
    private const val KEY_LANGUAGE = "foreign_language"
    const val DEFAULT_LANGUAGE = "英语"

    private fun prefs(context: android.content.Context) =
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)

    fun language(context: android.content.Context): String =
        prefs(context).getString(KEY_LANGUAGE, DEFAULT_LANGUAGE) ?: DEFAULT_LANGUAGE

    fun setLanguage(context: android.content.Context, value: String) {
        prefs(context).edit().putString(KEY_LANGUAGE, value).apply()
    }
}

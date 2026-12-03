package com.haooz.chedule.qingdan

import android.content.Context
import com.haooz.chedule.data.storage.SqliteStorage
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** 一次同步的快照（只记聚合量，供学期趋势）。 */
data class EduSnapshot(
    val fetchedAt: Long,
    val gradeCount: Int,
    val credits: Double,
    val weightedGpa: Double?,
    val weightedScore: Double?,
)

/** 单个学期的聚合。 */
data class EduTermStat(
    val termKey: String,
    val termLabel: String,
    val count: Int,
    val credits: Double,
    val weightedGpa: Double?,
    val weightedScore: Double?,
)

/** 成绩分析结果（全部由本机缓存的明细算出，不依赖联网）。 */
data class EduAnalysis(
    val total: Int,
    val totalCredits: Double,
    /** 学分加权 GPA（无绩点数据时为 null）。 */
    val weightedGpa: Double?,
    /** 学分加权百分制均分。 */
    val weightedScore: Double?,
    /** 算术平均分（简单、与加权对照看）。 */
    val meanScore: Double?,
    val terms: List<EduTermStat>,
    val failed: List<EduGrade>,
    val retakes: List<EduGrade>,
    /** 按课程性质（必修/选修/通识…）汇总学分，学分降序。 */
    val creditsByNature: List<Pair<String, Double>>,
    /** 要把加权 GPA 提到 [target] 还需要的满绩点学分；已达标记为负值表示超出。 */
    val creditsToTarget: Double?,
    val target: Double,
)

/**
 * 教务成绩的本地仓（0.6.3）。
 *
 * 两点设计取舍：
 * 1. **明细整体覆盖**：每次同步成功就 `deleteAllEduGrades` 再整批写——正方接口没有稳定的
 *    增量游标，逐条 diff 反而容易留下"接口已删、本地还挂"的幽灵行。
 * 2. **快照只追加**：每次同步追加一行聚合快照（保留最近 [MAX_SNAPSHOTS] 条），
 *    用于"这个学期 GPA 掉了多少"这类趋势；明细行本身不留历史。
 *
 * 个人字段（学号/姓名/班级/身份证）在 [EduSession.parseItems] 阶段就被丢弃，本仓只存
 * 课程维度的学业数据。数据进备份包（用户已确认：成绩属于要跨设备带走的资产）。
 */
object EduGradeRepo {

    private const val MAX_SNAPSHOTS = 24

    /** internal：同模块的备份扩展函数（文件末尾）也要读同一份连接。 */
    internal fun db(context: Context) = SqliteStorage.qingdanDatabase(context)

    /** 明细落库（整体覆盖）。返回写入行数。 */
    fun saveGrades(context: Context, items: List<EduGrade>, now: Long = System.currentTimeMillis()): Int {
        if (items.isEmpty()) return 0
        val database = db(context)
        val q = database.qingdanQueries
        database.transaction {
            q.deleteAllEduGrades()
            items.forEach { g ->
                q.insertEduGrade(
                    id = gradeId(g),
                    term = g.termLabel,
                    xnm = g.xnm,
                    xqm = g.xqm,
                    course_code = g.kch,
                    course_name = g.kcmc,
                    credit = g.creditValue,
                    gpa = g.jd.toDoubleOrNull(),
                    score = g.bfzcj.toDoubleOrNull() ?: g.cj.toDoubleOrNull(),
                    score_text = g.cj.ifBlank { g.bfzcj },
                    nature = g.kcxzmc.ifBlank { g.kclbmc },
                    teacher = g.jsxm,
                    exam_mode = g.khfsmc,
                    retake = if (g.isMakeupOrRetake) 1L else 0L,
                    updated_at = now,
                )
            }
        }
        return items.size
    }

    /** 明细读回（按学年/学期倒序，学期内按课程名）。 */
    fun loadGrades(context: Context): List<EduGrade> =
        db(context).qingdanQueries.selectAllEduGrades().executeAsList().map { row ->
            EduGrade(
                kcmc = row.course_name,
                cj = row.score_text,
                bfzcj = row.score?.toString().orEmpty(),
                xf = row.credit.toString(),
                jd = row.gpa?.toString().orEmpty(),
                xfjd = "",
                kch = row.course_code,
                kcxzmc = row.nature,
                ksxzText = if (row.retake != 0L) "重修" else "",
                jxbmc = "",
                jsxm = row.teacher,
                xnmmc = row.xnm,
                xqmmc = row.xqm,
                xnm = row.xnm,
                xqm = row.xqm,
                kclbmc = "",
                khfsmc = row.exam_mode,
                kcbj = "",
            )
        }

    fun gradeCount(context: Context): Int =
        db(context).qingdanQueries.countEduGrades().executeAsOne().toInt()

    /** 追加一次同步快照，并裁掉过旧的。 */
    fun recordSnapshot(context: Context, analysis: EduAnalysis, now: Long = System.currentTimeMillis()) {
        val database = db(context)
        val q = database.qingdanQueries
        database.transaction {
            q.insertEduSnapshot(
                fetched_at = now,
                grade_count = analysis.total.toLong(),
                credits = analysis.totalCredits,
                weighted_gpa = analysis.weightedGpa,
                weighted_score = analysis.weightedScore,
            )
            val all = q.selectEduSnapshots().executeAsList()
            if (all.size > MAX_SNAPSHOTS) {
                val cutoff = all.sortedByDescending { it.fetched_at }[MAX_SNAPSHOTS - 1].fetched_at
                q.deleteEduSnapshotsBefore(cutoff)
            }
        }
    }

    fun snapshots(context: Context): List<EduSnapshot> =
        db(context).qingdanQueries.selectEduSnapshots().executeAsList().map {
            EduSnapshot(
                fetchedAt = it.fetched_at,
                gradeCount = it.grade_count.toInt(),
                credits = it.credits,
                weightedGpa = it.weighted_gpa,
                weightedScore = it.weighted_score,
            )
        }

    fun clear(context: Context) {
        val database = db(context)
        val q = database.qingdanQueries
        database.transaction {
            q.deleteAllEduGrades()
            q.deleteAllEduSnapshots()
        }
    }

    /** 稳定主键：同一门课同一学期可能同时有正考与补考行，用考试性质再分一层。 */
    private fun gradeId(g: EduGrade): String =
        listOf(g.xnm, g.xqm, g.kch.ifBlank { g.kcmc }, g.ksxzText, g.khfsmc).joinToString("|")

    /** 课程性质归一：正方把通识/公选混在一堆字段里，这里压成四类便于统计。 */
    fun normalizeNature(g: EduGrade): String {
        val raw = (g.kcxzmc + " " + g.kclbmc).trim()
        return when {
            raw.contains("必修") -> "必修"
            raw.contains("选修") || raw.contains("公选") || raw.contains("任选") || raw.contains("限选") -> "选修"
            raw.contains("通识") || raw.contains("素质") -> "通识"
            raw.contains("实践") || raw.contains("实验") || raw.contains("实习") -> "实践"
            raw.isBlank() -> "未标注"
            else -> raw
        }
    }
}

/**
 * 成绩分析（纯函数，便于将来做单元验证）。
 *
 * 口径说明：
 * - 加权 GPA / 加权均分按**学分**加权，只统计有学分且能解析出数值的行；
 * - 挂科行照常计入学分与均分（否则"挂了一门 GPA 反而更高"，与教务口径不符）；
 * - 补考通过的口径：同一门课两次都出现时，取最高分参与统计，避免补考把均分拉低两次。
 * - 不做班级/专业排名——正方开放接口里没有这个数据，硬做就是假数据。
 */
object EduGradeAnalysis {

    fun analyze(items: List<EduGrade>, target: Double = 4.0): EduAnalysis {
        // 同一门课（课程号 + 学期）只留最优一条参与聚合，明细列表仍全量展示
        val merged = mergeBestAttempt(items)

        val withCredit = merged.filter { it.creditValue > 0.0 }
        val totalCredits = withCredit.sumOf { it.creditValue }

        val gpaPairs = withCredit.mapNotNull { g -> g.jd.toDoubleOrNull()?.let { it to g.creditValue } }
        val weightedGpa = if (gpaPairs.isEmpty()) null
        else gpaPairs.sumOf { (v, c) -> v * c } / gpaPairs.sumOf { it.second }

        val scorePairs = withCredit.mapNotNull { g -> scoreOf(g)?.let { it to g.creditValue } }
        val weightedScore = if (scorePairs.isEmpty()) null
        else scorePairs.sumOf { (v, c) -> v * c } / scorePairs.sumOf { it.second }
        val meanScore = scoreOfList(merged)

        val terms = merged
            .groupBy { it.xnm to it.xqm }
            .map { (key, rows) -> termStat(key.first, key.second, rows) }
            // termKey 是 "2025-12" 这种文本，直接比较会把 "2025-3" 排到前面；
            // 学期倒序必须按两个整数比。
            .sortedWith(
                compareByDescending<EduTermStat> { it.termKey.substringBefore('-').toIntOrNull() ?: 0 }
                    .thenByDescending { it.termKey.substringAfter('-').toIntOrNull() ?: 0 },
            )

        val creditsByNature = merged
            .groupBy { EduGradeRepo.normalizeNature(it) }
            .map { (nature, rows) -> nature to rows.sumOf { it.creditValue } }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }

        return EduAnalysis(
            total = merged.size,
            totalCredits = totalCredits,
            weightedGpa = weightedGpa,
            weightedScore = weightedScore,
            meanScore = meanScore,
            terms = terms,
            failed = merged.filter { it.isFail },
            retakes = merged.filter { it.isMakeupOrRetake },
            creditsByNature = creditsByNature,
            creditsToTarget = creditsNeededFor(target, totalCredits, weightedGpa),
            target = target,
        )
    }

    /** 百分制分数：优先原始分 bfzcj，其次 cj 数字，等级成绩给空。 */
    fun scoreOf(g: EduGrade): Double? =
        g.bfzcj.toDoubleOrNull() ?: g.cj.toDoubleOrNull()

    private fun scoreOfList(items: List<EduGrade>): Double? {
        val values = items.mapNotNull { scoreOf(it) }
        return if (values.isEmpty()) null else values.average()
    }

    private fun mergeBestAttempt(items: List<EduGrade>): List<EduGrade> =
        items.groupBy { Triple(it.xnm, it.xqm, it.kch.ifBlank { it.kcmc }) }.values.map { rows ->
            rows.maxWithOrNull(
                compareBy<EduGrade> { scoreOf(it) ?: -1.0 }
                    .thenBy { it.jd.toDoubleOrNull() ?: -1.0 },
            ) ?: rows.first()
        }

    /** 学年 + 学期代码 → 人话（3/12/16 是正方的学期代码，不是「第 3 学期」）。 */
    private fun quarterLabelOf(xnm: String, xqm: String): String {
        val year = xnm.toIntOrNull()
        val quarter = when (xqm.trim()) {
            "3" -> "第一学期"
            "12" -> "第二学期"
            "16" -> "第三学期"
            else -> ""
        }
        return if (year != null && quarter.isNotEmpty()) "$year-${year + 1} 学年 · $quarter"
        else "$xnm 学年 · 第 $xqm 学期"
    }

    private fun termStat(xnm: String, xqm: String, rows: List<EduGrade>): EduTermStat {
        val withCredit = rows.filter { it.creditValue > 0.0 }
        val credits = withCredit.sumOf { it.creditValue }
        val gpaPairs = withCredit.mapNotNull { g -> g.jd.toDoubleOrNull()?.let { it to g.creditValue } }
        val scorePairs = withCredit.mapNotNull { g -> scoreOf(g)?.let { it to g.creditValue } }
        return EduTermStat(
            termKey = "${xnm}-${xqm}",
            termLabel = quarterLabelOf(xnm, xqm),
            count = rows.size,
            credits = credits,
            weightedGpa = if (gpaPairs.isEmpty()) null
            else gpaPairs.sumOf { (v, c) -> v * c } / gpaPairs.sumOf { it.second },
            weightedScore = if (scorePairs.isEmpty()) null
            else scorePairs.sumOf { (v, c) -> v * c } / scorePairs.sumOf { it.second },
        )
    }

    /**
     * 目标反推：剩余课程若全部拿 4.0，需要多少学分才能把加权 GPA 拉到 [target]。
     * 已达标返回 0；永远达不到（当前绩点太低且已在 4.0 上限）也返回 0 并由调用方按
     * [target] 与实际值判断文案。
     */
    private fun creditsNeededFor(target: Double, credits: Double, gpa: Double?): Double? {
        if (gpa == null || credits <= 0.0) return null
        if (target >= 4.0) {
            if (gpa >= 4.0) return 0.0
            // 4.0 是满绩点：还能拉多少取决于剩余学分，理论上限为 4.0
            return (credits * (4.0 - gpa) / (4.0 - target)).takeIf { it.isFinite() && it > 0 }
        }
        if (gpa >= target) return 0.0
        val need = credits * (target - gpa) / (4.0 - target)
        return if (need.isFinite() && need > 0) need else null
    }

    /** 便于 UI 直接用的两位小数格式化（null → "—"）。 */
    fun fmt(v: Double?, digits: Int = 2): String {
        if (v == null || v.isNaN() || v.isInfinite()) return "—"
        val f = 10.0.pow(digits)
        val r = (v * f).roundToInt() / f
        return String.format("%.${digits}f", r)
    }

    /** 与上次快照相比的增量（None 表示首次同步）。 */
    fun gpaDelta(history: List<EduSnapshot>): Double? {
        if (history.size < 2) return null
        val now = history.first().weightedGpa ?: return null
        val before = history.drop(1).firstNotNullOfOrNull { it.weightedGpa } ?: return null
        return (now - before).takeIf { abs(it) > 0.0001 }
    }
}
/**
 * 成绩的备份读写（0.6.3 起随统一备份包走）。
 *
 * 用户明确要求「成绩进备份包」：换手机时成绩单不该丢。写进 qingdan 段里的
 * `edu` 子对象，结构为 `{"grades":[...], "snapshots":[...]}`；个人字段本来就不在
 * 库里，所以这一段即便明文躺在 zip 里也没有学号姓名。
 */
fun EduGradeRepo.exportJson(context: Context): org.json.JSONObject {
    val grades = org.json.JSONArray()
    for (row in db(context).qingdanQueries.selectAllEduGrades().executeAsList()) {
        grades.put(org.json.JSONObject().apply {
            put("id", row.id); put("term", row.term)
            put("xnm", row.xnm); put("xqm", row.xqm)
            put("courseCode", row.course_code); put("courseName", row.course_name)
            put("credit", row.credit)
            put("gpa", row.gpa ?: org.json.JSONObject.NULL)
            put("score", row.score ?: org.json.JSONObject.NULL)
            put("scoreText", row.score_text); put("nature", row.nature)
            put("teacher", row.teacher); put("examMode", row.exam_mode)
            put("retake", row.retake); put("updatedAt", row.updated_at)
        })
    }
    val snaps = org.json.JSONArray()
    for (s in snapshots(context)) {
        snaps.put(org.json.JSONObject().apply {
            put("fetchedAt", s.fetchedAt); put("gradeCount", s.gradeCount)
            put("credits", s.credits)
            put("weightedGpa", s.weightedGpa ?: org.json.JSONObject.NULL)
            put("weightedScore", s.weightedScore ?: org.json.JSONObject.NULL)
        })
    }
    return org.json.JSONObject().apply {
        put("grades", grades)
        put("snapshots", snaps)
    }
}

/** 从备份恢复成绩（先清空再写入，与明细表「整体覆盖」的口径一致）。返回恢复的课程数。 */
fun EduGradeRepo.importJson(context: Context, root: org.json.JSONObject?): Int {
    if (root == null) return 0
    val database = db(context)
    val q = database.qingdanQueries
    var count = 0
    database.transaction {
        q.deleteAllEduGrades()
        root.optJSONArray("grades")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                q.insertEduGrade(
                    id = o.optString("id"),
                    term = o.optString("term"),
                    xnm = o.optString("xnm"),
                    xqm = o.optString("xqm"),
                    course_code = o.optString("courseCode"),
                    course_name = o.optString("courseName"),
                    credit = o.optDouble("credit", 0.0),
                    gpa = if (o.isNull("gpa")) null else o.optDouble("gpa"),
                    score = if (o.isNull("score")) null else o.optDouble("score"),
                    score_text = o.optString("scoreText"),
                    nature = o.optString("nature"),
                    teacher = o.optString("teacher"),
                    exam_mode = o.optString("examMode"),
                    retake = o.optLong("retake"),
                    updated_at = o.optLong("updatedAt"),
                )
                count++
            }
        }
        q.deleteAllEduSnapshots()
        root.optJSONArray("snapshots")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                q.insertEduSnapshot(
                    fetched_at = o.optLong("fetchedAt"),
                    grade_count = o.optLong("gradeCount"),
                    credits = o.optDouble("credits", 0.0),
                    weighted_gpa = if (o.isNull("weightedGpa")) null else o.optDouble("weightedGpa"),
                    weighted_score = if (o.isNull("weightedScore")) null else o.optDouble("weightedScore"),
                )
            }
        }
    }
    return count
}

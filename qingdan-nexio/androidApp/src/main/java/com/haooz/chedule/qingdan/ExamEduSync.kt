// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.qingdan

import java.time.LocalDate
import java.time.LocalTime

/**
 * 教务考试行 → 考试候选（0.8.x 派活清单 §四 第 5 条）。
 *
 * 教务考试表字段是松散文本（`kssj` 可能是 `2027-01-07 09:00-11:00`、`2027-01-07 09:00`、
 * `2027/01/07` 等），所以解析走「尽量抽、抽不到就缺省」：课程名必须有（否则丢弃），
 * 日期抽不到也丢弃（没日期没法排期），时间/地点/座位抽不到留空。
 */
object ExamEduParse {

    /** 一条从教务行解析出来的考试。 */
    data class Candidate(
        val course: String,
        val date: LocalDate,
        val startTime: String,
        val endTime: String,
        val location: String,
        val seat: String,
    )

    /**
     * 解析教务「考试信息」的一行。
     *
     * @param primary 时间列（`kssj` 或表格兜底拼的「时间 · 地点」）
     * @param secondary 其他列拼接（地点/座位/考试性质）
     */
    fun parse(title: String, primary: String, secondary: String): Candidate? {
        val course = title.trim()
        if (course.isBlank()) return null
        val (date, start, end) = parseDateTime(primary) ?: return null
        val location = extractLocation(primary, secondary)
        val seat = extractSeat(secondary)
        return Candidate(course, date, start, end, location, seat)
    }

    /** 从时间列抽 (日期, 开始, 结束)；抽不到日期返回 null。 */
    private fun parseDateTime(text: String): Triple<LocalDate, String, String>? {
        val dateMatch = Regex("""(\d{4})[-/年](\d{1,2})[-/月](\d{1,2})""").find(text)
        if (dateMatch != null) {
            val (y, m, d) = dateMatch.destructured
            val date = runCatching {
                LocalDate.of(y.toInt(), m.toInt(), d.toInt())
            }.getOrNull() ?: return null
            val rest = text.substring(dateMatch.range.last + 1)
            val (start, end) = parseTimes(rest)
            return Triple(date, start, end)
        }
        // 只有时间没日期：没法排期
        return null
    }

    /** 从文本里抽时间区间（`09:00-11:00` / `9:00~11:00` / 单个 `09:00`）。 */
    private fun parseTimes(text: String): Pair<String, String> {
        val times = Regex("""(\d{1,2})[:：](\d{2})""").findAll(text)
            .mapNotNull { m ->
                val h = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                val min = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                if (h !in 0..23 || min !in 0..59) null else "%02d:%02d".format(h, min)
            }
            .toList()
        return when (times.size) {
            0 -> "" to ""
            1 -> times[0] to ""
            else -> times[0] to times[1]
        }
    }

    /** 地点：primary 里时间之后的文本，或 secondary 的首段。 */
    private fun extractLocation(primary: String, secondary: String): String {
        // 去掉日期与时间，剩下的当地点（有的话）
        val stripped = primary
            .replace(Regex("""\d{4}[-/年]\d{1,2}[-/月]\d{1,2}日?"""), "")
            .replace(Regex("""\d{1,2}[:：]\d{2}"""), "")
            .replace("-", " ")
            .replace("~", " ")
            .trim()
        if (stripped.isNotBlank()) return stripped.take(30)
        return secondary.split(" · ").firstOrNull { it.isNotBlank() && !it.contains("座位") }
            ?.trim()?.take(30).orEmpty()
    }

    /** 座位：secondary 里「座位 X」或短数字段。 */
    private fun extractSeat(secondary: String): String {
        val m = Regex("""座位\s*([A-Za-z0-9\-]+)""").find(secondary)
        return m?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }
}

/**
 * 教务同步 → 同名考试合并（0.8.x 派活清单 §四 第 5 条）。
 *
 * 规则：教务同步到「同名同日期」的考试时**不出两条**，而是提示用户合并——
 * 合并 = 用教务的值更新那条（时间/地点/座位），来源保持原样（不改成 edu，用户可能手动改过）；
 * 不同名或不同日期的照常新增（来源标 edu）。
 */
object ExamEduMerge {

    /** 合并结果：哪些是新增、哪些需要用户确认合并。 */
    data class Result(
        /** 库里还没有的（可直接新增，来源 edu）。 */
        val fresh: List<ExamEduParse.Candidate>,
        /** 已存在同名同日期的（提示合并，用户确认后才更新）。 */
        val conflicts: List<Conflict>,
    )

    data class Conflict(val candidate: ExamEduParse.Candidate, val existing: QdExam)

    /** 把教务候选分成「新增」与「待确认合并」两组。 */
    fun classify(candidates: List<ExamEduParse.Candidate>, exams: List<QdExam>): Result {
        val fresh = mutableListOf<ExamEduParse.Candidate>()
        val conflicts = mutableListOf<Conflict>()
        candidates.forEach { c ->
            val hit = exams.firstOrNull { it.course.trim() == c.course.trim() && it.date == c.date }
            if (hit == null) fresh += c else conflicts += Conflict(c, hit)
        }
        return Result(fresh, conflicts)
    }
}
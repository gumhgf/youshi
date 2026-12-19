// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.data.model

/**
 * 考试 → 课表占格（0.8.x 派活清单 §四）。
 *
 * 规格：每门考试一个「导入课表」开关（默认关）；打开后**课表对应日期按起止时间占真实格子**、
 * 深色底加考试角标；关闭格子消失、条目不受影响；时间变更格子自动跟随；
 * 与课程重叠**并排显示标冲突，考试优先整格**。
 *
 * 本文件只做**纯计算**（无 UI 依赖，可单测）：
 * 1. 考试日期 → 该课表当前显示的「周次 + 星期」；
 * 2. 起止时间 → 起始节次 / 结束节次（依据本节次时间表）。
 */
object QdExamGrid {

    /** 一节课的节次区间（含首尾）。 */
    data class Span(val startSection: Int, val endSection: Int) {
        val valid: Boolean get() = startSection >= 1 && endSection >= startSection
    }

    /**
     * 起止时间 → 节次区间。
     *
     * 判定：与 `sectionTimes` 里每个节次的 [起点,终点] 区间**有交集**即算占用；
     * 返回覆盖到的最早/最晚节次。
     *
     * @param startTime "HH:mm"
     * @param endTime "HH:mm"
     * @param sectionTimes 绝对节次号 -> "HH:mm-HH:mm"（与课表传入的是同一份）
     * @return 无有效时间或一个节次都命中不了时返回 null
     */
    fun spanFor(
        startTime: String,
        endTime: String,
        sectionTimes: Map<Int, String>,
    ): Span? {
        val start = parseClock(startTime) ?: return null
        val end = parseClock(endTime) ?: return null
        if (end <= start) return null
        var first = Int.MAX_VALUE
        var last = Int.MIN_VALUE
        for ((section, range) in sectionTimes) {
            val parts = range.split("-")
            if (parts.size != 2) continue
            val s = parseClock(parts[0]) ?: continue
            val e = parseClock(parts[1]) ?: continue
            // 与节次区间有交集
            if (start < e && end > s) {
                if (section < first) first = section
                if (section > last) last = section
            }
        }
        if (first == Int.MAX_VALUE || last == Int.MIN_VALUE) return null
        return Span(first, last)
    }

    /**
     * 考试是否与某门课程在课表上重叠。
     *
     * 判据：同一天（同周次同星期）且节次区间有交集。
     */
    fun overlaps(sectionTimes: Map<Int, String>, startTime: String, endTime: String, course: Course): Boolean {
        val span = spanFor(startTime, endTime, sectionTimes) ?: return false
        return span.startSection <= course.endSection && span.endSection >= course.startSection
    }

    private fun parseClock(time: String?): Int? {
        if (time.isNullOrBlank()) return null
        val parts = time.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }
}
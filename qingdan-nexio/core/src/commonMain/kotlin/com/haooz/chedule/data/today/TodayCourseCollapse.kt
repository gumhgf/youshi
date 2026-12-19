// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.data.today

import com.haooz.chedule.data.model.Course
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.data.util.nowLocalTime
import kotlinx.datetime.LocalTime

/**
 * 课程区是否该收起（纯判定，便于单测/调试）。
 *
 * 口径（与规格逐字对齐）：
 * 1. 开关关 → 不收起；
 * 2. 当日无课 → 收起（收起后点「今日课程已结束」入口可临时展开）；
 * 3. 当日全部课程都已结束，且最后一节的结束时间已过 [delayMinutes] 分钟 → 收起；
 * 4. 否则（有课未上/正在上/刚下课未满延迟）→ 不收起。
 *
 * @param courses 当日课表（该页课程，空 = 当日无课）
 * @param endMinutes 全部课程里最晚的结束分钟数（无课为 null）
 * @param nowMinutes 当前分钟数
 */
fun shouldCollapseTodayCourses(
    courses: List<Course>,
    lastEndMinutes: Int?,
    nowMinutes: Int,
    delayMinutes: Int,
    manuallyExpanded: Boolean,
    enabled: Boolean = true,
): Boolean {
    if (!enabled) return false
    if (manuallyExpanded) return false
    if (courses.isEmpty()) return true
    val lastEnd = lastEndMinutes ?: return false
    return nowMinutes >= lastEnd + delayMinutes
}

/**
 * 从当日课程算出「最晚结束时间」的分钟数（与 `sectionTimes` 同口径）。
 *
 * 自定义时间课按 `customEndTime`，否则按 `sectionTimes[endSection]` 的结束时刻。
 */
fun latestCourseEndMinutes(courses: List<Course>, sectionTimes: Map<Int, String>): Int? {
    var latest: Int? = null
    courses.forEach { course ->
        val text = if (course.hasValidCustomTime()) {
            course.customEndTime
        } else {
            sectionTimes[course.endSection]?.split("-")?.lastOrNull()?.trim()
        }
        val minutes = text?.let { parseClockToMinutes(it) } ?: return@forEach
        if (latest == null || minutes > latest) latest = minutes
    }
    return latest
}

private fun parseClockToMinutes(text: String?): Int? {
    if (text.isNullOrBlank()) return null
    val parts = text.trim().split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

/** 当前时刻（分钟数），收起判定用。 */
fun nowMinutesOfDay(): Int {
    val t: LocalTime = nowLocalTime()
    return t.hour * 60 + t.minute
}
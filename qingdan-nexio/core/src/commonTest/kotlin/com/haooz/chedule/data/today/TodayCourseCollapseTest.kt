// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.data.today

import com.haooz.chedule.data.model.Course
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 课程卡自动收起判定单测。 */
class TodayCourseCollapseTest {

    private fun course(
        id: String, start: Int, end: Int,
        custom: Boolean = false, startT: String? = null, endT: String? = null,
    ) = Course(
        id = id, name = "课$id", classroom = "", teacher = "",
        dayOfWeek = 1, startSection = start, endSection = end,
        startWeek = 1, endWeek = 16, weekType = 0, colorRes = 0L,
        isCustomTime = custom, customStartTime = startT, customEndTime = endT,
    )

    private val times = mapOf(
        1 to "08:00-08:45",
        2 to "08:55-09:40",
        3 to "10:00-10:45",
        4 to "10:55-11:40",
    )

    @Test
    fun `当日无课收起`() {
        assertTrue(
            shouldCollapseTodayCourses(
                courses = emptyList(), lastEndMinutes = null, nowMinutes = 600,
                delayMinutes = 20, manuallyExpanded = false,
            ),
        )
    }

    @Test
    fun `最后一节结束满延迟后收起`() {
        // 最后一节 11:40 = 700 分钟；延迟 20 → 720 起收
        assertFalse(
            shouldCollapseTodayCourses(
                courses = listOf(course("a", 1, 4)), lastEndMinutes = 700,
                nowMinutes = 719, delayMinutes = 20, manuallyExpanded = false,
            ),
        )
        assertTrue(
            shouldCollapseTodayCourses(
                courses = listOf(course("a", 1, 4)), lastEndMinutes = 700,
                nowMinutes = 720, delayMinutes = 20, manuallyExpanded = false,
            ),
        )
    }

    @Test
    fun `手动展开后不再自动收起`() {
        assertFalse(
            shouldCollapseTodayCourses(
                courses = emptyList(), lastEndMinutes = null, nowMinutes = 600,
                delayMinutes = 20, manuallyExpanded = true,
            ),
        )
    }

    @Test
    fun `最晚结束时间按节次表算`() {
        assertEquals(700, latestCourseEndMinutes(listOf(course("a", 1, 4)), times))
        assertEquals(580, latestCourseEndMinutes(listOf(course("a", 1, 2)), times))
    }

    @Test
    fun `自定义时间课按 customEndTime 算`() {
        val c = course("b", 1, 1, custom = true, startT = "19:00", endT = "21:30")
        assertEquals(21 * 60 + 30, latestCourseEndMinutes(listOf(c), times))
    }
}

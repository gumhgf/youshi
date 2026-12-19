// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 考试占格映射单测（纯计算）。 */
class QdExamGridTest {

    private val times = mapOf(
        1 to "08:00-08:45",
        2 to "08:55-09:40",
        3 to "10:00-10:45",
        4 to "10:55-11:40",
        5 to "14:00-14:45",
        6 to "14:55-15:40",
    )

    @Test
    fun `整点时间映射到单节`() {
        val span = QdExamGrid.spanFor("09:00", "09:40", times)
        assertEquals(2, span?.startSection)
        assertEquals(2, span?.endSection)
    }

    @Test
    fun `跨两节映射到一至二节`() {
        val span = QdExamGrid.spanFor("08:00", "09:40", times)
        assertEquals(1, span?.startSection)
        assertEquals(2, span?.endSection)
    }

    @Test
    fun `不在任何节次内返回 null`() {
        assertNull(QdExamGrid.spanFor("12:00", "12:30", times))
    }

    @Test
    fun `时间非法返回 null`() {
        assertNull(QdExamGrid.spanFor("", "", times))
        assertNull(QdExamGrid.spanFor("25:00", "26:00", times))
        assertNull(QdExamGrid.spanFor("10:00", "09:00", times))
    }

    @Test
    fun `与课程重叠判定`() {
        val course = Course(
            id = "c1", name = "测试课", classroom = "", teacher = "",
            dayOfWeek = 1, startSection = 1, endSection = 2,
            startWeek = 1, endWeek = 16, weekType = 0, colorRes = 0L,
        )
        assertTrue(QdExamGrid.overlaps(times, "08:00", "09:40", course))
        assertEquals(false, QdExamGrid.overlaps(times, "10:00", "10:45", course))
    }
}

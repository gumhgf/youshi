package com.haooz.chedule.qingdan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.data.model.Course
import com.haooz.chedule.data.repo.CourseRepository
import com.haooz.chedule.data.storage.AppStorage
import java.time.LocalDate

/**
 * 课节级关联的截止默认（0.6.0）：任务关联到**单节**课程时，可把截止
 * 默认设为该节课的开始时间（日期 = 课节当天，时间 = 该节次在课表
 * 作息里的开始时刻）。整课关联（无具体课节）不适用，维持原口径。
 *
 * 设置存 `app_preferences`（在统一备份的设置白名单内，是偏好不是凭据）：
 * 键 [QdSessionDueSettings.KEY_MODE]，取值 start（课程开始时间，默认）/
 * none（不自动设置）。「清单设置」页「课程关联」组单选修改。
 */
object QdSessionDueSettings {
    const val KEY_MODE = "qingdan_session_due_mode"
    const val MODE_START = "start"
    const val MODE_NONE = "none"

    var mode: String by mutableStateOf(MODE_START)
        private set

    /** 是否在关联单节课程时默认截止 = 课程开始时间。 */
    val useSessionStart: Boolean get() = mode == MODE_START

    fun load() {
        mode = runCatching {
            AppStorage.store("app_preferences").getString(KEY_MODE, MODE_START)
        }.getOrDefault(MODE_START)
    }

    fun applyMode(value: String) {
        mode = value
        runCatching {
            AppStorage.store("app_preferences").edit { putString(KEY_MODE, value) }
        }
    }
}

/**
 * 课节实例的开始日期时间：日期经原版 [CourseRepository.dateForTeachingWeekDay]
 * （含教学周重组规则）换算；时刻优先课程自定义开始时间，否则取课节快照
 * 节次在作息表中的开始时刻（与 CourseTimeResolver 同口径）。
 * 任一环缺失（无作息/节次越界/日期越界）返回 null，调用方不设默认。
 */
fun qdSessionStartDateTime(
    session: QdTaskSession,
    course: Course,
    repo: CourseRepository,
): Pair<LocalDate, Int>? {
    // 原版换算返回 kotlinx.datetime.LocalDate，清单侧统一用 java.time
    val kxDate = runCatching {
        repo.dateForTeachingWeekDay(session.week, session.dayOfWeek, course.scheduleId)
    }.getOrNull() ?: return null
    val date = LocalDate.of(kxDate.year, kxDate.monthNumber, kxDate.dayOfMonth)
    val startText: String? = if (course.hasValidCustomTime()) {
        course.customStartTime
    } else {
        runCatching { repo.getSectionTimes(course.scheduleId) }
            .getOrNull()
            ?.get(session.startSection)
            ?.substringBefore("-")
            ?.trim()
            ?.ifEmpty { null }
    }
    val minutes = startText?.let { text ->
        val parts = text.split(":")
        if (parts.size != 2) return@let null
        val hour = parts[0].toIntOrNull() ?: return@let null
        val minute = parts[1].toIntOrNull() ?: return@let null
        if (hour in 0..23 && minute in 0..59) hour * 60 + minute else null
    } ?: return null
    return date to minutes
}

package com.haooz.chedule.qingdan

import com.haooz.chedule.data.model.Course
import com.haooz.chedule.data.repo.CourseRepository
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 课表数据封装（0.2.0）：把原 Nexio 的 CourseRepository（阻塞式、prefs+SQLite）
 * 包成清单壳可直接消费的 StateFlow 快照 + 纯内存查询。
 *
 * - 课程读写全部走 CourseRepository 既有数据层（与原课表同一份数据、同一存储），
 *   本类不另建表；写入后显式 refresh（repo 的 add/update/delete 内部
 *   saveCourses(notify = false)，不会触发 changed 监听，必须自己刷）。
 * - 「某天是第几教学周」在 refresh 时按 repo 的 getLiveTeachingWeek 预计算一整
 *   窗（开学前 3 周 ~ 总周数 + 8 周），存进 @Volatile Map，组合期只读内存；
 *   窗外日期走算术回退（忽略教学周重组规则，手动录课场景没有这类规则）。
 * - java.time ↔ kotlinx.datetime 只在边界上转换（repo 是 commonMain 代码）。
 */

private fun LocalDate.toKx(): kotlinx.datetime.LocalDate =
    kotlinx.datetime.LocalDate(year, monthValue, dayOfMonth)

data class QingdanScheduleState(
    val scheduleId: String = "",
    val courses: List<Course> = emptyList(),
    val totalWeeks: Int = 20,
    val sectionTimes: Map<Int, String> = emptyMap(),
    /** 今天所在的实时教学周（可 <1 或 >totalWeeks，展示侧自行 coerce）。 */
    val liveWeek: Int = 1,
    val classStart: LocalDate? = null,
)

class QingdanScheduleRepo {

    private val repo = CourseRepository.getInstance()
    private val scope = CoroutineScope(Dispatchers.Main)

    private val _state = MutableStateFlow(QingdanScheduleState())
    val state: StateFlow<QingdanScheduleState> = _state

    @Volatile
    private var weekCache: Map<LocalDate, Int> = emptyMap()

    init {
        refresh()
    }

    fun refresh() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { load() }
            weekCache = loaded.weeks
            _state.value = loaded.state
        }
    }

    private data class Loaded(
        val state: QingdanScheduleState,
        val weeks: Map<LocalDate, Int>,
    )

    private fun load(): Loaded {
        val sid = repo.getCurrentScheduleId()
        val courses = repo.getCoursesForSchedule(sid)
        val total = repo.getTotalWeeks(sid)
        val times = repo.getSectionTimes(sid)
        val start = parseClassStart(repo.getClassStartTime(sid))
        val today = LocalDate.now()
        val live = repo.getLiveTeachingWeek(today.toKx(), sid)
        val anchor = start ?: today
        val weeks = HashMap<LocalDate, Int>()
        var d = anchor.minusDays(21)
        val last = anchor.plusDays((total + 8) * 7L)
        while (!d.isAfter(last)) {
            weeks[d] = repo.getLiveTeachingWeek(d.toKx(), sid)
            d = d.plusDays(1)
        }
        return Loaded(
            QingdanScheduleState(
                scheduleId = sid,
                courses = courses,
                totalWeeks = total,
                sectionTimes = times,
                liveWeek = live,
                classStart = start,
            ),
            weeks,
        )
    }

    private fun parseClassStart(raw: String): LocalDate? {
        val parts = raw.replace("/", "-").split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return runCatching { LocalDate.of(y, m, d) }.getOrNull()
    }

    // ── 组合期只读查询（内存） ─────────────────────────────

    fun weekForDate(date: LocalDate): Int {
        weekCache[date]?.let { return it }
        val start = _state.value.classStart ?: return 1
        val mondayOf = { dt: LocalDate -> dt.minusDays((dt.dayOfWeek.value - 1).toLong()) }
        return ((mondayOf(date).toEpochDay() - mondayOf(start).toEpochDay()) / 7 + 1).toInt()
    }

    /** 某教学周某星期对应的日期（算术口径，与 weekForDate 窗外回退一致）。 */
    fun dateForWeekDay(week: Int, dayOfWeek: Int): LocalDate? {
        val start = _state.value.classStart ?: return null
        val monday = start.minusDays((start.dayOfWeek.value - 1).toLong())
        return monday.plusDays((week - 1) * 7L + (dayOfWeek - 1))
    }

    fun coursesOn(date: LocalDate): List<Course> {
        val st = _state.value
        val week = weekForDate(date)
        if (week !in 1..st.totalWeeks) return emptyList()
        return st.courses
            .filter { it.dayOfWeek == date.dayOfWeek.value && it.isActiveInWeek(week) }
            .sortedBy { it.startSection }
    }

    fun hasCoursesOn(date: LocalDate): Boolean = coursesOn(date).isNotEmpty()

    /** 课程开始分钟数（自定义时间优先，否则按节次表）；无时间信息返回 null。 */
    fun startMinutes(course: Course): Int? {
        val text = course.getEffectiveStartTime(_state.value.sectionTimes) ?: return null
        val parts = text.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    /**
     * 下一次上课（从 [from] 当天起、含当天）：返回（日期, 开始分钟）。
     * 一年内找不到（课程周次已过）返回 null。
     */
    fun nextSession(course: Course, from: LocalDate): Pair<LocalDate, Int?>? {
        val st = _state.value
        for (offset in 0..370) {
            val date = from.plusDays(offset.toLong())
            val week = weekForDate(date)
            if (week in 1..st.totalWeeks &&
                course.dayOfWeek == date.dayOfWeek.value &&
                course.isActiveInWeek(week)
            ) {
                return date to startMinutes(course)
            }
        }
        return null
    }

    /** 网格要画的最大节次：节次表最后一节有时间的 / 课程最晚结束节 / 至少 12。 */
    fun maxSection(): Int {
        val st = _state.value
        val lastTimed = st.sectionTimes.filterValues { it.isNotBlank() }.keys.maxOrNull() ?: 0
        val lastCourse = st.courses.maxOfOrNull { it.endSection } ?: 0
        return maxOf(lastTimed, lastCourse, 12)
    }

    // ── 写（IO 后刷快照） ──────────────────────────────────

    fun saveCourse(course: Course) {
        scope.launch {
            withContext(Dispatchers.IO) {
                val sid = repo.getCurrentScheduleId()
                val fixed = if (course.scheduleId.isEmpty()) {
                    course.copy(scheduleId = sid)
                } else {
                    course
                }
                if (repo.getCoursesForSchedule(sid).any { it.id == fixed.id }) {
                    repo.updateCourse(fixed)
                } else {
                    repo.addCourse(fixed)
                }
            }
            refresh()
        }
    }

    fun deleteCourse(courseId: String) {
        scope.launch {
            withContext(Dispatchers.IO) { repo.deleteCourse(courseId) }
            refresh()
        }
    }
}


/**
 * 清单桌面小部件的数据直查层（0.3.5）。
 *
 * 小部件进程里没有 Compose、也不能依赖为 UI 设计的 QingdanRepo（StateFlow +
 * 主线程 scope 的单例，硬塞进 RemoteViewsFactory 会有线程/生命周期问题），
 * 所以这里直接走 [SqliteStorage.qingdanDatabase] 拿同一个 nexio.db 连接，
 * 用 SQLDelight 生成的 qingdanQueries 同步查询。RemoteViewsFactory 的
 * onDataSetChanged 本来就跑在 Binder 线程，同步查询是标准做法；
 * AndroidSqliteDriver 本身线程安全，与 UI 侧 Repo 的协程读写并发无碍。
 *
 * 全部查询都裹 try/catch：小部件代码抛异常会连累桌面进程，宁可显示空态。
 */
package com.haooz.chedule.qingdan.widget

import android.content.Context
import com.haooz.chedule.data.model.Course
import com.haooz.chedule.data.model.CourseTimeResolver
import com.haooz.chedule.data.repo.CourseRepository
import com.haooz.chedule.data.storage.SqliteStorage
import com.haooz.chedule.qingdan.QdRepeat
import com.haooz.chedule.reminder.CourseReminderHelper
import java.time.LocalDate

/** 小部件用的一行清单（配置页与标题渲染）。 */
data class QdWidgetList(
    val id: String,
    val name: String,
    val color: Int,
)

/** 小部件用的一行任务（只取渲染需要的列）。 */
data class QdWidgetTask(
    val id: String,
    val title: String,
    val listId: String,
    val listName: String,
    val listColor: Int,
    val dueDate: LocalDate?,
    val dueTimeMinutes: Int?,
    val priority: Int,
    val pinned: Boolean,
)

/** 小部件用的一行今日课程（时间已解析成分钟数与文案）。 */
data class QdWidgetCourse(
    val course: Course,
    val startMinutes: Int?,
    val endMinutes: Int?,
    val timeText: String,
)

object QingdanWidgetData {

    private fun queries(context: Context) =
        SqliteStorage.qingdanDatabase(context.applicationContext).qingdanQueries

    /** 全部清单（按 App 内排序）。 */
    fun lists(context: Context): List<QdWidgetList> = try {
        queries(context).selectAllLists().executeAsList().map {
            QdWidgetList(it.id, it.name, it.color.toInt())
        }
    } catch (e: Exception) {
        emptyList()
    }

    /**
     * 某清单的未完成任务（listId = null 表示全部任务）。
     * 排序口径与 App 内一致：置顶在前 → 截止日期近者先（无日期垫底）→
     * 组内 sort_order → 创建时间。已完成不显示（小部件求干净）。
     */
    fun tasksForList(context: Context, listId: String?): List<QdWidgetTask> = try {
        val q = queries(context)
        val listById = q.selectAllLists().executeAsList()
            .associate { it.id to (it.name to it.color.toInt()) }
        q.selectAllTasks().executeAsList()
            .filter { it.done == 0L && it.deleted_at == null && it.abandoned == 0L && (listId == null || it.list_id == listId) }
            .map { row -> row.toWidgetTask(listById) }
            .sortedWith(
                compareByDescending<QdWidgetTask> { it.pinned }
                    .thenBy { it.dueDate ?: LocalDate.MAX }
                    .thenBy { it.dueTimeMinutes ?: Int.MAX_VALUE }
            )
    } catch (e: Exception) {
        emptyList()
    }

    /**
     * 今日任务（聚合小部件）：口径同 QdTimeView.TODAY——截止今天 +
     * 已过期未完成；小部件只显示未完成（已完成的今日任务也不上墙，
     * 与单独清单插件的「已完成不显示」保持一致）。
     * 排序：过期的在前（越早越靠前），再到今天的（按时间）。
     */
    fun todayTasks(context: Context): List<QdWidgetTask> = try {
        val q = queries(context)
        val listById = q.selectAllLists().executeAsList()
            .associate { it.id to (it.name to it.color.toInt()) }
        val today = LocalDate.now()
        q.selectAllTasks().executeAsList()
            .filter { row ->
                if (row.done != 0L || row.deleted_at != null || row.abandoned != 0L) return@filter false
                val due = row.due_date?.let { LocalDate.ofEpochDay(it) } ?: return@filter false
                due == today || due.isBefore(today)
            }
            .map { row -> row.toWidgetTask(listById) }
            .sortedWith(
                compareBy<QdWidgetTask> { it.dueDate ?: LocalDate.MAX }
                    .thenByDescending { it.pinned }
                    .thenBy { it.dueTimeMinutes ?: Int.MAX_VALUE }
            )
    } catch (e: Exception) {
        emptyList()
    }

    /** 插件上勾选完成 / 取消完成：只写 done / done_at 两列，与 Repo.setTaskDone 同口径。 */
    fun setTaskDone(context: Context, taskId: String, done: Boolean) {
        try {
            val q = queries(context)
            q.setTaskDone(
                done = if (done) 1L else 0L,
                done_at = if (done) System.currentTimeMillis() else null,
                id = taskId,
            )
            // 重复任务在插件里完成也生成下一期（0.4.4，与 App 内同口径）
            if (done) QdRepeat.spawnNextOccurrence(q, taskId)
        } catch (e: Exception) {
            // 写失败静默：下一次刷新会把真实状态画回来，不让桌面崩。
        }
    }

    /** 某清单当前未完成数（配置页与标题计数用）。 */
    fun openCount(context: Context, listId: String?): Int = try {
        queries(context).selectAllTasks().executeAsList()
            .count { it.done == 0L && it.deleted_at == null && it.abandoned == 0L && (listId == null || it.list_id == listId) }
    } catch (e: Exception) {
        0
    }

    /**
     * 今日课程：与原版课表小部件同源（CourseReminderHelper.getTodayCourses，
     * 已含调休/节假日映射），时间用 CourseTimeResolver 解析，按开始时间排序。
     */
    fun todayCourses(context: Context): List<QdWidgetCourse> = try {
        val repository = CourseRepository()
        CourseReminderHelper.getTodayCourses(context).map { course ->
            val start = CourseTimeResolver.getStartTime(course, repository)
            val end = CourseTimeResolver.getEndTime(course, repository)
            QdWidgetCourse(
                course = course,
                startMinutes = start.toMinutesOrNull(),
                endMinutes = end.toMinutesOrNull(),
                timeText = when {
                    start != null && end != null -> "$start–$end"
                    start != null -> start
                    else -> ""
                },
            )
        }.sortedBy { it.startMinutes ?: Int.MAX_VALUE }
    } catch (e: Exception) {
        emptyList()
    }

    /** 当前教学周（聚合小部件标题用）；不在教学周期内返回 null。 */
    fun currentWeekText(context: Context): String? = try {
        val repository = CourseRepository()
        val week = repository.getLiveTeachingWeek()
        val total = repository.getTotalWeeks()
        if (week in 1..total) "第${week}周" else null
    } catch (e: Exception) {
        null
    }

    private fun com.haooz.chedule.data.db.Qd_task.toWidgetTask(
        listById: Map<String, Pair<String, Int>>,
    ): QdWidgetTask {
        val (listName, listColor) = listById[list_id] ?: ("" to 0)
        return QdWidgetTask(
            id = id,
            title = title,
            listId = list_id,
            listName = listName,
            listColor = listColor,
            dueDate = due_date?.let { LocalDate.ofEpochDay(it) },
            dueTimeMinutes = due_time?.toInt(),
            priority = priority.toInt(),
            pinned = pinned != 0L,
        )
    }

    private fun String?.toMinutesOrNull(): Int? {
        if (this.isNullOrBlank()) return null
        val parts = split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }
}

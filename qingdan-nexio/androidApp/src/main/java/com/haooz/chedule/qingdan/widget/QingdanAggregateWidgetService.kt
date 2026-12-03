/**
 * 今日聚合小部件的集合服务（0.3.5）。
 *
 * 一条 ListView 拼两段（行类型区分）：段标题 / 课程行 / 任务行 / 空态行。
 * 课程状态在 onDataSetChanged 时按「现在」算：已上完灰显、正在上或下一节
 * 高亮（原版课表插件的 active 卡底）、其余普通白卡。数据全部按今天实时
 * 计算，跨天靠 Provider 的日期变更广播 + 30 分钟周期刷新重拉。
 */
package com.haooz.chedule.qingdan.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.content.ContextCompat
import com.haooz.chedule.R
import java.time.LocalDate
import java.time.LocalTime

class QingdanAggregateWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        QingdanAggregateWidgetFactory(applicationContext)
}

private sealed interface AggRow {
    data class Section(val text: String) : AggRow
    data class CourseRow(val course: QdWidgetCourse, val state: CourseState) : AggRow
    data class TaskRow(val task: QdWidgetTask) : AggRow
    data class Note(val text: String) : AggRow
}

private enum class CourseState { FINISHED, ACTIVE_OR_NEXT, UPCOMING }

private class QingdanAggregateWidgetFactory(
    private val context: Context,
) : RemoteViewsService.RemoteViewsFactory {

    private var rows: List<AggRow> = emptyList()

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val courses = QingdanWidgetData.todayCourses(context)
        val tasks = QingdanWidgetData.todayTasks(context)
        val nowMinutes = LocalTime.now().let { it.hour * 60 + it.minute }

        var nextMarked = false
        val courseRows = courses.map { course ->
            val state = when {
                course.endMinutes != null && course.endMinutes <= nowMinutes ->
                    CourseState.FINISHED
                !nextMarked -> {
                    nextMarked = true
                    CourseState.ACTIVE_OR_NEXT
                }
                else -> CourseState.UPCOMING
            }
            AggRow.CourseRow(course, state)
        }

        rows = buildList {
            add(AggRow.Section("今日课程 · ${courses.size}"))
            if (courseRows.isEmpty()) add(AggRow.Note("今日无课")) else addAll(courseRows)
            add(AggRow.Section("今日任务 · ${tasks.size}"))
            if (tasks.isEmpty()) {
                add(AggRow.Note("今天没有待办任务"))
            } else {
                tasks.forEach { add(AggRow.TaskRow(it)) }
            }
        }
    }

    override fun onDestroy() {
        rows = emptyList()
    }

    override fun getCount(): Int = rows.size

    override fun getViewAt(position: Int): RemoteViews = when (val row = rows[position]) {
        is AggRow.Section -> RemoteViews(context.packageName, R.layout.widget_qingdan_section_item).apply {
            setTextViewText(R.id.widget_qd_section_text, row.text)
        }
        is AggRow.Note -> RemoteViews(context.packageName, R.layout.widget_qingdan_note_item).apply {
            setTextViewText(R.id.widget_qd_note_text, row.text)
        }
        is AggRow.TaskRow -> buildQingdanTaskRow(
            context = context,
            task = row.task,
            today = LocalDate.now(),
            showListName = true,
            rowFilter = null, // 聚合任务行只开清单页，不改用户当前过滤
            targetTab = 1,
        )
        is AggRow.CourseRow -> buildCourseRow(row)
    }

    private fun buildCourseRow(row: AggRow.CourseRow): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_qingdan_course_item)
        val course = row.course.course
        views.setTextViewText(R.id.widget_qd_course_name, course.name)
        val sub = buildString {
            append(row.course.timeText)
            if (course.classroom.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(course.classroom)
            }
            if (course.teacher.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(course.teacher)
            }
        }
        views.setTextViewText(R.id.widget_qd_course_sub, sub)

        val nameColor: Int
        val subColor: Int
        when (row.state) {
            CourseState.FINISHED -> {
                views.setInt(R.id.widget_qd_course_root, "setBackgroundResource", 0)
                nameColor = ContextCompat.getColor(context, R.color.widget_time_start_color)
                subColor = ContextCompat.getColor(context, R.color.widget_time_end_color)
            }
            CourseState.ACTIVE_OR_NEXT -> {
                views.setInt(
                    R.id.widget_qd_course_root, "setBackgroundResource",
                    R.drawable.widget_card_active_background,
                )
                nameColor = ContextCompat.getColor(context, R.color.widget_name_color)
                subColor = ContextCompat.getColor(context, R.color.widget_time_start_color)
            }
            CourseState.UPCOMING -> {
                views.setInt(
                    R.id.widget_qd_course_root, "setBackgroundResource",
                    R.drawable.widget_card_background,
                )
                nameColor = ContextCompat.getColor(context, R.color.widget_name_color)
                subColor = ContextCompat.getColor(context, R.color.widget_time_start_color)
            }
        }
        views.setTextColor(R.id.widget_qd_course_name, nameColor)
        views.setTextColor(R.id.widget_qd_course_sub, subColor)

        // 色条：课程色（colorRes 是 ARGB Long）；已结束的课降透明度显灰。
        val barColor = course.colorRes.toInt().let { raw ->
            if (row.state == CourseState.FINISHED) {
                (raw and 0x00FFFFFF) or 0x55000000
            } else {
                raw or 0xFF000000.toInt()
            }
        }
        views.setInt(R.id.widget_qd_course_bar, "setBackgroundColor", barColor)

        // 整行点击 → 打开 App 今日页。
        val fillIn = Intent().apply {
            putExtra(QingdanWidgets.EXTRA_CLICK_TARGET, QingdanWidgets.TARGET_ROW)
            putExtra(QingdanWidgets.EXTRA_TASK_ID, "course:${course.id}")
            putExtra(QingdanWidgets.EXTRA_TARGET_TAB, 0)
        }
        views.setOnClickFillInIntent(R.id.widget_qd_course_root, fillIn)
        views.setViewVisibility(R.id.widget_qd_course_bar, View.VISIBLE)
        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    // 异构行回收由宿主按 RemoteViews 的 layoutId 区分（RemoteViewsFactory
    // 没有 getItemViewType，那是 BaseAdapter 的方法）；这里只需报行类型总数。
    override fun getViewTypeCount(): Int = 4

    override fun getItemId(position: Int): Long = position.toLong()

    override fun hasStableIds(): Boolean = false
}

package com.haooz.chedule.qingdan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.data.model.Course
import java.time.LocalDate

/**
 * 搬家阶段 1 验证件：原版宿主（MainActivity / CourseScheduleApp）今日页里的
 * 清单当日任务区，经 CourseScheduleApp 的 todayDayExtraContent 槽位 →
 * TodayScreen 的 dayExtraContent 注入。
 *
 * 本函数的组合位置在原宿主 Scaffold 子树内（今日页 pager 页内），所以这里
 * 组合的 [TaskEditSheet] 走 BlurBottomSheet 的 DialogLayout(
 * renderInRootScaffold = true) 时能找到根 Scaffold 的弹层宿主
 * （NexioPopupHost，在底栏之后绘制）——弹窗盖住底栏、层级与原版自家弹窗
 * 同级。这正是本阶段要验证的核心机制；壳里没有 nexioui Scaffold，同一
 * 弹窗只能退回就地绘制（课程详情被底栏压住的根源）。
 *
 * 数据读写与壳完全同源：同一个 [QingdanRepo]（底层是同一个 nexio.db
 * 连接），保存/删除/勾完成即时回写，壳与新家看到的是同一批数据。
 *
 * 编辑器状态就地持有（每页一份）：点任务开编辑、点「添加当日任务」开
 * 新建（预置该日期）。阶段 1 只验证「看任务 → 开编辑 → 存得回」闭环，
 * 课程联动预置、专注入口等不在本件范围内。
 */
@Composable
fun QingdanHostDayTasks(
    repo: QingdanRepo,
    courses: List<Course>,
    date: LocalDate,
    backdrop: GlassBackdrop,
) {
    val tasks by repo.tasks.collectAsState()
    val lists by repo.lists.collectAsState()
    val tags by repo.tags.collectAsState()
    val listById = remember(lists) { lists.associateBy { it.id } }
    val tagById = remember(tags) { tags.associateBy { it.id } }
    val coursesById = remember(courses) { courses.associateBy { it.id } }

    var editorOpen by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<QdTask?>(null) }
    var presetDueDate by remember { mutableStateOf<LocalDate?>(null) }

    val dayTasks = tasks.filter { it.dueDate == date }
    DayTasksSection(
        date = date,
        dayTasks = dayTasks,
        listById = listById,
        tagById = tagById,
        coursesById = coursesById,
        onToggleTaskDone = { task -> repo.setTaskDone(task, !task.done) },
        onEditTask = { task ->
            editingTask = task
            presetDueDate = null
            editorOpen = true
        },
        onAddTaskForDate = { d ->
            editingTask = null
            presetDueDate = d
            editorOpen = true
        },
    )

    TaskEditSheet(
        show = editorOpen,
        task = editingTask,
        lists = lists,
        tags = tags,
        liquidGlassBackdrop = backdrop,
        defaultListId = null,
        onDismiss = { editorOpen = false },
        onSave = { saved, subtaskTitles ->
            repo.saveTask(saved, subtaskTitles)
            editorOpen = false
        },
        courses = courses,
        presetDueDate = if (editingTask == null) presetDueDate else null,
        onCreateTag = { name -> repo.createTag(name) },
        listTaskCounts = remember(tasks) { tasks.groupingBy { it.listId }.eachCount() },
    )
}

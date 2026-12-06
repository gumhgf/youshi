package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.data.model.Course
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.nexioui.theme.NexioTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 原版宿主今日页里的「首页组件」区（IA Step 2）：按 [QdHomeCards] 的配置
 * 顺序 + 显隐，渲染 当日任务 / 习惯打卡 / 倒数纪念日 / 今日专注 四张卡。
 *
 * 组件被藏在首页也没关系——「我的」页保留每个功能的完整入口（兜底）。
 * 编辑器 [TaskEditSheet] 仍挂在这块子树里（组合在宿主 Scaffold 内，弹层走根宿主）。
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
    val habits by repo.habits.collectAsState()
    val checkins by repo.habitCheckins.collectAsState()
    val countdowns by repo.countdowns.collectAsState()
    val focusSessions by repo.focusSessions.collectAsState()
    val listById = remember(lists) { lists.associateBy { it.id } }
    val tagById = remember(tags) { tags.associateBy { it.id } }
    val coursesById = remember(courses) { courses.associateBy { it.id } }

    var editorOpen by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<QdTask?>(null) }
    var presetDueDate by remember { mutableStateOf<LocalDate?>(null) }

    // 订阅「首页组件」配置变化（AppStorage 本身不可观察，用 revision 触发重组）
    @Suppress("UNUSED_EXPRESSION")
    QdHomeCards.revision.value

    val enabled = QdHomeCards.enabled()
    val order = QdHomeCards.order().filter { it in enabled }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        order.forEach { id ->
            when (id) {
                "tasks" -> DayTasksSection(
                    date = date,
                    dayTasks = tasks.filter { it.dueDate == date },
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
                "habits" -> HomeCard("习惯打卡") { HomeHabitsRow(habits, checkins) }
                "countdowns" -> HomeCard("倒数纪念日") { HomeCountdownsRow(countdowns) }
                "focus" -> HomeCard("今日专注") { HomeFocusRow(focusSessions) }
            }
        }
    }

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

@Composable
private fun HomeCard(title: String, content: @Composable () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun HomeHabitsRow(habits: List<QdHabit>, checkins: Set<Pair<String, Long>>) {
    val scheme = NexioTheme.colorScheme
    val today = LocalDate.now()
    val todayEpoch = today.toEpochDay()
    val doneToday = habits.count { (it.id to todayEpoch) in checkins }
    Text(
        if (habits.isEmpty()) "还没有习惯 · 去「我的 → 习惯」添加"
        else "今日 $doneToday/${habits.size}",
        fontSize = 12.5.sp,
        color = scheme.onSurfaceVariantSummary,
    )
    if (habits.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (6 downTo 0).forEach { back ->
                val day = todayEpoch - back
                val on = habits.any { (it.id to day) in checkins }
                Box(
                    Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (on) scheme.primary else scheme.surface),
                )
            }
        }
    }
}

@Composable
private fun HomeCountdownsRow(countdowns: List<QdCountdown>) {
    val scheme = NexioTheme.colorScheme
    val today = LocalDate.now()
    val upcoming = countdowns
        .map { it.name to qdCountdownDays(it, today) }
        .sortedBy { it.second }
        .take(3)
    if (upcoming.isEmpty()) {
        Text(
            "还没有倒数日 · 去「我的 → 习惯与倒数日」添加",
            fontSize = 12.5.sp,
            color = scheme.onSurfaceVariantSummary,
        )
    } else {
        upcoming.forEach { (name, days) ->
            Text(
                "$name  ·  ${homeCountdownLabel(days)}",
                fontSize = 13.sp,
                color = scheme.onSurface,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun HomeFocusRow(sessions: List<QdFocusSession>) {
    val scheme = NexioTheme.colorScheme
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    val todayMinutes = sessions
        .filter { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() == today }
        .sumOf { it.durationSeconds } / 60
    Text(
        if (todayMinutes <= 0) "今天还没开始专注" else "今日已专注 $todayMinutes 分钟",
        fontSize = 12.5.sp,
        color = scheme.onSurfaceVariantSummary,
    )
}

private fun homeCountdownLabel(days: Int): String = when {
    days == 0 -> "今天"
    days > 0 -> "${days}天后"
    else -> "已过${-days}天"
}

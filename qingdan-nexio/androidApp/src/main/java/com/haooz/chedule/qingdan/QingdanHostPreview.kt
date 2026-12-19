package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.data.model.Course
import com.haooz.chedule.shower.ShowerStore
import com.haooz.chedule.ui.activities.MainActivity
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.LocalAppRouter
import com.haooz.nexioui.theme.NexioTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 原版宿主今日页里的「首页组件」区（IA Step 2）：按 [QdHomeCards] 配置渲染
 * 当日任务 / 习惯打卡 / 倒数纪念日 / 今日专注 / 洗澡 / 学业管理 六类卡片。
 * 洗澡、学业管理卡点击可直达对应页。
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
    val exams by repo.exams.collectAsState()
    val listById = remember(lists) { lists.associateBy { it.id } }
    val tagById = remember(tags) { tags.associateBy { it.id } }
    val coursesById = remember(courses) { courses.associateBy { it.id } }
    val context = LocalContext.current

    var editorOpen by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<QdTask?>(null) }
    var presetDueDate by remember { mutableStateOf<LocalDate?>(null) }

    @Suppress("UNUSED_EXPRESSION")
    QdHomeCards.revision.value

    val enabled = QdHomeCards.enabled()
    // 当日任务固定排在最前（用户要求「当日任务在小部件上方」）：
    // 其余组件（瓷砖网格 / 倒数 / 专注）按首页组件设置里的顺序排在后面。
    val order = listOf("tasks").filter { it in enabled } +
        QdHomeCards.order().filter { it in enabled && it != "tasks" }

    // 2×2 数据瓷砖（0.8.x 规格 §四 首页下半部分）：
    // 洗澡 / 学业 / 待取快递 / 最近考试 / 习惯打卡 五块合并成一张网格。
    val tileData = rememberHomeTileData(exams, date)
    val router = LocalAppRouter.current
    val tileIds = setOf("shower", "academic", "express", "exams", "habits")
    // 网格里各块的顺序 = 首页组件配置里这几个 id 的先后（显隐已在 order 里过滤）。
    // 以前网格写死五块、顺序固定，组件设置对瓷砖完全失效——用户反馈的「设置失效」就是这个。
    val gridOrder = order.filter { it in tileIds }
    // 考试周自动置顶（规格 §四 第 6 条）：只在网格内部把「最近考试」挪到第一格，
    // 不再把整个网格顶到当日任务上面（之前按 exams 排序整个 order，网格会被提到最前）。
    val inExamWeek = remember(exams, date) {
        exams.any { it.daysLeft(date) in 0..7 }
    }
    val orderedGrid = if (inExamWeek) {
        gridOrder.sortedBy { if (it == "exams") 0 else 1 }
    } else {
        gridOrder
    }
    // 网格在「第一个瓷砖类卡片」的位置渲染一次（跟着 order 走）
    val firstTileIndex = order.indexOfFirst { it in tileIds }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        order.forEachIndexed { index, id ->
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
                "countdowns" -> HomeCard("倒数纪念日") { HomeCountdownsRow(countdowns) }
                "focus" -> HomeCard("今日专注") { HomeFocusRow(focusSessions) }
                else -> if (id in tileIds) {
                    // 瓷砖类卡片合并成一格网，只在第一个瓷砖位置渲染一次
                    if (index == firstTileIndex) {
                        val todayEpoch = date.toEpochDay()
                        val habitDone = habits.count { (it.id to todayEpoch) in checkins }
                        HomeTileGrid(
                            tileIds = orderedGrid,
                            showerBalance = tileData.showerBalance,
                            gpa = tileData.gpa,
                            pickupCount = tileData.pickupCount,
                            pickupStation = tileData.pickupStation,
                            examDays = tileData.examDays,
                            examCourse = tileData.examCourse,
                            examDate = tileData.examDate,
                            habitTotal = habits.size,
                            habitDone = habitDone,
                            onShower = { openMainExtra(context, "extra_open_shower") },
                            onAcademic = { openMainExtra(context, "extra_open_academic") },
                            onExam = { openMainExtra(context, "qingdan_open_exam") },
                            onExpress = { router.navigate(AppRoute.Express) },
                            // 有习惯才有这一格（无习惯时不显示，规格）；点了去习惯页
                            onHabits = if (habits.isNotEmpty()) {
                                { router.navigate(AppRoute.QingdanHabits) }
                            } else null,
                        )
                    }
                }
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
private fun HomeCard(title: String, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerHigh)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            if (onClick != null) {
                Spacer(Modifier.weight(1f))
                Text("›", fontSize = 16.sp, color = scheme.onSurfaceVariantSummary)
            }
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
        if (habits.isEmpty()) "还没有习惯 · 去「我的 → 习惯」添加" else "今日 $doneToday/${habits.size}",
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


/**
 * 最近考试卡（规格 §四 第 6 条）：显示**最近一门考试的倒计时天数与课程日期**。
 * 没有未考考试时给一行引导；考试周由外层把这张卡排到最前。
 */


/** 用 Intent 深链打开主界面并落到指定页（洗澡/学业）——比注入块里走 Compose 路由稳妥。 */
private fun openMainExtra(context: android.content.Context, extra: String) {
    context.startActivity(
        Intent(context, MainActivity::class.java).apply {
            putExtra(extra, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        },
    )
}

private fun homeCountdownLabel(days: Int): String = when {
    days == 0 -> "今天"
    days > 0 -> "${days}天后"
    else -> "已过${-days}天"
}

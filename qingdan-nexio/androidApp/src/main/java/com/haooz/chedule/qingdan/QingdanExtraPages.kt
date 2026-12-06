package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dotmatrix.PixelText
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.chedule.ui.components.text.material.Text
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 工具页合集（0.4.0）：垃圾桶 / 习惯与倒数日 / 任务模板 / 专注统计与成就。
 * 都走宿主路由（QingdanRoutes 包装 DocumentPageScaffold），页面本体只管内容。
 *
 * 0.4.2：四页统一套 QingdanDocScaffold 骨架（qingdanDocScroll +
 * qingdanDocPadding）——0.4.0 时只给了 top = 8.dp、没接折叠顶栏让位链，
 * 首卡与宿主大标题重叠（用户真机截图）。卡片底色对齐原版页面
 * （CardDefaults 默认 surfaceContainer），分组标题用原版 SmallTitle。
 */

// ── 成就值（0.4.0）──────────────────────────────────────
// 规则：已完成任务 ×10 + 习惯打卡 ×5 + 专注分钟 ×1（向下取整）。
// 等级门槛（累计积分）：Lv1 0 / Lv2 100 / Lv3 300 / Lv4 600 / Lv5 1000 /
// Lv6 1500 / Lv7 2200 / Lv8 3000 / Lv9 4000 / Lv10 5500（满级）。

data class QdAchievement(
    val points: Int,
    val level: Int,
    /** 本级下限积分与下一级门槛（满级时 nextAt 为 null）。 */
    val levelFloor: Int,
    val nextAt: Int?,
    val completedTasks: Int,
    val habitCheckins: Int,
    val focusMinutes: Int,
)

private val QD_LEVEL_THRESHOLDS = listOf(0, 100, 300, 600, 1000, 1500, 2200, 3000, 4000, 5500)

fun qdAchievementOf(tasks: List<QdTask>, habitCheckinCount: Int, focusSessions: List<QdFocusSession>): QdAchievement {
    val completed = tasks.count { it.done }
    val focusMinutes = focusSessions.sumOf { it.durationSeconds } / 60
    val points = completed * 10 + habitCheckinCount * 5 + focusMinutes
    val levelIndex = QD_LEVEL_THRESHOLDS.indexOfLast { points >= it }.coerceAtLeast(0)
    return QdAchievement(
        points = points,
        level = levelIndex + 1,
        levelFloor = QD_LEVEL_THRESHOLDS[levelIndex],
        nextAt = QD_LEVEL_THRESHOLDS.getOrNull(levelIndex + 1),
        completedTasks = completed,
        habitCheckins = habitCheckinCount,
        focusMinutes = focusMinutes,
    )
}

private fun qdFormatMinutes(totalMinutes: Int): String = when {
    totalMinutes <= 0 -> "0 分钟"
    totalMinutes < 60 -> "$totalMinutes 分钟"
    totalMinutes % 60 == 0 -> "${totalMinutes / 60} 小时"
    else -> "${totalMinutes / 60} 小时 ${totalMinutes % 60} 分"
}

// ── 垃圾桶 ───────────────────────────────────────────────

@Composable
fun TrashPage(
    repo: QingdanRepo,
    trashed: List<QdTask>,
    lists: List<QdList>,
    scrollBehavior: SharedScrollBehavior? = null,
) {
    val scheme = NexioTheme.colorScheme
    val listById = remember(lists) { lists.associateBy { it.id } }
    // 只列子树根（父任务不在垃圾桶里的），子任务随根一起恢复/清删
    val trashedIds = remember(trashed) { trashed.map { it.id }.toSet() }
    val roots = remember(trashed) {
        trashed.filter { it.parentTaskId == null || it.parentTaskId !in trashedIds }
            .sortedByDescending { it.deletedAt ?: 0L }
    }
    fun subtreeOf(root: QdTask): List<QdTask> {
        val children = trashed.groupBy { it.parentTaskId }
        val out = mutableListOf<QdTask>()
        fun walk(task: QdTask) {
            out.add(task)
            children[task.id]?.forEach { walk(it) }
        }
        walk(root)
        return out
    }
    var confirmPurgeId by remember { mutableStateOf<String?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    val deletedFormat = remember { DateTimeFormatter.ofPattern("M月d日 HH:mm") }

    LazyColumn(
        Modifier.fillMaxSize().qingdanDocScroll(scrollBehavior),
        contentPadding = qingdanDocPadding(hasSmallTitle = false),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "删除的任务先放这里，30 天后自动清掉；恢复会连子任务和附件一起带回",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f),
                )
                if (roots.isNotEmpty()) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (confirmEmpty) scheme.error else scheme.surfaceContainerHigh)
                            .clickable {
                                if (confirmEmpty) {
                                    repo.purgeAllTrashed()
                                    confirmEmpty = false
                                } else {
                                    confirmEmpty = true
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            if (confirmEmpty) "确认清空？" else "清空垃圾桶",
                            fontSize = 12.sp,
                            color = if (confirmEmpty) Color.White else scheme.error,
                        )
                    }
                }
            }
        }
        if (roots.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                    Text("垃圾桶是空的", fontSize = 14.sp, color = scheme.onSurfaceVariantSummary)
                }
            }
        }
        items(roots, key = { it.id }) { root ->
            val subtree = remember(root.id, trashed) { subtreeOf(root) }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(root.title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                    Text(
                        buildString {
                            listById[root.listId]?.let { append("清单「${it.name}」 · ") }
                            append(
                                "删除于 " + java.time.Instant.ofEpochMilli(root.deletedAt ?: 0L)
                                    .atZone(java.time.ZoneId.systemDefault())
                                    .format(deletedFormat),
                            )
                            if (subtree.size > 1) append(" · 含 ${subtree.size - 1} 个子任务")
                            if (root.attachments.isNotEmpty()) append(" · 附件 ${root.attachments.size}")
                        },
                        fontSize = 11.5.sp,
                        color = scheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(scheme.primary)
                                .clickable { repo.restoreTasks(subtree) }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text("恢复", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (confirmPurgeId == root.id) scheme.error
                                    else scheme.error.copy(alpha = 0.12f),
                                )
                                .clickable {
                                    if (confirmPurgeId == root.id) {
                                        repo.purgeTask(root)
                                        confirmPurgeId = null
                                    } else {
                                        confirmPurgeId = root.id
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                if (confirmPurgeId == root.id) "确认彻底删除？" else "彻底删除",
                                fontSize = 12.5.sp,
                                color = if (confirmPurgeId == root.id) Color.White else scheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── 习惯与倒数日 ─────────────────────────────────────────

/** 连续天数：今天已打卡从今天数起；今天没打但昨天打了从昨天数起（还没断）。 */
private fun qdStreak(days: Set<Long>, today: LocalDate): Int {
    var cursor = when {
        today.toEpochDay() in days -> today
        today.minusDays(1).toEpochDay() in days -> today.minusDays(1)
        else -> return 0
    }
    var streak = 0
    while (cursor.toEpochDay() in days) {
        streak++
        cursor = cursor.minusDays(1)
    }
    return streak
}

@Composable
fun HabitsPage(
    repo: QingdanRepo,
    habits: List<QdHabit>,
    checkins: Set<Pair<String, Long>>,
    countdowns: List<QdCountdown>,
    scrollBehavior: SharedScrollBehavior? = null,
) {
    val scheme = NexioTheme.colorScheme
    val today = LocalDate.now()
    // 习惯表单
    var habitName by remember { mutableStateOf("") }
    var habitTarget by remember { mutableStateOf(7) }
    var habitColor by remember { mutableStateOf(QdPalette.colors[0]) }
    var confirmDeleteHabitId by remember { mutableStateOf<String?>(null) }
    // 倒数日表单（新增与编辑共用，editingCountdownId 非空为编辑态）
    var cdName by remember { mutableStateOf("") }
    var cdDate by remember { mutableStateOf<LocalDate?>(null) }
    var cdYearly by remember { mutableStateOf(false) }
    var editingCountdownId by remember { mutableStateOf<String?>(null) }
    var showCdDateSheet by remember { mutableStateOf(false) }
    var confirmDeleteCdId by remember { mutableStateOf<String?>(null) }

    // 倒数日排序：临近的在前（每年的按下次周年算；一次性的已过沉底）
    val sortedCountdowns = remember(countdowns, today) {
        countdowns.map { cd ->
            val days = qdCountdownDays(cd, today)
            val sortKey = when {
                cd.yearly -> days
                days >= 0 -> days
                else -> 100_000 + (-days)
            }
            cd to sortKey
        }.sortedBy { it.second }.map { it.first }
    }

    LazyColumn(
        Modifier.fillMaxSize().qingdanDocScroll(scrollBehavior),
        contentPadding = qingdanDocPadding(hasSmallTitle = true),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SmallTitle(text = "习惯")
        }
        if (habits.isEmpty()) {
            item {
                Text(
                    "还没有习惯，用下面的表单加一个",
                    fontSize = 12.5.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
        }
        items(habits, key = { it.id }) { habit ->
            val days = remember(checkins, habit.id) {
                checkins.filter { it.first == habit.id }.map { it.second }.toSet()
            }
            val streak = remember(days) { qdStreak(days, today) }
            val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
            val weekCount = (0..6).count { weekStart.plusDays(it.toLong()).toEpochDay() in days }
            val todayChecked = today.toEpochDay() in days
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(Color(habit.color)))
                        Spacer(Modifier.width(8.dp))
                        Text(habit.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (todayChecked) scheme.primary else scheme.surface)
                                .clickable { repo.setHabitCheckin(habit.id, today.toEpochDay(), !todayChecked) }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                if (todayChecked) "今日已打卡 ✓" else "今日打卡",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (todayChecked) scheme.onPrimary else scheme.onSurface,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "连续 $streak 天 · 本周 $weekCount/${habit.targetPerWeek} 次",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(8.dp))
                    // 近 5 周热力点阵：行=周（旧→新），列=周一到周日；点格子补打卡
                    val heatStart = weekStart.minusWeeks(4)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        (0..4).forEach { week ->
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                (0..6).forEach { dow ->
                                    val date = heatStart.plusDays((week * 7 + dow).toLong())
                                    val checked = date.toEpochDay() in days
                                    val future = date.isAfter(today)
                                    Box(
                                        Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                when {
                                                    future -> scheme.surface.copy(alpha = 0.4f)
                                                    checked -> Color(habit.color)
                                                    else -> scheme.surface
                                                },
                                            )
                                            .clickable(enabled = !future) {
                                                repo.setHabitCheckin(habit.id, date.toEpochDay(), !checked)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (date == today) {
                                            Box(
                                                Modifier.size(5.dp).clip(CircleShape)
                                                    .background(if (checked) Color.White else scheme.primary),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "${heatStart.plusDays((week * 7).toLong()).monthValue}月${heatStart.plusDays((week * 7).toLong()).dayOfMonth}日周",
                                    fontSize = 10.5.sp,
                                    color = scheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row {
                        Text(
                            "点过去的格子可补打卡",
                            fontSize = 11.sp,
                            color = scheme.onSurfaceVariantSummary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (confirmDeleteHabitId == habit.id) "确认删除？" else "删除习惯",
                            fontSize = 11.5.sp,
                            color = scheme.error,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (confirmDeleteHabitId == habit.id) {
                                        repo.deleteHabit(habit)
                                        confirmDeleteHabitId = null
                                    } else {
                                        confirmDeleteHabitId = habit.id
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text("新建习惯", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(scheme.surface)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        BasicTextField(
                            value = habitName,
                            onValueChange = { habitName = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 14.sp, color = scheme.onSurface),
                            cursorBrush = SolidColor(scheme.primary),
                            decorationBox = { inner ->
                                if (habitName.isEmpty()) {
                                    Text("习惯名称，如 晨跑 / 背单词", fontSize = 14.sp, color = scheme.onSurfaceVariantSummary)
                                }
                                inner()
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("目标", fontSize = 12.5.sp, color = scheme.onSurfaceVariantSummary)
                        (listOf(7 to "每天") + (1..6).map { it to "每周${it}次" }).forEach { (value, label) ->
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (habitTarget == value) scheme.primary else scheme.surface)
                                    .clickable { habitTarget = value }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    label,
                                    fontSize = 12.sp,
                                    color = if (habitTarget == value) scheme.onPrimary else scheme.onSurface,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("颜色", fontSize = 12.5.sp, color = scheme.onSurfaceVariantSummary)
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QdPalette.colors.forEach { colorValue ->
                                Box(
                                    Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(colorValue))
                                        .clickable { habitColor = colorValue },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (habitColor == colorValue) {
                                        Text("✓", fontSize = 12.sp, color = Color.White)
                                    }
                                }
                            }
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (habitName.isNotBlank()) scheme.primary else scheme.surface)
                                .clickable(enabled = habitName.isNotBlank()) {
                                    repo.addHabit(habitName, habitColor, habitTarget)
                                    habitName = ""
                                }
                                .padding(horizontal = 16.dp, vertical = 7.dp),
                        ) {
                            Text(
                                "添加",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (habitName.isNotBlank()) scheme.onPrimary else scheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            SmallTitle(text = "倒数纪念日")
        }
        if (sortedCountdowns.isEmpty()) {
            item {
                Text(
                    "还没有倒数日，用下面的表单加一个",
                    fontSize = 12.5.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
        }
        items(sortedCountdowns, key = { it.id }) { cd ->
            val days = qdCountdownDays(cd, today)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            editingCountdownId = cd.id
                            cdName = cd.name
                            cdDate = cd.targetDate
                            cdYearly = cd.yearly
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(cd.name, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            cd.targetDate
                                .format(DateTimeFormatter.ofPattern("yyyy年M月d日")) +
                                if (cd.yearly) " · 每年重复" else "",
                            fontSize = 11.5.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primary.copy(alpha = 0.13f))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            when {
                                days == 0 -> "就是今天"
                                days > 0 -> "还有 $days 天"
                                else -> "已过 ${-days} 天"
                            },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.primary,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (confirmDeleteCdId == cd.id) "确认？" else "删除",
                        fontSize = 12.sp,
                        color = scheme.error,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                if (confirmDeleteCdId == cd.id) {
                                    repo.deleteCountdown(cd)
                                    confirmDeleteCdId = null
                                    if (editingCountdownId == cd.id) editingCountdownId = null
                                } else {
                                    confirmDeleteCdId = cd.id
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(
                        if (editingCountdownId != null) "编辑倒数日（点上面的条目载入）" else "新建倒数日",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(scheme.surface)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        BasicTextField(
                            value = cdName,
                            onValueChange = { cdName = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 14.sp, color = scheme.onSurface),
                            cursorBrush = SolidColor(scheme.primary),
                            decorationBox = { inner ->
                                if (cdName.isEmpty()) {
                                    Text("名称，如 考试 / 生日 / 纪念日", fontSize = 14.sp, color = scheme.onSurfaceVariantSummary)
                                }
                                inner()
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(scheme.surface)
                                .clickable { showCdDateSheet = true }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                cdDate?.format(DateTimeFormatter.ofPattern("yyyy年M月d日")) ?: "选择日期",
                                fontSize = 12.5.sp,
                                color = scheme.onSurface,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (cdYearly) scheme.primary.copy(alpha = 0.14f) else scheme.surface)
                                .clickable { cdYearly = !cdYearly }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                if (cdYearly) "每年重复 ✓" else "每年重复",
                                fontSize = 12.5.sp,
                                color = if (cdYearly) scheme.primary else scheme.onSurface,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (editingCountdownId != null) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(scheme.surface)
                                    .clickable {
                                        editingCountdownId = null
                                        cdName = ""
                                        cdDate = null
                                        cdYearly = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Text("取消编辑", fontSize = 12.5.sp, color = scheme.onSurface)
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (cdName.isNotBlank() && cdDate != null) scheme.primary else scheme.surface,
                                )
                                .clickable(enabled = cdName.isNotBlank() && cdDate != null) {
                                    val editing = countdowns.firstOrNull { it.id == editingCountdownId }
                                    if (editing != null) {
                                        repo.updateCountdown(
                                            editing.copy(name = cdName.trim(), targetDate = cdDate!!, yearly = cdYearly),
                                        )
                                    } else {
                                        repo.addCountdown(cdName, cdDate!!, cdYearly)
                                    }
                                    editingCountdownId = null
                                    cdName = ""
                                    cdDate = null
                                    cdYearly = false
                                }
                                .padding(horizontal = 16.dp, vertical = 7.dp),
                        ) {
                            Text(
                                if (editingCountdownId != null) "保存" else "添加",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (cdName.isNotBlank() && cdDate != null) scheme.onPrimary else scheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
        }
    }

    QingdanDateSheet(
        show = showCdDateSheet,
        initial = QdDateSelection(cdDate, null, null, ""),
        onDismiss = { showCdDateSheet = false },
        onConfirm = { selection ->
            cdDate = selection.date
            showCdDateSheet = false
        },
    )
}

/** 倒数日天数：每年的按下一次周年（今天就是 0）；一次性的为目标日减今天（可负）。 */
internal fun qdCountdownDays(cd: QdCountdown, today: LocalDate): Int {
    val target = cd.targetDate
    if (!cd.yearly) {
        return (target.toEpochDay() - today.toEpochDay()).toInt()
    }
    var next = runCatching { LocalDate.of(today.year, target.month, target.dayOfMonth) }
        .getOrElse { LocalDate.of(today.year, target.month, 28) }
    if (next.isBefore(today)) {
        next = runCatching { LocalDate.of(today.year + 1, target.month, target.dayOfMonth) }
            .getOrElse { LocalDate.of(today.year + 1, target.month, 28) }
    }
    return (next.toEpochDay() - today.toEpochDay()).toInt()
}

// ── 任务模板 ─────────────────────────────────────────────

@Composable
fun TemplatesPage(
    templates: List<QdTemplate>,
    onDelete: (QdTemplate) -> Unit,
    onCreate: (QdTemplate) -> Unit,
    scrollBehavior: SharedScrollBehavior? = null,
) {
    val scheme = NexioTheme.colorScheme
    var confirmDeleteId by remember { mutableStateOf<String?>(null) }
    LazyColumn(
        Modifier.fillMaxSize().qingdanDocScroll(scrollBehavior),
        contentPadding = qingdanDocPadding(hasSmallTitle = false),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                "模板从任务编辑页「存为模板」生成；用模板新建后会直接打开编辑",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariantSummary,
            )
        }
        if (templates.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                    Text("还没有模板", fontSize = 14.sp, color = scheme.onSurfaceVariantSummary)
                }
            }
        }
        items(templates, key = { it.id }) { template ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(template.name, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        buildString {
                            append("标题「${template.title}」")
                            append(
                                " · 优先级 " + when (template.priority) {
                                    3 -> "高"
                                    2 -> "中"
                                    1 -> "低"
                                    else -> "无"
                                },
                            )
                            if (template.tagIds.isNotEmpty()) append(" · ${template.tagIds.size} 个标签")
                            if (template.subtaskTitles.isNotEmpty()) append(" · ${template.subtaskTitles.size} 条检查事项")
                        },
                        fontSize = 11.5.sp,
                        color = scheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(scheme.primary)
                                .clickable { onCreate(template) }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text("用此模板新建", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (confirmDeleteId == template.id) scheme.error
                                    else scheme.error.copy(alpha = 0.12f),
                                )
                                .clickable {
                                    if (confirmDeleteId == template.id) {
                                        onDelete(template)
                                        confirmDeleteId = null
                                    } else {
                                        confirmDeleteId = template.id
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                if (confirmDeleteId == template.id) "确认删除？" else "删除",
                                fontSize = 12.5.sp,
                                color = if (confirmDeleteId == template.id) Color.White else scheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── 专注统计与成就 ───────────────────────────────────────

@Composable
fun StatsPage(
    sessions: List<QdFocusSession>,
    tasks: List<QdTask>,
    habitCheckinCount: Int,
    scrollBehavior: SharedScrollBehavior? = null,
) {
    val scheme = NexioTheme.colorScheme
    val achievement = remember(tasks, habitCheckinCount, sessions) {
        qdAchievementOf(tasks, habitCheckinCount, sessions)
    }
    val today = LocalDate.now()
    // 性能：下面三项原来每次都把整份专注记录（可能上千条）逐条做时区换算——
    // 而且是 1 + 1 + 7 共 9 遍全扫。改成 remember，并按日期先分桶，9 遍变 1 遍。
    val focusStats = remember(sessions, today) {
        val zone = java.time.ZoneId.systemDefault()
        val byDate = sessions.groupBy {
            java.time.Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate()
        }
        fun sumOf(dates: Collection<java.time.LocalDate>) =
            dates.sumOf { d -> byDate[d].orEmpty().sumOf { it.durationSeconds } }
        val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val last7 = (6 downTo 0).map { back -> today.minusDays(back.toLong()) }
        Triple(
            sumOf(listOf(today)),
            sumOf((0..6L).map { weekStart.plusDays(it) }),
            last7.map { it to sumOf(listOf(it)) },
        )
    }
    val todaySeconds = focusStats.first
    val weekSeconds = focusStats.second
    val last7 = focusStats.third
    val maxDaySeconds = (last7.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)

    LazyColumn(
        Modifier.fillMaxSize().qingdanDocScroll(scrollBehavior),
        contentPadding = qingdanDocPadding(hasSmallTitle = false),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(scheme.primary.copy(alpha = 0.14f), scheme.onSurface),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("成就值", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(scheme.primary)
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text("Lv${achievement.level}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.onPrimary)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // 极简（0.5.4）：成就值数字走方点像素字，「分」单位保留
                    // 普通字体并排（像素字模只有数字与常用符号）。
                    if (qdMinimal()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PixelText(
                                text = achievement.points.toString(),
                                color = scheme.onSurface,
                                fontSize = 26.sp,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("分", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text("${achievement.points} 分", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    // 等级进度条：本级下限 → 下一级门槛
                    val nextAt = achievement.nextAt
                    if (nextAt != null) {
                        val fraction = ((achievement.points - achievement.levelFloor).toFloat() /
                            (nextAt - achievement.levelFloor).coerceAtLeast(1)).coerceIn(0f, 1f)
                        Box(
                            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                                .background(scheme.surface),
                        ) {
                            Box(
                                Modifier.fillMaxWidth(fraction).height(8.dp)
                                    .clip(RoundedCornerShape(50)).background(scheme.primary),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "距 Lv${achievement.level + 1} 还差 ${nextAt - achievement.points} 分",
                            fontSize = 11.5.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                    } else {
                        Text("已达最高等级", fontSize = 11.5.sp, color = scheme.onSurfaceVariantSummary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "完成任务 ${achievement.completedTasks} ×10 · 习惯打卡 ${achievement.habitCheckins} ×5 · 专注 ${achievement.focusMinutes} 分钟 ×1",
                        fontSize = 11.5.sp,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "今日专注" to qdFormatMinutes(todaySeconds / 60),
                    "本周专注" to qdFormatMinutes(weekSeconds / 60),
                    "专注次数" to sessions.size.toString(),
                ).forEach { (label, value) ->
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.defaultColors(),
                    ) {
                        Column(
                            Modifier.padding(vertical = 12.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // 极简（0.5.4）：纯数字值（专注次数）走像素字；
                            // 「25 分钟」这类数字+单位混合串保持普通字体。
                            if (qdMinimal() && value.isNotEmpty() && value.all { it.isDigit() }) {
                                PixelText(text = value, color = scheme.onSurface, fontSize = 16.sp)
                            } else {
                                Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(label, fontSize = 11.sp, color = scheme.onSurfaceVariantSummary)
                        }
                    }
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("近 7 天专注", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth().height(110.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        last7.forEach { (date, seconds) ->
                            Column(
                                Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                // 极简（0.5.4）：柱顶分钟数拆数字+单位，数字走像素字
                                if (qdMinimal() && seconds > 0) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        PixelText(
                                            text = (seconds / 60).toString(),
                                            color = scheme.onSurfaceVariantSummary,
                                            fontSize = 10.sp,
                                        )
                                        Text(
                                            "分",
                                            fontSize = 10.sp,
                                            color = scheme.onSurfaceVariantSummary,
                                        )
                                    }
                                } else {
                                    Text(
                                        if (seconds > 0) "${seconds / 60}分" else "",
                                        fontSize = 10.sp,
                                        color = scheme.onSurfaceVariantSummary,
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height((6 + 74 * (seconds.toFloat() / maxDaySeconds)).dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (date == today) scheme.primary
                                            else scheme.primary.copy(alpha = 0.45f),
                                        ),
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    "${date.monthValue}/${date.dayOfMonth}",
                                    fontSize = 10.sp,
                                    color = scheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                    if (sessions.isEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "还没有专注记录——去专注页跑完一整轮就会记下",
                            fontSize = 11.5.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}

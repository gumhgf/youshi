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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.material.Text
import java.time.LocalDate

/**
 * 当日任务区：接在原版今日页课程分组下方，任务行用清单现有的 TaskRow 口径。
 * 搬家阶段 1 起原宿主内的注入内容（QingdanHostDayTasks）复用本节。
 * （0.4.3 死代码清理：同文件的壳版 QingdanTodayTab / QingdanMonthPickerDialog
 * 已随壳代码一并删除，本节因被宿主注入件复用而保留，文件随之改名。）
 */
@Composable
fun DayTasksSection(
    date: LocalDate,
    dayTasks: List<QdTask>,
    listById: Map<String, QdList>,
    tagById: Map<String, QdTag>,
    coursesById: Map<String, com.haooz.chedule.data.model.Course>,
    onToggleTaskDone: (QdTask) -> Unit,
    onEditTask: (QdTask) -> Unit,
    onAddTaskForDate: (LocalDate) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val minimal = qdMinimal()
    val palette = rememberQdMinimalPalette()
    // 性能：本节挂在今日页里随顶栏折叠进度频繁重组，两次 filter+sort 每次
    // 都重建列表（还会让下游 forEach 的 lambda 身份变化）。按任务集 remember。
    val (active, done) = remember(dayTasks) {
        val cmp = compareByDescending<QdTask> { it.pinned }.thenBy { it.sortOrder }
        dayTasks.filter { !it.done }.sortedWith(cmp) to dayTasks.filter { it.done }.sortedWith(cmp)
    }
    val openCount = active.size
    Column(
        Modifier.fillMaxWidth(),
        // 极简（0.5.0）：任务行自带底分隔线，行距归 0 与清单页同构。
        verticalArrangement = Arrangement.spacedBy(if (minimal) 0.dp else 8.dp),
    ) {
        // ── 标题行（v0.6.1 ⑧ 重做）──
        // 旧实现把 GroupHeader 直接塞进 Row：那个小件自带 top=24dp /
        // bottom=8dp 的内边距、且极简/玻璃两态自身高度不同，塞进
        // CenterVertically 的 Row 后「N 项」按整行中线对齐，视觉上永远
        // 比标题高出一截（真机反馈的「计数与标题不对齐」）。
        // 现在自绘：上留白移到 Row 外层，标题与计数按 baseline 对齐
        // （文字基线才是排版意义上的"对齐"）；计数并与待办数联动——
        // 全部完成时写「N 项 · 已全部完成」，不再只是个裸数字。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (minimal) 24.dp else 18.dp, bottom = if (minimal) 8.dp else 6.dp),
        ) {
            Text(
                "当日任务",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = if (minimal) 0.08.sp else 0.sp,
                color = if (minimal) palette.ink2 else scheme.onSurfaceVariantSummary,
                // 两段文字按基线对齐（alignByBaseline）：12sp 与 11.5sp 行高
                // 不同，靠 CenterVertically 对齐会让计数看着偏高/偏矮，
                // 基线才是排版意义上的「同一行」。
                modifier = Modifier.alignByBaseline(),
            )
            Spacer(Modifier.width(if (minimal) 8.dp else 6.dp))
            // 空日不能说「已全部完成」——那是「有任务且都做完了」的说辞，
            // 空日只报 0 项，别撒谎。
            val countText = when {
                dayTasks.isEmpty() -> "0 项"
                openCount == 0 -> "${dayTasks.size} 项 · 已全部完成"
                else -> "$openCount 待办 / ${dayTasks.size} 项"
            }
            Text(
                countText,
                fontSize = 11.5.sp,
                color = if (minimal) palette.ink3 else scheme.onSurfaceVariantActions,
                modifier = Modifier.alignByBaseline(),
            )
        }
        if (dayTasks.isEmpty()) {
            Text(
                "这一天没有安排任务",
                fontSize = 13.sp,
                color = if (minimal) palette.ink3 else scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        } else {
            (active + done).forEach { task ->
                val course = task.courseId?.let { coursesById[it] }
                TaskRow(
                    task = task,
                    list = listById[task.listId],
                    tags = task.tagIds.mapNotNull { tagById[it] },
                    onToggleDone = { onToggleTaskDone(task) },
                    onClick = { onEditTask(task) },
                    courseName = course?.name?.let { qdCourseChipLabel(it, task.linkType, task.sessions) },
                    courseColor = course?.let { Color(it.colorRes.toInt()) },
                )
            }
        }
        // ── 添加行（v0.6.1 ⑧）──
        // 原来是一个贴满整行、胶囊形的可点 Box，文字直接压在行首、
        // 与上方任务行缩进不一致。现在改成：极简下用 1dp 虚线感的
        // 上分隔（hairline 实线，极简没有虚线语义）+ 更紧的行内小钮；
        // 玻璃下维持浅底胶囊。
        if (minimal) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(1.dp)
                    .background(palette.hairline),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .then(
                    if (minimal) {
                        Modifier
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.surfaceContainerHigh.copy(alpha = 0.6f))
                    },
                )
                .clip(CircleShape)
                .clickable { onAddTaskForDate(date) }
                .padding(horizontal = 12.dp, vertical = if (minimal) 6.dp else 8.dp),
        ) {
            Text(
                "＋ 添加当日任务",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (minimal) palette.ink else scheme.primary,
            )
        }
    }
}

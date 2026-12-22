// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.qingdan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.data.util.todayLocalDate
import com.haooz.chedule.i18n.CommonStr
import com.haooz.chedule.i18n.HolidayStr
import com.haooz.chedule.i18n.SchedStr
import com.haooz.chedule.ui.components.sheetContentBottomInset
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheetTablet
import com.haooz.nexioui.blurbottomsheet.LocalSheetContentBackdrop
import com.haooz.nexioui.blurbottomsheet.LocalSheetTopBarMaterial
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.theme.NexioTheme
import kotlinx.datetime.isoDayNumber

/**
 * 课表里点考试占格弹出的考试详情面板。
 *
 * 内容只读 [QingdanExamBridge.ExamGridEntry] 快照（课程名、倒计时、日期时间、地点、
 * 备注）；底部的「复习任务 / 编辑 / 删除」由 androidApp 经
 * [QingdanExamBridge.examDetailActions] 注入——ui-shared 不碰考试数据层。
 *
 * @param show 是否显示（关闭时保留最后一次的 [exam] 走退场动画）
 * @param exam 当前选中的考试；null 时面板只显示上次的快照
 */
@Composable
fun ExamDetailSheet(
    show: Boolean,
    exam: QingdanExamBridge.ExamGridEntry?,
    isTablet: Boolean,
    onDismiss: () -> Unit,
    actions: (@Composable (QingdanExamBridge.ExamGridEntry, dismissSheet: () -> Unit) -> Unit)? =
        QingdanExamBridge.examDetailActions,
) {
    // 退场动画期间 exam 可能已被上层清空：留住最后一份快照，内容不闪空
    var lastExam by remember { mutableStateOf(exam) }
    if (exam != null && exam != lastExam) lastExam = exam
    val shown = exam ?: lastExam

    val startAction: @Composable () -> Unit = {
        val material = LocalSheetTopBarMaterial.current
        IconButton(
            onClick = onDismiss,
            backdrop = LocalSheetContentBackdrop.current!!,
            icon = NexioIcons.Normal.Close,
            contentDescription = CommonStr.close(),
            modifier = Modifier.padding(start = if (isTablet) 16.dp else 18.dp),
            iconSize = 24.dp,
            backdropAlpha = material.backdropAlpha,
            shadowAlpha = material.shadowAlpha,
        )
    }
    val content: @Composable () -> Unit = {
        ExamDetailContent(entry = shown, isTablet = isTablet, onDismiss = onDismiss, actions = actions)
    }
    if (isTablet) {
        BlurBottomSheetTablet(
            show = show,
            title = SchedStr.examDetails(),
            dimBackground = true,
            isBottomAligned = true,
            onDismissRequest = onDismiss,
            startAction = startAction,
            content = content,
        )
    } else {
        BlurBottomSheet(
            show = show,
            title = SchedStr.examDetails(),
            dimBackground = true,
            onDismissRequest = onDismiss,
            startAction = startAction,
            content = content,
        )
    }
}

@Composable
private fun ExamDetailContent(
    entry: QingdanExamBridge.ExamGridEntry?,
    isTablet: Boolean,
    onDismiss: () -> Unit,
    actions: (@Composable (QingdanExamBridge.ExamGridEntry, dismissSheet: () -> Unit) -> Unit)?,
) {
    val today = remember { todayLocalDate() }
    val scheme = NexioTheme.colorScheme
    // 等宽数字（tabular）：倒计时位数变化时宽度不跳
    val numberStyle = remember { TextStyle(fontFeatureSettings = "tnum") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .sheetContentBottomInset(isTablet)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(modifier = Modifier.height(if (isTablet) 56.dp else 58.dp))
        val exam = entry ?: return@Column
        val daysLeft = exam.date.toEpochDays() - today.toEpochDays()

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = exam.course,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = 2,
            )
            Text(
                text = buildString {
                    append(exam.date.toString())
                    append(" ")
                    append(HolidayStr.weekdays[exam.date.dayOfWeek.isoDayNumber - 1]())
                    if (exam.startTime.isNotBlank()) {
                        append(" ")
                        append(exam.startTime)
                        if (exam.endTime.isNotBlank()) {
                            append("-")
                            append(exam.endTime)
                        }
                    }
                },
                fontSize = 13.sp,
                color = scheme.onSurfaceVariant,
            )
        }

        // ── 倒计时大数字 ──
        Row(verticalAlignment = Alignment.Bottom) {
            when {
                daysLeft < 0 -> Text(
                    text = SchedStr.examDone(),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                )
                daysLeft == 0 -> Text(
                    text = SchedStr.examToday(),
                    fontSize = 44.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.error,
                    style = numberStyle,
                )
                else -> {
                    Text(
                        text = daysLeft.toString(),
                        fontSize = 56.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (daysLeft <= 7) scheme.error else scheme.primary,
                        style = numberStyle,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = SchedStr.examDayUnit(),
                        fontSize = 14.sp,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (exam.location.isNotBlank()) {
                ExamInfoRow(label = "地点", value = exam.location)
            }
            if (exam.seat.isNotBlank()) {
                ExamInfoRow(label = "座位", value = exam.seat)
            }
            if (exam.note.isNotBlank()) {
                ExamInfoRow(label = "备注", value = exam.note)
            }
        }

        // 三个底部动作（复习任务 / 编辑 / 删除）由宿主注入；考试页自己也传一份
        actions?.invoke(exam, onDismiss)
        Spacer(modifier = Modifier.height(4.dp))
    }
}

/** 一行「标签 + 值」。 */
@Composable
private fun ExamInfoRow(label: String, value: String) {
    val scheme = NexioTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.width(44.dp),
        )
        Text(
            text = value,
            fontSize = 13.sp,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

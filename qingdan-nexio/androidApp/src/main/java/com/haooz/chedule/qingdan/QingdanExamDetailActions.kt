// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.qingdan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.haooz.chedule.data.platform.showToast
import com.haooz.chedule.ui.qingdan.QingdanExamBridge

/**
 * 课表里点考试占格 → 详情面板底部的三个动作（复习任务 / 编辑 / 删除）。
 *
 * 经 [QingdanExamBridge.examDetailActions] 槽位注入：ui-shared 的详情面板只管显示，
 * 落库和编辑表单都在这里，用宿主那同一份 [QingdanRepo]。
 */
@Composable
fun QingdanExamDetailActions(
    repo: QingdanRepo,
    entry: QingdanExamBridge.ExamGridEntry,
    dismissSheet: () -> Unit,
) {
    val context = LocalContext.current
    val exams by repo.exams.collectAsState()
    var editing by remember(entry.id) { mutableStateOf<QdExam?>(null) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ExamActionPill("复习任务", primary = true) {
            val exam = exams.firstOrNull { it.id == entry.id }
            if (exam == null) {
                showToast("考试不存在")
            } else {
                repo.addExamReviewTask(exam)
                dismissSheet()
                showToast("已生成复习任务")
            }
        }
        ExamActionPill("编辑", primary = false) {
            val exam = exams.firstOrNull { it.id == entry.id }
            if (exam == null) {
                showToast("考试不存在")
            } else {
                editing = exam
            }
        }
        ExamActionPill("删除", primary = false) {
            val exam = exams.firstOrNull { it.id == entry.id }
            if (exam == null) {
                showToast("考试不存在")
            } else {
                repo.deleteExam(exam)
                QdExamImportSettings.push(context)
                dismissSheet()
                showToast("已删除")
            }
        }
    }

    editing?.let { exam ->
        ExamAddDialog(
            initial = exam,
            onDismiss = { editing = null },
            onConfirm = { course, date, start, end, loc, seat, note ->
                repo.updateExam(
                    exam.copy(
                        course = course,
                        date = date,
                        startTime = start,
                        endTime = end,
                        location = loc,
                        seat = seat,
                        note = note,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                QdExamImportSettings.push(context)
                editing = null
                dismissSheet()
            },
        )
    }
}

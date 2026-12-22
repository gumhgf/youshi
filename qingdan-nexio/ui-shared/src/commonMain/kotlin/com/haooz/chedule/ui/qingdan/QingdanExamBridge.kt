// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.qingdan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.datetime.LocalDate

/**
 * 考试 → 课表占格的跨模块桥（0.8.x 派活清单 §四）。
 *
 * 为什么需要它：考试数据在 `androidApp` 的清单数据层（`QdExam` 在 `QdExamGrid` /
 * `QingdanData` 里），课表渲染在 `ui-shared`（`MainScheduleScreen` / `DayColumn`）。
 * ui-shared 不能依赖 androidApp，所以用「宿主把当前应占格的考试快照写进来」这个
 * 既有桥模式（与 [QingdanMenuBridge] 同款：清单页签内容维护、宿主读）。
 *
 * 写入方：考试页 / 课表页在考试集或导入开关变化时调用 [update]。
 * 读取方：课表合成时读 [exams]。
 */
object QingdanExamBridge {

    /**
     * 当前应占格的考试（已按「每门考试导入开关 + 全部导入总开关」过滤过）。
     *
     * 注意：这是**已过滤**的集合——只有 importSchedule 打开且总开关开启的考试才会在这里。
     */
    var exams: List<ExamGridEntry> by mutableStateOf(emptyList())

    /** 更新快照（宿主调用）。 */
    fun update(entries: List<ExamGridEntry>) {
        exams = entries
    }

    /**
     * 其他 App 分享进来的待导入文本（0.8.x 派活清单 §四 第 4 条）。
     *
     * 宿主（MainActivity）收到 ACTION_SEND 的 EXTRA_TEXT 后写这里并跳考试页；
     * 考试页组合时读一次、预填进 AI 导入框后清空（防重复消费）。
     */
    var pendingImportText: String? by mutableStateOf(null)

    /**
     * 课表格上的一场考试。
     *
     * @param id 考试 id
     * @param course 课程名（卡片标题）
     * @param date 考试日期（用于算周次 + 星期）
     * @param startTime / endTime "HH:mm"
     * @param location / seat 显示在卡片上
     * @param note 备注（只读快照，详情面板展示用）
     */
    data class ExamGridEntry(
        val id: String,
        val course: String,
        val date: LocalDate,
        val startTime: String,
        val endTime: String,
        val location: String,
        val seat: String,
        val note: String = "",
    )

    /**
     * 考试详情面板的底部动作槽（宿主注入）。
     *
     * ui-shared 的详情面板只显示快照、不碰数据层；「复习任务 / 编辑 / 删除」三个动作
     * 的实际落库和编辑表单都在 androidApp，用宿主注入的 composable 完成
     * （与 [QingdanMenuBridge.courseSessionContent] 同款槽位）。
     * 第二个参数是「关掉当前详情面板」，未注入时面板只读、不画按钮。
     */
    var examDetailActions: (@Composable (ExamGridEntry, dismissSheet: () -> Unit) -> Unit)? by mutableStateOf(null)
}

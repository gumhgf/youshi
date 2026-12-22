// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.qingdan

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.window.Dialog
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.miuix.Text
import java.time.LocalDate

/**
 * 「考试」页（0.8.x 派活清单 §四）：考试的大本营。
 *
 * - 列表按日期排、显示**倒计时天数**；
 * - 每场考试标**来源**（教务同步 / 手动添加 / AI 添加）；
 * - 顶部三个动作：手动添加、AI 添加（复制提示词 → 粘贴 JSON 导入）、导入课表开关；
 * - 每门考试一个「导入课表」开关（默认关），打开后课表占格；关闭只影响格子、条目还在。
 */
@Composable
fun QingdanExamPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val exams by repo.exams.collectAsState()
    val today = remember { LocalDate.now() }
    var showAdd by remember { mutableStateOf(false) }
    // 编辑：非空时复用同一个表单对话框（回填字段、保存走 updateExam）
    var editingExam by remember { mutableStateOf<QdExam?>(null) }
    var showAi by remember { mutableStateOf(false) }
    // 教务同步的「合并确认」（规格 §四 第 5 条：同名同日期提示合并、不出两条）
    var mergeConflicts by remember { mutableStateOf<List<ExamEduMerge.Conflict>>(emptyList()) }
    // 同步结果提示（一行小字，读不到缓存/全部跳过时也要有反馈）
    var syncHint by remember { mutableStateOf<String?>(null) }
    // 分享进来的文本（预填 AI 导入框）
    var prefillImport by remember { mutableStateOf<String?>(null) }

    // 其他 App 分享文本进来（规格 §四 第 4 条）：预填 AI 导入框、直接打开弹窗。
    LaunchedEffect(Unit) {
        val shared = com.haooz.chedule.ui.qingdan.QingdanExamBridge.pendingImportText
        if (!shared.isNullOrBlank()) {
            com.haooz.chedule.ui.qingdan.QingdanExamBridge.pendingImportText = null
            prefillImport = shared
            showAi = true
        }
    }

    // 进考试页时按当前考试集重排提醒（考试被增删改后闹钟跟着变）
    LaunchedEffect(exams) {
        QdExamReminderScheduler.rescheduleAllFromDb(context)
    }

    DocumentPageScaffold(title = "考试", onBack = onBack) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── 操作区：手动添加 / AI 添加 ──────────────────────────
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ExamActionPill("手动添加", primary = true) { showAdd = true }
                ExamActionPill("AI 添加", primary = false) { showAi = true }
                ExamActionPill("从教务同步", primary = false) {
                    // 只读教务页留下的缓存，不重新抓网
                    val candidates = eduCachedExamRows(context).mapNotNull { (t, p, sec) ->
                        ExamEduParse.parse(t, p, sec)
                    }
                    if (candidates.isEmpty()) {
                        syncHint = "没读到教务考试缓存，请先到「考试信息」页点「读取考试信息」"
                        return@ExamActionPill
                    }
                    val result = ExamEduMerge.classify(candidates, exams)
                    mergeConflicts = result.conflicts
                    // 新增的直接落库（来源 edu）
                    result.fresh.forEach { c ->
                        repo.addExam(
                            c.course, c.date, c.startTime, c.endTime,
                            c.location, c.seat, "", QdExamSource.EDU,
                        )
                    }
                    syncHint = buildString {
                        append("新增 ${result.fresh.size} 条")
                        if (result.conflicts.isNotEmpty()) {
                            append("，${result.conflicts.size} 条同名待合并")
                        }
                    }
                }
            }

            syncHint?.let { hint ->
                Text(
                    text = hint,
                    fontSize = 12.sp,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ── 考试列表 ────────────────────────────────────────────
            if (exams.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("还没有考试", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = NexioTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "可以手动添加，也可以把通知丢给任意 AI 让它按提示词整理成 JSON 再贴回来。",
                            fontSize = 12.sp,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                SmallTitle("全部考试")
                exams.forEach { exam ->
                    ExamCard(
                        exam = exam,
                        daysLeft = exam.daysLeft(today),
                        onToggleImport = { on ->
                            repo.setExamImportSchedule(exam, on)
                            // 课表占格立即跟随（io() 里也会 push，这里保证本帧就同步）
                            QdExamImportSettings.push(context)
                        },
                        onDelete = { repo.deleteExam(exam) },
                        // 一键生成复习任务进清单（默认提前 7 天，标题带课程名）
                        onAddReview = { repo.addExamReviewTask(exam) },
                        onEdit = { editingExam = exam },
                    )
                }
            }

            // ── 导入课表（总开关；每门考试自己还有各一个开关）──────────
            SmallTitle("导入课表")
            var importAll by remember { mutableStateOf(QdExamImportSettings.allImportEnabled) }
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                com.haooz.nexioui.switchpreference.SwitchPreference(
                    title = "全部导入课表",
                    summary = "关掉后课表一格都不占（每门考试的开关保留，重开即恢复）",
                    checked = importAll,
                    onCheckedChange = { on ->
                        importAll = on
                        QdExamImportSettings.setAllImportEnabled(context, on)
                    },
                )
            }

            // ── 提醒（四档默认开，每档可关）──────────────────────────
            SmallTitle("考试提醒")
            var remindOn by remember { mutableStateOf(QdExamReminderSettings.enabled) }
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                Column {
                    com.haooz.nexioui.switchpreference.SwitchPreference(
                        title = "考试提醒",
                        summary = "提前 7 天 / 3 天 / 1 天 / 当天早上各提醒一次",
                        checked = remindOn,
                        onCheckedChange = { on ->
                            remindOn = on
                            QdExamReminderSettings.setEnabled(context, on)
                        },
                    )
                    if (remindOn) {
                        QdExamReminder.all.forEach { (slot, label, desc) ->
                            var on by remember(slot) { mutableStateOf(QdExamReminderSettings.isSlotEnabled(slot)) }
                            com.haooz.nexioui.switchpreference.SwitchPreference(
                                title = label,
                                summary = desc,
                                checked = on,
                                onCheckedChange = { v ->
                                    on = v
                                    QdExamReminderSettings.setSlotEnabled(context, slot, v)
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showAdd || editingExam != null) {
        val editing = editingExam
        ExamAddDialog(
            initial = editing,
            onDismiss = {
                showAdd = false
                editingExam = null
            },
            onConfirm = { course, date, start, end, loc, seat, note ->
                if (editing != null) {
                    // 编辑：只改表单字段；来源 / 课表占格开关 / 创建时间保持原样
                    repo.updateExam(
                        editing.copy(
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
                    // 改了时间/地点后课表占格立即跟着变（桥里是快照）
                    QdExamImportSettings.push(context)
                } else {
                    repo.addExam(course, date, start, end, loc, seat, note, QdExamSource.MANUAL)
                }
                showAdd = false
                editingExam = null
            },
        )
    }
    if (mergeConflicts.isNotEmpty()) {
        ExamMergeDialog(
            conflicts = mergeConflicts,
            onDismiss = { mergeConflicts = emptyList() },
            onMerge = { conflict ->
                val c = conflict.candidate
                repo.updateExam(
                    conflict.existing.copy(
                        startTime = c.startTime.ifBlank { conflict.existing.startTime },
                        endTime = c.endTime.ifBlank { conflict.existing.endTime },
                        location = c.location.ifBlank { conflict.existing.location },
                        seat = c.seat.ifBlank { conflict.existing.seat },
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                mergeConflicts = mergeConflicts.filter { it.existing.id != conflict.existing.id }
            },
            onSkip = { conflict ->
                mergeConflicts = mergeConflicts.filter { it.existing.id != conflict.existing.id }
            },
        )
    }
    if (showAi) {
        ExamAiImportDialog(
            initialText = prefillImport,
            onDismiss = {
                showAi = false
                prefillImport = null
            },
            onImport = { items ->
                items.forEach { item ->
                    // 只有日期有效的条目才导入（无效的在预览里已标红）
                    val date = item.date ?: return@forEach
                    // 同课程同日期判重复 → 默认跳过
                    if (repo.findExam(item.course, date) == null) {
                        repo.addExam(
                            item.course, date, item.start, item.end,
                            item.location, item.seat, item.note, QdExamSource.AI,
                        )
                    }
                }
                showAi = false
            },
        )
    }
}

/**
 * 教务同步合并确认（规格 §四 第 5 条）：同名同日期的考试逐条问「合并」还是「跳过」。
 *
 * 合并 = 用教务的值覆盖时间/地点/座位（空值不覆盖），**来源保持原样**（用户可能手动改过）。
 */
@Composable
private fun ExamMergeDialog(
    conflicts: List<ExamEduMerge.Conflict>,
    onDismiss: () -> Unit,
    onMerge: (ExamEduMerge.Conflict) -> Unit,
    onSkip: (ExamEduMerge.Conflict) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surface)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "教务同步到 ${conflicts.size} 条同名考试",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Text(
                "库里已有同名同日期的考试，不会重复添加——勾选要合并的条目即可用教务时间/地点覆盖。",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
            )
            conflicts.forEach { conflict ->
                val c = conflict.candidate
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(c.course, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                        Text(
                            "教务：${c.date} ${c.startTime}${if (c.endTime.isNotBlank()) "-${c.endTime}" else ""}" +
                                if (c.location.isNotBlank()) " · ${c.location}" else "",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariant,
                        )
                        Text(
                            "库里：${conflict.existing.startTime.ifBlank { "—" }}" +
                                if (conflict.existing.location.isNotBlank()) " · ${conflict.existing.location}" else "",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExamActionPill("合并", primary = true) { onMerge(conflict) }
                            ExamActionPill("跳过", primary = false) { onSkip(conflict) }
                        }
                    }
                }
            }
            ExamActionPill("全部关闭", primary = false) { onDismiss() }
        }
    }
}

/** 小胶囊动作按钮。 */
@Composable
internal fun ExamActionPill(text: String, primary: Boolean, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = if (primary) scheme.onPrimary else scheme.onSurface,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (primary) scheme.primary else scheme.surfaceContainerHigh)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

/** 一场考试卡片：课程/日期/倒计时/地点座位/来源/导入课表开关。 */
@Composable
private fun ExamCard(
    exam: QdExam,
    daysLeft: Int,
    onToggleImport: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onAddReview: () -> Unit,
    onEdit: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    exam.course,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = when {
                        daysLeft < 0 -> "已考"
                        daysLeft == 0 -> "今天"
                        else -> "$daysLeft 天后"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (daysLeft in 0..7) scheme.error else scheme.primary,
                )
            }
            Text(
                text = buildString {
                    append(exam.date.toString())
                    if (exam.startTime.isNotBlank()) {
                        append(" ")
                        append(exam.startTime)
                        if (exam.endTime.isNotBlank()) {
                            append("-")
                            append(exam.endTime)
                        }
                    }
                    if (exam.location.isNotBlank()) {
                        append(" · ")
                        append(exam.location)
                    }
                    if (exam.seat.isNotBlank()) {
                        append(" · 座位 ")
                        append(exam.seat)
                    }
                },
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
            )
            if (exam.note.isNotBlank()) {
                Text(exam.note, fontSize = 11.sp, color = scheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = QdExamSource.label(exam.source),
                    fontSize = 11.sp,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "复习任务",
                    fontSize = 12.sp,
                    color = scheme.primary,
                    modifier = Modifier
                        .clickable { onAddReview() }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "编辑",
                    fontSize = 12.sp,
                    color = scheme.primary,
                    modifier = Modifier
                        .clickable { onEdit() }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (exam.importSchedule) "课表已占格" else "导入课表",
                    fontSize = 12.sp,
                    color = if (exam.importSchedule) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable { onToggleImport(!exam.importSchedule) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "删除",
                    fontSize = 12.sp,
                    color = scheme.error,
                    modifier = Modifier
                        .clickable { onDelete() }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** 手动添加考试对话框。 */
@Composable
internal fun ExamAddDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, LocalDate, String, String, String, String, String) -> Unit,
    initial: QdExam? = null,
) {
    val scheme = NexioTheme.colorScheme
    // key 用考试 id：从「添加」切到「编辑」时字段要重新回填
    val initialKey = initial?.id
    var course by remember(initialKey) { mutableStateOf(initial?.course.orEmpty()) }
    var dateText by remember(initialKey) { mutableStateOf(initial?.date?.toString().orEmpty()) }
    var start by remember(initialKey) { mutableStateOf(initial?.startTime.orEmpty()) }
    var end by remember(initialKey) { mutableStateOf(initial?.endTime.orEmpty()) }
    var location by remember(initialKey) { mutableStateOf(initial?.location.orEmpty()) }
    var seat by remember(initialKey) { mutableStateOf(initial?.seat.orEmpty()) }
    var note by remember(initialKey) { mutableStateOf(initial?.note.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surface)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (initial != null) "编辑考试" else "添加考试",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            ExamField("课程名", course) { course = it }
            ExamField("日期（2027-01-07）", dateText) { dateText = it }
            ExamField("开始时间（09:00）", start) { start = it }
            ExamField("结束时间（11:00）", end) { end = it }
            ExamField("地点", location) { location = it }
            ExamField("座位号", seat) { seat = it }
            ExamField("备注", note) { note = it }
            error?.let { Text(it, fontSize = 12.sp, color = scheme.error) }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ExamActionPill("取消", primary = false) { onDismiss() }
                ExamActionPill("保存", primary = true) {
                    val d = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
                    if (course.isBlank()) error = "课程名不能为空"
                    else if (d == null) error = "日期格式不对，应为 2027-01-07"
                    else onConfirm(course.trim(), d, start.trim(), end.trim(), location.trim(), seat.trim(), note.trim())
                }
            }
        }
    }
}

@Composable
private fun ExamField(label: String, value: String, onChange: (String) -> Unit) {
    val scheme = NexioTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, fontSize = 11.sp, color = scheme.onSurfaceVariant)
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = scheme.onSurface),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.surfaceContainerHigh)
                .padding(horizontal = 10.dp, vertical = 9.dp),
        )
    }
}

/** AI 添加：复制固定提示词 → 粘贴 JSON → 预览（标红可改可删）→ 导入。 */
@Composable
private fun ExamAiImportDialog(
    initialText: String? = null,
    onDismiss: () -> Unit,
    onImport: (List<ExamJsonItem>) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    // 分享进来的文本直接预填（用户不用再粘贴）
    var pasted by remember { mutableStateOf(initialText.orEmpty()) }
    var parsed by remember { mutableStateOf<List<ExamJsonItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    // 正在编辑的条目下标（null = 没在编辑）
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surface)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("AI 添加考试", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            Text(
                "点下面按钮复制提示词，连同考试通知一起发给任意 AI，再把 AI 返回的 JSON 贴进来。",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
            )
            ExamActionPill("复制提示词", primary = false) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("exam-prompt", ExamAiPrompt.TEXT))
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("粘贴 AI 返回的 JSON", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                androidx.compose.foundation.text.BasicTextField(
                    value = pasted,
                    onValueChange = { pasted = it },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = scheme.onSurface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(scheme.surfaceContainerHigh)
                        .padding(10.dp),
                )
            }
            ExamActionPill("解析预览", primary = false) {
                val (items, err) = ExamJsonParser.parse(pasted)
                parsed = items
                error = err
            }
            error?.let { Text(it, fontSize = 12.sp, color = scheme.error) }
            parsed?.let { items ->
                SmallTitle("预览（共 ${items.size} 条，标红的需修正，可改可删）")
                items.forEachIndexed { index, item ->
                    val bad = item.problem.isNotBlank()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = buildString {
                                append(item.course.ifBlank { "（缺课程名）" })
                                append(" · ")
                                append(item.date?.toString() ?: "（日期无效）")
                                if (item.problem.isNotBlank()) append("  ⚠ ${item.problem}")
                            },
                            fontSize = 12.sp,
                            color = if (bad) scheme.error else scheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        // 编辑：逐条改字段（改完重算问题，可把标红的改好）
                        Text(
                            text = "改",
                            fontSize = 12.sp,
                            color = scheme.primary,
                            modifier = Modifier
                                .clickable { editingIndex = index }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                        // 删除：不要这条
                        Text(
                            text = "删",
                            fontSize = 12.sp,
                            color = scheme.error,
                            modifier = Modifier
                                .clickable {
                                    parsed = items.toMutableList().also { it.removeAt(index) }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                }
                if (items.any { it.problem.isBlank() }) {
                    ExamActionPill("导入有效条目", primary = true) {
                        onImport(items.filter { it.problem.isBlank() && it.date != null })
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            ExamActionPill("取消", primary = false) { onDismiss() }
        }
    }

    // 逐条编辑（规格：标红条目可改）。改完重算问题，改对了就不红。
    val editing = editingIndex?.let { idx -> parsed?.getOrNull(idx) }
    if (editing != null && editingIndex != null) {
        ExamItemEditDialog(
            item = editing,
            onDismiss = { editingIndex = null },
            onSave = { updated ->
                parsed = parsed?.toMutableList()?.also { list ->
                    if (editingIndex!! in list.indices) list[editingIndex!!] = updated
                }
                editingIndex = null
            },
        )
    }
}

/** 单条条目的编辑弹窗（规格 §四 第 4 条「可改」）。 */
@Composable
private fun ExamItemEditDialog(
    item: ExamJsonItem,
    onDismiss: () -> Unit,
    onSave: (ExamJsonItem) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    var course by remember { mutableStateOf(item.course) }
    var dateText by remember { mutableStateOf(item.date?.toString().orEmpty()) }
    var start by remember { mutableStateOf(item.start) }
    var end by remember { mutableStateOf(item.end) }
    var location by remember { mutableStateOf(item.location) }
    var seat by remember { mutableStateOf(item.seat) }
    var note by remember { mutableStateOf(item.note) }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surface)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("修改考试条目", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            ExamField("课程名", course) { course = it }
            ExamField("日期（2027-01-07）", dateText) { dateText = it }
            ExamField("开始时间（09:00）", start) { start = it }
            ExamField("结束时间（11:00）", end) { end = it }
            ExamField("地点", location) { location = it }
            ExamField("座位号", seat) { seat = it }
            ExamField("备注", note) { note = it }
            error?.let { Text(it, fontSize = 12.sp, color = scheme.error) }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ExamActionPill("取消", primary = false) { onDismiss() }
                ExamActionPill("保存", primary = true) {
                    val date = if (dateText.isBlank()) null else runCatching {
                        LocalDate.parse(dateText.trim())
                    }.getOrNull()
                    if (dateText.isNotBlank() && date == null) {
                        error = "日期格式不对，应为 2027-01-07"
                        return@ExamActionPill
                    }
                    onSave(
                        item.copy(
                            course = course.trim(),
                            date = date,
                            start = start.trim(),
                            end = end.trim(),
                            location = location.trim(),
                            seat = seat.trim(),
                            note = note.trim(),
                            problem = computeProblem(course.trim(), date),
                        ),
                    )
                }
            }
        }
    }
}

/** AI 提示词（派活清单给的固定全文）。 */
object ExamAiPrompt {
    const val TEXT = "你是考试信息提取器。只输出一个 JSON 数组，不要解释、不要代码块标记。" +
        "每门考试一个对象，字段：course 课程名、date 日期格式 2027-01-07、start 开始时间格式 09:00、" +
        "end 结束时间、location 地点、seat 座位号、note 备注。" +
        "通知里没写明的字段填 null，不要编造。日期不明确时保留原文放进 note。"
}

/** AI 返回的考试条目。 */
data class ExamJsonItem(
    val course: String,
    val date: LocalDate?,
    val start: String,
    val end: String,
    val location: String,
    val seat: String,
    val note: String,
    /** 非空 = 有问题（标红显示）；空 = 可用。 */
    val problem: String = "",
)

/** 预填条目在用户改完后重新算「问题」（有问题才标红）。 */
private fun computeProblem(course: String, date: LocalDate?): String = buildList {
    if (course.isBlank()) add("缺课程名")
    if (date == null) add("日期无效")
}.joinToString("；")

/** AI JSON 解析（剥代码块标记、逐字段兜错、标红问题条目）。 */
object ExamJsonParser {

    /**
     * @return (条目列表, 错误信息)。解析失败时 items 为 null、err 给具体原因。
     */
    fun parse(raw: String): Pair<List<ExamJsonItem>?, String?> {
        val cleaned = raw.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```").trim()
        if (cleaned.isEmpty()) return null to "没有内容可解析"
        val arr = runCatching { org.json.JSONArray(cleaned) }.getOrNull()
            ?: return null to "JSON 格式不对（应为数组）"
        if (arr.length() == 0) return emptyList<ExamJsonItem>() to "数组是空的"
        val out = mutableListOf<ExamJsonItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val course = o.optString("course").trim()
            val dateRaw = o.optString("date").trim()
            val date = runCatching { LocalDate.parse(dateRaw) }.getOrNull()
            val problem = buildList {
                if (course.isBlank()) add("缺课程名")
                if (dateRaw.isBlank() || date == null) add("日期无效")
            }.joinToString("；")
            out += ExamJsonItem(
                course = course,
                date = date,
                start = o.optString("start").takeUnless { it == "null" }.orEmpty(),
                end = o.optString("end").takeUnless { it == "null" }.orEmpty(),
                location = o.optString("location").takeUnless { it == "null" }.orEmpty(),
                seat = o.optString("seat").takeUnless { it == "null" }.orEmpty(),
                note = o.optString("note").takeUnless { it == "null" }.orEmpty(),
                problem = problem,
            )
        }
        return out to null
    }
}
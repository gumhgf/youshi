// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.qingdan

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Months
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.dropdown.DropdownDefaults
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.DropdownMaskMode
import com.haooz.nexioui.dropdown.DropdownPanelDragSelectState
import com.haooz.nexioui.dropdown.OverlayDropdownPopup
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.PageEmptyState
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.chedule.ui.qingdan.ExamDetailSheet
import com.haooz.chedule.ui.qingdan.QingdanExamBridge
import com.haooz.chedule.ui.utils.AppStyleSettings
import com.haooz.chedule.data.util.localDateFromEpochDays
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 「考试」页（0.8.x 派活清单 §四）：考试的大本营。
 *
 * - 最近一场做英雄卡（倒计时大数字在右侧），其余按倒计时升序，已考沉底置灰；
 * - 整卡点击就地弹考试详情面板（复习任务 / 编辑 / 删除都在面板里）；
 * - 卡片右侧小图标 = 这门考试的课表占格开关，三点菜单 = 编辑 / 删除；
 * - 顶部三个动作：手动添加、AI 添加（复制提示词 → 粘贴 JSON 导入）、从教务同步。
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
    // 整卡点击 → 就地弹考试详情面板（与课表占格弹的是同一块）
    var detailExam by remember { mutableStateOf<QdExam?>(null) }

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

    DocumentPageScaffold(title = "考试", onBack = onBack) { scrollBehavior, liquidGlassBackdrop ->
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
            // 未来按倒计时升序（最近一场置顶做英雄卡）；已考沉底并置灰
            val upcoming = remember(exams) {
                exams.filter { it.daysLeft(today) >= 0 }.sortedBy { it.daysLeft(today) }
            }
            val past = remember(exams) {
                exams.filter { it.daysLeft(today) < 0 }.sortedByDescending { it.date }
            }
            if (exams.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                    PageEmptyState(
                        icon = NexioIcons.Months,
                        title = "还没有考试",
                        summary = "手动添加、AI 添加或从教务同步后，考试会显示在这里",
                    )
                }
            } else {
                upcoming.firstOrNull()?.let { hero ->
                    ExamHeroCard(
                        backdrop = liquidGlassBackdrop,
                        exam = hero,
                        daysLeft = hero.daysLeft(today),
                        onClick = { detailExam = hero },
                        onToggleImport = { on ->
                            repo.setExamImportSchedule(hero, on)
                            QdExamImportSettings.push(context)
                        },
                        onEdit = { editingExam = hero },
                        onDelete = {
                            repo.deleteExam(hero)
                            QdExamImportSettings.push(context)
                        },
                    )
                }
                if (upcoming.size > 1) {
                    SmallTitle("接下来的考试")
                    upcoming.drop(1).forEach { exam ->
                        ExamCard(
                            backdrop = liquidGlassBackdrop,
                            exam = exam,
                            daysLeft = exam.daysLeft(today),
                            onClick = { detailExam = exam },
                            onToggleImport = { on ->
                                repo.setExamImportSchedule(exam, on)
                                // 课表占格立即跟随（io() 里也会 push，这里保证本帧就同步）
                                QdExamImportSettings.push(context)
                            },
                            onEdit = { editingExam = exam },
                            onDelete = {
                                repo.deleteExam(exam)
                                QdExamImportSettings.push(context)
                            },
                        )
                    }
                }
                if (past.isNotEmpty()) {
                    SmallTitle("已考")
                    past.forEach { exam ->
                        ExamCard(
                            backdrop = liquidGlassBackdrop,
                            exam = exam,
                            daysLeft = exam.daysLeft(today),
                            onClick = { detailExam = exam },
                            onToggleImport = { on ->
                                repo.setExamImportSchedule(exam, on)
                                QdExamImportSettings.push(context)
                            },
                            onEdit = { editingExam = exam },
                            onDelete = {
                                repo.deleteExam(exam)
                                QdExamImportSettings.push(context)
                            },
                        )
                    }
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

            // 整卡点击 → 就地弹考试详情面板（与课表占格弹的是同一块）。
            // 面板始终留在组合里、只切 show，关闭时才走得了退场动画。
            val detailEntry = detailExam?.toGridEntry()
            ExamDetailSheet(
                show = detailEntry != null,
                exam = detailEntry,
                isTablet = com.haooz.nexioui.window.isTabletWidth(),
                onDismiss = { detailExam = null },
                actions = { entry, dismiss ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExamActionPill("复习任务", primary = true) {
                            exams.firstOrNull { it.id == entry.id }?.let { repo.addExamReviewTask(it) }
                            dismiss()
                            detailExam = null
                        }
                        ExamActionPill("编辑", primary = false) {
                            val real = exams.firstOrNull { it.id == entry.id }
                            dismiss()
                            detailExam = null
                            editingExam = real
                        }
                        ExamActionPill("删除", primary = false) {
                            exams.firstOrNull { it.id == entry.id }?.let { repo.deleteExam(it) }
                            QdExamImportSettings.push(context)
                            dismiss()
                            detailExam = null
                        }
                    }
                },
            )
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

/** 一场考试卡片：整卡点击看详情；倒计时大数字在右侧；导入课表是右侧小图标开关；编辑/删除收进三点菜单。 */
@Composable
private fun ExamCard(
    backdrop: GlassBackdrop?,
    exam: QdExam,
    daysLeft: Int,
    onClick: () -> Unit,
    onToggleImport: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val done = daysLeft < 0
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(
            color = when {
                qdMinimal() -> scheme.surface
                done -> scheme.surfaceContainer.copy(alpha = 0.55f)
                else -> scheme.surfaceContainer
            },
            contentColor = if (done) scheme.onSurfaceVariantSummary else scheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        exam.course,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (done) scheme.onSurfaceVariantSummary else scheme.onSurface,
                        maxLines = 2,
                    )
                    Text(
                        examMetaLine(exam),
                        fontSize = 12.sp,
                        color = if (done) scheme.onSurfaceVariantSummary else scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                ExamCountdownNumber(daysLeft, numberSize = 26.sp)
                Spacer(Modifier.width(2.dp))
                ExamImportToggle(importOn = exam.importSchedule, onToggle = onToggleImport)
                ExamMoreButton(backdrop = backdrop, onEdit = onEdit, onDelete = onDelete)
            }
            if (exam.note.isNotBlank()) {
                Text(
                    exam.note,
                    fontSize = 11.sp,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 10.dp),
                )
            }
        }
    }
}

/** 最近一场考试的英雄卡：课程/日期时间在左，倒计时大数字在右。 */
@Composable
private fun ExamHeroCard(
    backdrop: GlassBackdrop?,
    exam: QdExam,
    daysLeft: Int,
    onClick: () -> Unit,
    onToggleImport: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val minimal = qdMinimal()
    val shape = RoundedCornerShape(if (minimal) qdMinimalCorner() else 14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (minimal) scheme.surface else scheme.surfaceContainerHigh)
            .then(if (minimal) Modifier.border(1.dp, scheme.outline, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("最近考试", fontSize = 12.sp, color = scheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    exam.course,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 2,
                )
                Text(
                    examMetaLine(exam),
                    fontSize = 13.sp,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(10.dp))
            ExamCountdownNumber(daysLeft, numberSize = 44.sp)
            Spacer(Modifier.width(2.dp))
            ExamImportToggle(importOn = exam.importSchedule, onToggle = onToggleImport)
            ExamMoreButton(backdrop = backdrop, onEdit = onEdit, onDelete = onDelete)
        }
        if (exam.note.isNotBlank()) {
            Text(
                exam.note,
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 10.dp),
            )
        }
    }
}

/** 日期 + 时间 + 地点座位 的一行摘要。 */
private fun examMetaLine(exam: QdExam): String = buildString {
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
}

/** 倒计时大数字（等宽数字，卡片右侧）。 */
@Composable
private fun ExamCountdownNumber(daysLeft: Int, numberSize: androidx.compose.ui.unit.TextUnit) {
    val scheme = NexioTheme.colorScheme
    val numberStyle = remember { TextStyle(fontFeatureSettings = "tnum") }
    when {
        daysLeft < 0 -> Text(
            text = "已考",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant,
        )
        daysLeft == 0 -> Text(
            text = "今天",
            fontSize = numberSize,
            fontWeight = FontWeight.SemiBold,
            color = scheme.error,
        )
        else -> Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = daysLeft.toString(),
                fontSize = numberSize,
                fontWeight = FontWeight.SemiBold,
                color = if (daysLeft <= 7) scheme.error else scheme.primary,
                style = numberStyle,
                maxLines = 1,
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = "天后",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = numberSize.value.dp * 0.18f),
            )
        }
    }
}

/** 导入课表小图标开关：开 = 主题色、关 = 中性灰。 */
@Composable
private fun ExamImportToggle(importOn: Boolean, onToggle: (Boolean) -> Unit) {
    val scheme = NexioTheme.colorScheme
    val icon = if (AppStyleSettings.isMinimal()) MinimalIcons.Schedule else NexioIcons.Months
    Box(
        modifier = Modifier
            .size(36.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onToggle(!importOn) },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = if (importOn) "课表已占格" else "导入课表",
            colorFilter = ColorFilter.tint(
                if (importOn) scheme.primary else scheme.onSurfaceVariant,
            ),
            modifier = Modifier.size(19.dp),
        )
    }
}

/** 右上角三点菜单：编辑 / 删除。 */
@Composable
private fun ExamMoreButton(
    backdrop: GlassBackdrop?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    var triggerVisible by remember { mutableStateOf(true) }
    var triggerSize by remember { mutableStateOf(IntSize.Zero) }
    val scope = rememberCoroutineScope()
    val icon = if (AppStyleSettings.isMinimal()) MinimalIcons.More else NexioIcons.More
    // 展开后等两帧再藏触发器：先让弹层画出收起态，避免中间空一帧
    LaunchedEffect(expanded) {
        if (expanded) {
            repeat(2) { withFrameNanos { } }
            triggerVisible = false
        }
    }
    Box {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { expanded = !expanded },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = icon,
                contentDescription = "更多",
                colorFilter = ColorFilter.tint(scheme.onSurfaceVariant),
                modifier = Modifier
                    .size(20.dp)
                    .onSizeChanged { triggerSize = it }
                    .graphicsLayer { alpha = if (triggerVisible) 1f else 0f },
            )
        }
        // 复用现成的下拉菜单 UI（与设置页下拉、顶栏更多菜单同一套弹层与条目），
        // 不再自绘半透明菜单：玻璃采样走页面 backdrop，条目走 DropdownEntry。
        val dragSelectState = remember {
            DropdownPanelDragSelectState(maskMode = DropdownMaskMode.Sliding)
        }
        OverlayDropdownPopup(
            entry = remember(onEdit, onDelete) {
                DropdownEntry(
                    listOf(
                        DropdownItem(text = "编辑", onClick = onEdit),
                        DropdownItem(text = "删除", onClick = onDelete),
                    ),
                )
            },
            show = expanded,
            onDismiss = { expanded = false },
            onDismissFinished = {
                scope.launch {
                    repeat(3) { withFrameNanos { } }
                    triggerVisible = true
                }
            },
            maxHeight = null,
            dropdownColors = DropdownDefaults.dropdownColors(),
            renderInRootScaffold = true,
            liquidGlassBackdrop = backdrop,
            collapseSize = triggerSize,
            collapseContent = {
                Image(
                    imageVector = icon,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(scheme.onSurfaceVariant),
                    modifier = Modifier.size(20.dp),
                )
            },
            dragSelectState = dragSelectState,
        )
    }
}

/** 考试条目 → 课表桥/详情面板用的快照（只读）。 */
private fun QdExam.toGridEntry(): QingdanExamBridge.ExamGridEntry? {
    val localDate = localDateFromEpochDays(date.toEpochDay()) ?: return null
    return QingdanExamBridge.ExamGridEntry(
        id = id,
        course = course,
        date = localDate,
        startTime = startTime,
        endTime = endTime,
        location = location,
        seat = seat,
        note = note,
    )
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

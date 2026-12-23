package com.haooz.chedule.qingdan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.BuildConfig
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dotmatrix.PixelText
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Pin
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.navigationback.NavigationBackHandlerFor
import com.haooz.nexioui.window.isTabletWidth
import androidx.compose.ui.platform.LocalContext
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.chedule.ui.qingdan.QingdanMenuBridge
import com.haooz.chedule.profile.UserAvatar
import com.haooz.chedule.profile.UserProfile
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.LocalAppRouter
import com.haooz.chedule.ui.utils.AppStyleSettings
import com.haooz.softglass.shape.continuousSurface
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

private val PAGE_TOP_PADDING = 84.dp
private val PAGE_BOTTOM_PADDING = 104.dp

/**
 * 页签内嵌页（清单主页 / 全部清单浮层）的内容顶基准（不含状态栏）——
 * 这两页的顶栏都是 showLargeTitle=false 的 CollapsibleTopAppBar，栏内容高
 * 恒为 CollapsedHeight(52)。旧值 84 是 0.1.8 旧壳时代的魔数，比栏内容高
 * 多让 32dp：玻璃下糊带（S+72）向下渐隐、内容顶（S+84）只在带底下方
 * 12dp 且首项是实心胶囊标题，读不出空；极简下（0.5.0 起）顶栏实心填充
 * 止于栏内容高 + hairline 硬边界，32dp 纯底色裸露，再叠极简分组标题
 * 自带的 24dp 顶距，首行字落到 S+108 —— 0.5.3 修（用户真机截图）。
 * 极简改按栏内容高 + 12：12 与玻璃下「首项在带底下方 12dp」的视觉留白
 * 等效，也与设置系 scaffold 卡片口径 pageTopExtra(手机)=12 一致；首行字
 * 位 S+52+12+24=S+88 ≈ 玻璃胶囊字位 S+84+5=S+89，几乎重合。
 * 玻璃分支保持 84 原值，零回退。
 */
@Composable
private fun pageTopBase(): androidx.compose.ui.unit.Dp =
    if (AppStyleSettings.isMinimal()) {
        com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults.CollapsedHeight + 12.dp
    } else {
        PAGE_TOP_PADDING
    }

/**
 * 页面内容内边距（0.1.8）：壳层根容器不再统一吃 insets（背景/内容要画到状态栏之下），
 * 改由各页的 contentPadding 把状态栏/导航栏高度补回基础留白——列表本体仍是全屏
 * 绘制、滚动时可滑到状态栏之下，静止时首/末项不被系统栏压住。
 */
@Composable
private fun pageContentPadding(extraTop: androidx.compose.ui.unit.Dp = 0.dp): PaddingValues {
    val density = LocalDensity.current
    // 0.3.3：平板横向留白加大（16 → 24dp，与原版平板页 20dp 同档）；手机不变。
    val horizontal = if (isTabletWidth()) 24.dp else 16.dp
    return PaddingValues(
        start = horizontal,
        end = horizontal,
        top = pageTopBase() + with(density) { WindowInsets.statusBars.getTop(density).toDp() } + extraTop,
        bottom = PAGE_BOTTOM_PADDING + with(density) { WindowInsets.navigationBars.getBottom(density).toDp() },
    )
}

// ── 通用小件 ─────────────────────────────────────────────

@Composable
fun GroupHeader(text: String) {
    // 极简（0.5.0，规格 §3.13）：分组标题去胶囊——纯元数据小字（ink2、
    // 字距 0.08em），靠上方 24dp 留白与下方分隔线分区，不用底色块。
    if (qdMinimal()) {
        Text(
            text,
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.08.sp,
            color = rememberQdMinimalPalette().ink2,
        )
        return
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(NexioTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = NexioTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
fun CheckCircle(done: Boolean, color: Color, onClick: () -> Unit) {
    val primary = NexioTheme.colorScheme.primary
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (done) primary else Color.Transparent)
            .border(2.dp, if (done) primary else color.copy(alpha = 0.55f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Text("✓", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = NexioTheme.colorScheme.onPrimary)
        }
    }
}

private fun priorityLabel(priority: Int): String = when (priority) {
    3 -> "高"
    2 -> "中"
    1 -> "低"
    else -> ""
}

private fun priorityColor(priority: Int): Color = when (priority) {
    3 -> Color(0xFFE5484D)
    2 -> Color(0xFFF76B15)
    1 -> Color(0xFF3E9B4F)
    else -> Color.Transparent
}

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

// 子任务展开/收起动画规格（0.4.6）：刚度/阻尼对齐全 app 弹簧气质（QingdanTabMenu
// 弹窗同款 dampingRatio 0.77 / stiffness 420）。placement 用 0.77，展开时下方行
// 滑开、收起时滑回，落位带轻微回弹收尾；fade 的 alpha 不宜过冲（过冲值会被图层
// 截断、且在 0 附近回摆发虚），用同刚度的临界阻尼。
private val QdRowPlacementSpec = spring<IntOffset>(
    dampingRatio = 0.77f,
    stiffness = 420f,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)
private val QdRowFadeSpec = spring<Float>(dampingRatio = 1f, stiffness = 420f)

@Composable
fun TaskRow(
    task: QdTask,
    list: QdList?,
    tags: List<QdTag>,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
    /** 关联课程名（0.2.0 联动）；null 不显示课程小标签。 */
    courseName: String? = null,
    courseColor: Color? = null,
    /**
     * 子任务计数（0.3.6）：直接子任务的 已完成/总数，卡片显示「子任务 x/y」。
     * 注意与 [QdTask.subtasks] 区分：那是任务内检查事项（0.3.6 起界面改称
     * 「检查事项」），子任务专指子级任务（parentTaskId 反指本任务者）。
     */
    childDone: Int = 0,
    childTotal: Int = 0,
    /** 子任务展开态（0.3.6）：仅清单类视图传，小箭头据此画 ▾/▸。 */
    childExpanded: Boolean = false,
    /** 非空且有子任务时卡片尾部画小箭头，点击展开/收起子任务（不触发整行点击）。 */
    onToggleChildExpand: (() -> Unit)? = null,
    /** 刚新建的任务（0.5.0 极简场景 6）：仅极简分支消费，入场描一圈框线。 */
    freshEntry: Boolean = false,
) {
    // 极简风格包（0.5.0）：任务行走线框形态（行 + 分隔线、形态编码、
    // 描绘动效），与玻璃卡片行是两套独立渲染，互不影响。
    if (qdMinimal()) {
        MinimalTaskRow(
            task = task,
            list = list,
            tags = tags,
            onToggleDone = onToggleDone,
            onClick = onClick,
            courseName = courseName,
            courseColor = courseColor,
            childDone = childDone,
            childTotal = childTotal,
            childExpanded = childExpanded,
            onToggleChildExpand = onToggleChildExpand,
            freshEntry = freshEntry,
        )
        return
    }
    val scheme = NexioTheme.colorScheme
    val accent = list?.let { Color(it.color) } ?: scheme.primary
    val container = accent.copy(alpha = if (task.done) 0.07f else 0.16f)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.defaultColors(container, scheme.onSurface),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckCircle(done = task.done, color = accent, onClick = onToggleDone)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    task.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (task.done) scheme.onSurfaceVariantSummary else scheme.onSurface,
                    textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                    // 规格：标题一行省略（卡片等高）
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                val meta = buildList {
                    // 时间段（0.5.1）：跨天整段一条；同日日期照旧 + 时刻换区间
                    val rangeFull = qdRangeFullLabel(task)
                    if (rangeFull != null) {
                        add(rangeFull)
                    } else {
                        task.dueDate?.let { d ->
                            val label = when (d) {
                                LocalDate.now() -> "今天"
                                LocalDate.now().plusDays(1) -> "明天"
                                else -> d.format(QD_MONTH_DAY_FORMAT)
                            }
                            add(label)
                        }
                        val rangeTime = qdRangeTimeLabel(task)
                        if (rangeTime != null) {
                            add(rangeTime)
                        } else {
                            task.dueTimeMinutes?.let { m ->
                                add(timeFmt.format(java.time.LocalTime.of(m / 60, m % 60)))
                            }
                        }
                    }
                    // 类型（作业/备忘录…）并入副标题（规格：与日期时间同一行）
                    QdLinkType.label(task.linkType)?.let { add(it) }
                    list?.let { add(it.name) }
                    if (task.repeatRule.isNotEmpty()) add(
                        // 0.4.4：短文案统一走 QdRepeat（农历/艾宾浩斯/自定义可回显）
                        QdRepeat.shortLabel(task.repeatRule),
                    )
                    if (task.subtasks.isNotEmpty()) {
                        // 0.3.6 术语：「子任务」专指子级任务，qd_subtask 改称检查事项
                        add("检查事项 ${task.subtasks.count { it.done }}/${task.subtasks.size}")
                    }
                    if (childTotal > 0) {
                        add("子任务 $childDone/$childTotal")
                    }
                    if (task.attachments.isNotEmpty()) {
                        // 附件计数（0.4.0）：回形针以文字符号呈现，与既有 meta 同排
                        add("📎 ${task.attachments.size}")
                    }
                }
                if (meta.isNotEmpty() || tags.isNotEmpty() || courseName != null) {
                    Row(
                        Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (meta.isNotEmpty()) {
                            Text(meta.joinToString(" · "), fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                        }
                        if (courseName != null) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background((courseColor ?: scheme.primary).copy(alpha = 0.20f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    courseName,
                                    fontSize = 11.sp,
                                    color = scheme.onSurface,
                                    // 规格：标签单行不换行、超长省略
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                        }
                        tags.forEach { tag ->
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(tag.color).copy(alpha = 0.22f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text("#${tag.name}", fontSize = 11.sp, color = scheme.onSurface)
                            }
                        }
                    }
                }
            }
            if (task.pinned) {
                Image(
                    imageVector = if (AppStyleSettings.isMinimal()) {
                        com.haooz.nexioui.icon.MinimalIcons.Pin
                    } else {
                        NexioIcons.Pin
                    },
                    contentDescription = "已置顶",
                    modifier = Modifier.size(15.dp),
                    colorFilter = ColorFilter.tint(Color(0xFFF76B15)),
                )
                Spacer(Modifier.width(6.dp))
            }
            if (task.priority > 0) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(priorityColor(task.priority).copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(priorityLabel(task.priority), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = priorityColor(task.priority))
                }
            }
            // 子任务展开小箭头（0.3.6）：独立 clickable（与 CheckCircle 同款，
            // 子节点先拿到点击，不触发整行打开编辑器）。0.4.6 改单字形旋转：
            // 恒画 ▸，展开态弹簧转 90° 指下，不再瞬间换字形。
            if (onToggleChildExpand != null && childTotal > 0) {
                val arrowAngle by animateFloatAsState(
                    targetValue = if (childExpanded) 90f else 0f,
                    animationSpec = spring(dampingRatio = 0.77f, stiffness = 420f),
                    label = "childExpandArrow",
                )
                Spacer(Modifier.width(2.dp))
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleChildExpand),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "▸",
                        modifier = Modifier.rotate(arrowAngle),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

/**
 * 极简任务行（0.5.0，规格 §3.3/§3.4/§3.6/§3.12 + §2.5 场景 1/6）：
 * 无卡片——行本体 + 底部 1dp 弱线（缩进到标题起点）；标题 15sp（高优先
 * 加粗代色）；元数据一行 ≤3 项、12sp ink2；课程/标签只以 5dp 色点出现
 * （语义色配额）；优先级走形态编码；置顶是 4dp ink2 小方标。
 *
 * 场景 1（完成描绘）：状态先行——done 由 Repo 立即落库，本处只画：
 * 一条 Animatable 0→1（450ms 线性分段，规格 §2.5 场景 1 序列）：
 * 0–220ms 一笔画勾、170–430ms 删除线自左向右画过标题、330–450ms
 * 勾选圈填充翻转（ink 实心 + 勾反色）。取消完成反向 ≈150ms。
 * 系统动画关（motionScale = 0）时 snap 瞬时。
 * 标题自带 LineThrough 只在动画落定（progress ≥ 0.99）后接管，动画中
 * 由手绘线承担，两者同高对齐、无双线。
 *
 * 场景 6（新建入场）：[freshEntry] 的行把 1dp 强线沿行周长描一圈
 * （≈280ms，规格 §2.5 场景 6），末段淡出归于无框；只播一次（framePlayed 落记）。
 */
@Composable
private fun MinimalTaskRow(
    task: QdTask,
    list: QdList?,
    tags: List<QdTag>,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
    courseName: String?,
    courseColor: Color?,
    childDone: Int,
    childTotal: Int,
    childExpanded: Boolean,
    onToggleChildExpand: (() -> Unit)?,
    freshEntry: Boolean,
) {
    val pal = rememberQdMinimalPalette()
    val motionScale = qdMotionScale()
    // 场景 1 进度：初值即终态（已完成任务进场不重播），done 变化才动。
    val doneAnim = remember(task.id) {
        androidx.compose.animation.core.Animatable(if (task.done) 1f else 0f)
    }
    LaunchedEffect(task.done, motionScale) {
        val target = if (task.done) 1f else 0f
        if (doneAnim.value != target) {
            if (motionScale == 0f) {
                doneAnim.snapTo(target)
            } else {
                doneAnim.animateTo(
                    target,
                    androidx.compose.animation.core.tween(
                        durationMillis = if (task.done) 450 else 150,
                        easing = androidx.compose.animation.core.LinearEasing,
                    ),
                )
            }
        }
    }
    // 场景 6 进度：freshEntry 行从 0 描到 1，只播一次。
    val frameAnim = remember(task.id) {
        androidx.compose.animation.core.Animatable(if (freshEntry) 0f else 1f)
    }
    var framePlayed by remember(task.id) { mutableStateOf(!freshEntry) }
    LaunchedEffect(freshEntry, motionScale) {
        if (freshEntry && !framePlayed) {
            framePlayed = true
            if (motionScale == 0f) {
                frameAnim.snapTo(1f)
            } else {
                frameAnim.animateTo(
                    1f,
                    androidx.compose.animation.core.tween(
                        durationMillis = 280,
                        easing = androidx.compose.animation.core.LinearEasing,
                    ),
                )
            }
        }
    }
    val doneProgress = doneAnim.value
    val overdue = !task.done && task.dueDate != null &&
        task.dueDate.isBefore(LocalDate.now())
    Row(
        Modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                // 底分隔线（§3.3）：1dp 弱线，左端缩进到标题起点
                // （勾选圈占位 24 + 间距 12 = 36dp）。
                val lineY = size.height - 0.5.dp.toPx()
                drawLine(
                    pal.hairline,
                    Offset(36.dp.toPx(), lineY),
                    Offset(size.width, lineY),
                    1.dp.toPx(),
                )
                // 场景 6：框线沿周长描一圈（上→右→下→左），末 20% 淡出。
                val fp = frameAnim.value
                if (fp < 1f) {
                    val alpha = if (fp < 0.8f) 1f else (1f - fp) / 0.2f
                    val stroke = 1.dp.toPx()
                    val inset = stroke / 2f
                    val w = size.width - stroke
                    val h = size.height - stroke
                    val perimeter = 2f * (w + h)
                    var rest = perimeter * fp
                    val corners = listOf(
                        Offset(inset, inset) to Offset(inset + w, inset),
                        Offset(inset + w, inset) to Offset(inset + w, inset + h),
                        Offset(inset + w, inset + h) to Offset(inset, inset + h),
                        Offset(inset, inset + h) to Offset(inset, inset),
                    )
                    for ((a, b) in corners) {
                        if (rest <= 0f) break
                        val segLen = (b - a).getDistance()
                        val drawLen = minOf(segLen, rest)
                        val end = a + (b - a) * (drawLen / segLen)
                        drawLine(pal.frame.copy(alpha = alpha), a, end, stroke)
                        rest -= drawLen
                    }
                }
            }
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        MinimalCheckCircle(
            done = task.done,
            progress = doneProgress,
            pal = pal,
            onClick = onToggleDone,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Box(
                Modifier.drawWithContent {
                    drawContent()
                    // 场景 1 删除线：0.378–0.956 段（170–430ms）自左向右画过标题块。
                    val sp = ((doneProgress - 0.378f) / 0.578f).coerceIn(0f, 1f)
                    if (sp > 0f) {
                        val y = size.height * 0.55f
                        drawLine(
                            pal.ink2,
                            Offset(0f, y),
                            Offset(size.width * sp, y),
                            1.5.dp.toPx(),
                        )
                    }
                },
            ) {
                Text(
                    task.title,
                    fontSize = 15.sp,
                    fontWeight = if (task.priority == 3) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (task.done) pal.ink2 else pal.ink,
                    // 动画落定后由文本自带删除线接管（与手绘线同高）。
                    textDecoration = if (task.done && doneProgress >= 0.99f) {
                        TextDecoration.LineThrough
                    } else {
                        TextDecoration.None
                    },
                    // 规格：标题一行省略（卡片等高）
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            val meta = buildList {
                // 时间段（0.5.1）：与玻璃行同口径（跨天整段一条 / 同日时刻换区间）
                val rangeFull = qdRangeFullLabel(task)
                if (rangeFull != null) {
                    add(rangeFull)
                } else {
                    task.dueDate?.let { d ->
                        val label = when (d) {
                            LocalDate.now() -> "今天"
                            LocalDate.now().plusDays(1) -> "明天"
                            else -> d.format(QD_MONTH_DAY_FORMAT)
                        }
                        add(label)
                    }
                    val rangeTime = qdRangeTimeLabel(task)
                    if (rangeTime != null) {
                        add(rangeTime)
                    } else {
                        task.dueTimeMinutes?.let { m ->
                            add(timeFmt.format(java.time.LocalTime.of(m / 60, m % 60)))
                        }
                    }
                }
                QdLinkType.label(task.linkType)?.let { add(it) }
                if (task.repeatRule.isNotEmpty()) add(QdRepeat.shortLabel(task.repeatRule))
                if (task.subtasks.isNotEmpty()) {
                    add("检查事项 ${task.subtasks.count { it.done }}/${task.subtasks.size}")
                }
                if (childTotal > 0) add("子任务 $childDone/$childTotal")
                if (task.attachments.isNotEmpty()) add("附件 ${task.attachments.size}")
            }.take(3)
            if (meta.isNotEmpty() || courseName != null || tags.isNotEmpty()) {
                Row(
                    Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (meta.isNotEmpty()) {
                        Text(
                            meta.joinToString(" · "),
                            fontSize = 12.sp,
                            color = if (overdue) pal.accent else pal.ink2,
                        )
                    }
                    if (courseName != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(courseColor ?: pal.ink2),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                courseName,
                                fontSize = 11.sp,
                                color = pal.ink2,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                    tags.take(2).forEach { tag ->
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(qdMinimalCorner()))
                                .border(1.dp, pal.hairline, RoundedCornerShape(qdMinimalCorner()))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(Color(tag.color)),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("#${tag.name}", fontSize = 11.sp, color = pal.ink2)
                        }
                    }
                    if (tags.size > 2) {
                        Text("+${tags.size - 2}", fontSize = 11.sp, color = pal.ink3)
                    }
                }
            }
        }
        if (task.pinned) {
            Box(
                Modifier
                    .padding(top = 5.dp)
                    .size(4.dp)
                    .background(pal.ink2),
            )
            Spacer(Modifier.width(8.dp))
        }
        if (task.priority > 0) {
            Box(Modifier.padding(top = 5.dp)) {
                QdPriorityShape(task.priority, ink = pal.ink, ink3 = pal.ink3)
            }
        }
        if (onToggleChildExpand != null && childTotal > 0) {
            val arrowAngle by animateFloatAsState(
                targetValue = if (childExpanded) 90f else 0f,
                animationSpec = androidx.compose.animation.core.tween(200),
                label = "childExpandArrowMinimal",
            )
            Spacer(Modifier.width(2.dp))
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleChildExpand),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "▸",
                    modifier = Modifier.rotate(arrowAngle),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.ink2,
                )
            }
        }
    }
}

/**
 * 极简勾选圈（规格 §3.4）：视觉 18dp、1dp ink2 描边；热区保持 24dp
 * （与玻璃版 CheckCircle 同尺寸，§6.8 热区不缩）。填充与画勾由
 * [progress]（场景 1 的分段进度）驱动，本组件只按进度绘制：
 * 0–0.49 画勾（两段折线按程长分配），0.73 起填充翻转、勾转反色。
 */
@Composable
private fun MinimalCheckCircle(
    done: Boolean,
    progress: Float,
    pal: QdMinimalPalette,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(24.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val stroke = 1.dp.toPx()
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f - stroke / 2f
            // 填充翻转（0.73–1 段，330–450ms）：ink 实心淡入。
            val fillAlpha = ((progress - 0.73f) / 0.27f).coerceIn(0f, 1f)
            if (fillAlpha > 0f) {
                drawCircle(pal.ink.copy(alpha = fillAlpha), radius = radius, center = center)
            }
            drawCircle(
                if (fillAlpha > 0.5f) pal.ink else pal.ink2,
                radius = radius,
                center = center,
                style = Stroke(width = stroke),
            )
            // 一笔画勾：0–0.49 段（0–220ms）画完，A→B 占其 45%，B→C 占 55%。
            val cf = (progress / 0.49f).coerceIn(0f, 1f)
            if (cf > 0f) {
                val a = Offset(size.width * 0.27f, size.height * 0.52f)
                val b = Offset(size.width * 0.45f, size.height * 0.70f)
                val c = Offset(size.width * 0.74f, size.height * 0.30f)
                val checkColor = if (fillAlpha > 0.5f) pal.bg else pal.ink
                if (cf <= 0.45f) {
                    val t = cf / 0.45f
                    drawLine(checkColor, a, a + (b - a) * t, 1.5.dp.toPx(), StrokeCap.Round)
                } else {
                    drawLine(checkColor, a, b, 1.5.dp.toPx(), StrokeCap.Round)
                    val t = (cf - 0.45f) / 0.55f
                    drawLine(checkColor, b, b + (c - b) * t, 1.5.dp.toPx(), StrokeCap.Round)
                }
                // 拐点圆头衔接（两段线 cap 之间的小圆补齐折角）。
                drawCircle(checkColor, radius = 0.75.dp.toPx(), center = b)
            }
        }
    }
}

private fun pageModifier(): Modifier = Modifier.fillMaxSize()

// ── 任务页 ───────────────────────────────────────────────

/**
 * 列表里的一行（0.3.6）：嵌套模式下子任务缩进挂在父任务之下，depth 是缩进
 * 层级；扁平模式（时间视图/今日内嵌/搜索）恒 0。分组、拖动快照、渲染都以
 * 行为单位——拖动下标数学只认行序，不认树形（树形在落位时才翻译回父子）。
 */
private data class FlatTaskRow(val task: QdTask, val depth: Int)

/** 任务行「M月d日」格式：全局复用，避免每行每次重组都重新编译一次格式串。 */
private val QD_MONTH_DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日")

private data class TaskSection(val key: String, val title: String, val rows: List<FlatTaskRow>) {
    val tasks: List<QdTask> get() = rows.map { it.task }
}

/**
 * 组内排序（0.4.4 起按 QingdanViewSettings.sortMode 分发）：置顶恒在最前
 * （各模式一致，与滴答口径相同），其后按模式排：
 * - manual（默认）：sort_order → 原有顺序（0.4.3 旧行为，长按拖动改的即此序）；
 * - due：截止日期升序（无日期最后）→ 截止时间（无时间最后）→ 创建时间；
 * - priority：优先级降序 → 截止升序（无日期最后）→ 创建时间；
 * - created：创建时间升序；title：标题字典序 → 创建时间。
 * sortedWith 是稳定排序，比较键全等时保留入参（Repo）顺序兜底。
 */
private fun sortForSection(tasks: List<QdTask>): List<QdTask> {
    val byPinned = compareByDescending<QdTask> { it.pinned }
    val comparator = when (QingdanViewSettings.sortMode) {
        QingdanViewSettings.SORT_DUE -> byPinned
            .thenBy { it.dueDate ?: LocalDate.MAX }
            .thenBy { it.dueTimeMinutes ?: Int.MAX_VALUE }
            .thenBy { it.createdAt }
        QingdanViewSettings.SORT_PRIORITY -> byPinned
            .thenByDescending { it.priority }
            .thenBy { it.dueDate ?: LocalDate.MAX }
            .thenBy { it.createdAt }
        QingdanViewSettings.SORT_CREATED -> byPinned.thenBy { it.createdAt }
        QingdanViewSettings.SORT_TITLE -> byPinned
            .thenBy { it.title }
            .thenBy { it.createdAt }
        else -> byPinned.thenBy { it.sortOrder }
    }
    return tasks.sortedWith(comparator)
}

@Composable
fun TasksPage(
    repo: QingdanRepo,
    tasks: List<QdTask>,
    lists: List<QdList>,
    tags: List<QdTag>,
    listFilter: String?,
    onEditTask: (QdTask) -> Unit,
    /** 标签过滤（0.3.2）：多选、任一命中即显示；状态由调用方持有，筛选 UI 在合并面板里。 */
    tagFilter: Set<String> = emptySet(),
    /** 按课程筛（0.4.0）：非空时只显示关联该课程的任务（课节级关联同 course_id，一并命中）。 */
    courseFilter: String? = null,
    /** 壳层统一顶栏的共享折叠行为（0.2.3 界面统一）：列表滚动喂给顶栏材质。 */
    topBarScrollBehavior: com.haooz.nexioui.topappbar.SharedScrollBehavior? = null,
    /** 关联课程全量（0.2.0）：任务行渲染课程小标签用。 */
    courses: List<com.haooz.chedule.data.model.Course> = emptyList(),
    /** 今日页内嵌模式：只显示今天到期任务，分组收成「今日任务 / 已完成」。 */
    todayOnly: Boolean = false,
    /** 内嵌模式：内容边距不再补顶栏高度（外层页面已处理），根 Box 吃外部 modifier。 */
    embedded: Boolean = false,
    modifier: Modifier = Modifier,
    /**
     * 下拉搜索（0.3.4）：仅清单主页开启。列表在顶部继续下拉越过阈值 →
     * 顶栏下方浮现搜索框（自动聚焦），全域搜全部任务（标题/备注/标签名）。
     * 内嵌（今日页）与旧壳不传，保持原行为。
     */
    searchEnabled: Boolean = false,
    /**
     * 批量多选（0.3.6）：状态由宿主（QingdanTabContent）持有——顶栏批量栏与
     * 底部动作条都在宿主侧，本页只负责行渲染（选中角标）与点选转发。
     * 多选时行点按/圆圈点按都改走 [onToggleBatchSelect]，滑动与拖动禁用。
     */
    batchMode: Boolean = false,
    batchSelection: Set<String> = emptySet(),
    onToggleBatchSelect: (QdTask) -> Unit = {},
    /** 当前视图作用域内的全部任务 id（宿主「全选」用）：作用域变化时回报告。 */
    onBatchVisibleIds: (List<String>) -> Unit = {},
    /** 列表滚动状态外报（0.5.0）：宿主采样层重录谓词要知道清单页在滚，
     * 才能让清单内容层跟录（底栏玻璃采样不错位）；默认空实现。 */
    onListScrollInProgress: (Boolean) -> Unit = {},
    onAddTask: (() -> Unit)? = null,
) {
    val scheme = NexioTheme.colorScheme
    val listById = remember(lists) { lists.associateBy { it.id } }
    val tagById = remember(tags) { tags.associateBy { it.id } }
    val courseById = remember(courses) { courses.associateBy { it.id } }
    val today = LocalDate.now()
    // 分组/排序/标签逻辑是全局快照状态（QingdanViewSettings）：读成本地值，
    // 既让本页订阅其变化，也作下方 remember 的键（0.4.5 管线缓存化）。
    val groupMode = QingdanViewSettings.groupMode
    val sortMode = QingdanViewSettings.sortMode
    val tagLogic = QingdanViewSettings.tagLogic
    // 作用域（0.3.2）：null=全部任务 / 时间视图=按日期谓词 / 其余=清单 id
    // 0.4.0：已放弃视图单独成域；其余一切作用域默认排除已放弃任务；
    // 按课程筛（courseFilter）在清单/视图作用域之上再叠一层。
    // 0.4.5：整条过滤/分组/排序管线 remember 缓存——此前裸写正文，切页时宿主
    // 两次重组都全量重跑（掉帧调查主因①）。键取全部真实依赖，宁可多算不可算错。
    val listScoped = remember(tasks, listFilter, courseFilter, today) {
        when {
            listFilter == QdAbandonedView.FILTER -> tasks.filter { it.abandoned }
            listFilter == null -> tasks.filter { !it.abandoned }
            QdTimeView.isView(listFilter) -> tasks.filter { QdTimeView.contains(it, listFilter, today) }
            else -> tasks.filter { it.listId == listFilter && !it.abandoned }
        }.let { scoped ->
            if (courseFilter != null) scoped.filter { it.courseId == courseFilter } else scoped
        }
    }
    val visible = remember(listScoped, tagFilter, tagLogic, todayOnly, today) {
        listScoped
            .let { base ->
                if (tagFilter.isNotEmpty()) {
                    // 标签组内逻辑（0.4.4）：or = 任一命中（旧行为）/ and = 同时满足；
                    // 标签组与视图作用域、课程筛选之间恒为 AND（见作用域链）
                    if (tagLogic == QingdanViewSettings.TAG_AND) {
                        base.filter { task -> tagFilter.all { it in task.tagIds } }
                    } else {
                        base.filter { task -> task.tagIds.any { it in tagFilter } }
                    }
                } else {
                    base
                }
            }
            .let { base -> if (todayOnly) base.filter { it.dueDate == today } else base }
    }
    // 刚勾完、还在原地停留（约 2 秒）的 task id（0.8.x 规格 §三）。
    // **延迟写库**：这 2 秒内只改界面状态（任务仍在「未完成」区、显示删除线），
    // 不落库；期间再点一次即取消（移除 id，什么都不写）。2 秒后才 repo.setTaskDone 落库，
    // 任务随即滑入已完成区。
    //
    // 为什么不用「先落库 + 显示层兜」：那样勾选瞬间 active/done 池就变，sections 整体
    // 重建，视觉上会先跳一下再回来；延迟写库则库里、界面都不动，只有标记变，没有闪动。
    var pendingDone by remember { mutableStateOf<Set<String>>(emptySet()) }
    val pendingDoneScope = rememberCoroutineScope()

    /** 勾选 → 2 秒后落库。期间再点一次取消（不写库）。 */
    fun scheduleDone(task: QdTask) {
        if (task.id in pendingDone) {
            // 两秒内点回：取消，不写库
            pendingDone = pendingDone - task.id
            return
        }
        pendingDone = pendingDone + task.id
        pendingDoneScope.launch {
            kotlinx.coroutines.delay(2000)
            // 可能已被点回取消（集合里没有它了）→ 不写库
            if (task.id !in pendingDone) return@launch
            pendingDone = pendingDone - task.id
            repo.setTaskDone(task, true)
        }
    }

    // 显示池：停留中的任务算未完成（继续留在原位置、显示删除线）
    val active = remember(visible, pendingDone) { visible.filter { !it.done || it.id in pendingDone } }
    val done = remember(visible, pendingDone) { visible.filter { it.done && it.id !in pendingDone } }

    // ── 子任务嵌套（0.3.6）──
    // 嵌套只发生在清单类视图（全部任务 / 单个清单 / 收集箱）：子任务挂在父
    // 任务之下缩进显示、不独立成行（父任务须在本作用域内）；时间视图与今日
    // 内嵌走扁平模式，子任务按自身日期独立成行（它们是完整任务，有自己的
    // 日期）。搜索结果另走扁平分支，不经这里。
    val childrenMap = remember(tasks) { qdChildrenMap(tasks) }
    /** 直接子任务的 (已完成数, 总数)，卡片「子任务 x/y」用；按全量任务算，不受视图作用域影响。 */
    val childCounts = remember(tasks) {
        tasks.associate { task ->
            val kids = childrenMap[task.id].orEmpty()
            task.id to (kids.count { it.done } to kids.size)
        }
    }
    /** 是否收集箱视图（0.8.x：全应用约定「清单首项 = 收集箱」）。收集箱视图内不显示「收集箱」字样。 */
    val isInboxView = listFilter != null && lists.firstOrNull()?.id == listFilter
    val nestedMode = !todayOnly && !QdTimeView.isView(listFilter)
    // 展开状态只记会话内（按 task id，不落库）；重组/切视图不丢，切页签重建才清。
    var expandedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 场景 2（0.5.0 极简）：每父任务一条展开进度 Animatable + 其总时长
    // （240 + 40×(子行数−1) ms），子行按各自序号错峰读局部进度画连接线
    // 生长。仅极简下创建；玻璃下恒空、无任何影响。收起时条目移除，
    // 下次展开重播。
    val expandAnims = remember { mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>() }
    val expandDurations = remember { mutableStateMapOf<String, Int>() }
    val expandScope = rememberCoroutineScope()
    // 场景 6（0.5.0 极简）：上一组合帧的任务 id 集——本帧新出现且刚创建
    // （5 秒内）的任务即 freshEntry。首帧只建基线（knownTaskIds 为 null
    // 时不产出），防冷启动满屏描框；任务在别页签建好、切回来已超窗也不播。
    var knownTaskIds by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(visible) { knownTaskIds = visible.map { it.id }.toSet() }
    val freshIds: Set<String> = remember(visible, knownTaskIds) {
        val known = knownTaskIds ?: return@remember emptySet()
        val now = System.currentTimeMillis()
        visible
            .filter { it.id !in known && now - it.createdAt in 0..5_000 }
            .map { it.id }
            .toSet()
    }
    val scopeIds = remember(visible) { visible.map { it.id }.toSet() }

    /** 分组根任务 → 显示行：嵌套模式下把已展开的子任务递归展平（带 visited 防环）。 */
    fun flattenSection(roots: List<QdTask>): List<FlatTaskRow> {
        if (!nestedMode) return roots.map { FlatTaskRow(it, 0) }
        val out = mutableListOf<FlatTaskRow>()
        val visited = mutableSetOf<String>()
        fun emit(task: QdTask, depth: Int) {
            if (!visited.add(task.id)) return
            out.add(FlatTaskRow(task, depth))
            if (task.id in expandedIds) {
                val kids = (childrenMap[task.id] ?: emptyList()).filter { it.id in scopeIds }
                sortForSection(kids).forEach { emit(it, depth + 1) }
            }
        }
        roots.forEach { emit(it, 0) }
        return out
    }

    /**
     * 嵌套模式的根：父任务不在本作用域内（被清单/标签过滤掉）的子任务按顶级
     * 显示，免得父被筛掉时子任务凭空消失；父在本作用域内的子任务只挂父下
     * （哪怕父在别的日期/完成分组里，也只在父那一处出现，全页恰好一行）。
     * 扁平模式人人都是根（原样返回）。
     */
    fun rootsOf(bucket: List<QdTask>): List<QdTask> =
        if (!nestedMode) bucket
        else bucket.filter { it.parentTaskId == null || it.parentTaskId !in scopeIds }

    // 0.4.5：分组整表 remember 缓存（键 = 全部真实依赖：池/清单/标签/分组与
    // 排序模式/展开态/子任务映射/作用域/嵌套模式/视图/日期）。flattenSection 与
    // rootsOf 是本地函数、调用时读当前捕获值，键齐则结果恒与裸算一致。
    val sections = remember(
        todayOnly, active, done, lists, tags, groupMode, sortMode,
        expandedIds, childrenMap, scopeIds, nestedMode, listFilter, today,
    ) {
        if (todayOnly) {
            buildList {
                add(TaskSection("today", "今日任务", flattenSection(sortForSection(rootsOf(active)))))
                if (done.isNotEmpty()) add(TaskSection("done", "已完成", flattenSection(sortForSection(rootsOf(done)))))
            }.filter { it.rows.isNotEmpty() }
        } else {
        buildList {
            // 已完成恒为最后一组（各分组模式共同不变量，沿用旧口径）
            fun addDoneSection() {
                if (done.isNotEmpty()) {
                    add(TaskSection("done", "已完成", flattenSection(sortForSection(rootsOf(done)))))
                }
            }
            // 分组方式（0.4.4）：默认 date = 下方日期分桶（0.4.3 旧行为逐字保留）；
            // 其余模式只换「未完成池」的切分，已完成池与嵌套跟随规则不变——
            // rootsOf/flattenSection 的作用域是整页 visible，子任务恒跟父任务
            // 同组（父在别组时子只在父那一处出现，全页恰好一行，0.3.6 口径）。
            when (groupMode) {
                QingdanViewSettings.GROUP_NONE -> {
                    add(TaskSection("all", "全部", flattenSection(sortForSection(rootsOf(active)))))
                    addDoneSection()
                }
                QingdanViewSettings.GROUP_PRIORITY -> {
                    listOf(3 to "高优先级", 2 to "中优先级", 1 to "低优先级", 0 to "无优先级")
                        .forEach { (level, title) ->
                            val bucket = active.filter { it.priority == level }
                            if (bucket.isNotEmpty()) {
                                add(TaskSection("prio-$level", title, flattenSection(sortForSection(rootsOf(bucket)))))
                            }
                        }
                    addDoneSection()
                }
                QingdanViewSettings.GROUP_LIST -> {
                    lists.forEach { list ->
                        val bucket = active.filter { it.listId == list.id }
                        if (bucket.isNotEmpty()) {
                            add(TaskSection("list-${list.id}", list.name, flattenSection(sortForSection(rootsOf(bucket)))))
                        }
                    }
                    addDoneSection()
                }
                QingdanViewSettings.GROUP_TAG -> {
                    // 按标签分组只能做「划分」：多标签任务若在每个标签组各出现
                    // 一行，会破坏全页恰好一行与拖动快照不变量。故每条任务只进
                    // 它在全部标签（Repo 序）里的首个标签组，无标签的进末尾
                    // 「无标签」组。
                    val assigned = mutableSetOf<String>()
                    tags.forEach { tag ->
                        val bucket = active.filter { tag.id in it.tagIds && it.id !in assigned }
                        bucket.forEach { assigned += it.id }
                        if (bucket.isNotEmpty()) {
                            add(TaskSection("tag-${tag.id}", "#${tag.name}", flattenSection(sortForSection(rootsOf(bucket)))))
                        }
                    }
                    val untagged = active.filter { it.id !in assigned }
                    if (untagged.isNotEmpty()) {
                        add(TaskSection("tag-none", "无标签", flattenSection(sortForSection(rootsOf(untagged)))))
                    }
                    addDoneSection()
                }
                else -> {
                    // GROUP_DATE：时间视图「今日」里过期未完成排最前（0.3.2 口径，
                    // 沿用现行过期分组样式）；其余视图/清单沿用原分组顺序
                    // （过期组在无日期之后）
                    val overdueFirst = listFilter == QdTimeView.TODAY
                    val overdueSection = TaskSection(
                        "overdue", "已过期",
                        flattenSection(sortForSection(rootsOf(active.filter { it.dueDate != null && it.dueDate!!.isBefore(today) }))),
                    )
                    if (overdueFirst) add(overdueSection)
                    add(TaskSection("today", "今天", flattenSection(sortForSection(rootsOf(active.filter { it.dueDate == today })))))
                    add(TaskSection("tomorrow", "明天", flattenSection(sortForSection(rootsOf(active.filter { it.dueDate == today.plusDays(1) })))))
                    add(TaskSection("upcoming", "接下来", flattenSection(sortForSection(rootsOf(active.filter { it.dueDate != null && it.dueDate!!.isAfter(today.plusDays(1)) })))))
                    add(TaskSection("nodate", "无日期", flattenSection(sortForSection(rootsOf(active.filter { it.dueDate == null })))))
                    if (!overdueFirst) add(overdueSection)
                    addDoneSection()
                }
            }
            }.filter { it.rows.isNotEmpty() }
        }
    }

    val listState = rememberLazyListState()
    // 已完成区展开后的分页状态（0.8.x 规格 §三）：首屏 30 条，滑到底再加载下一批。
    // 不持久化（每次展开重新从 30 条开始，避免上次翻到几百条时展开直接卡）
    var donePageSize by remember { mutableStateOf(30) }
    LaunchedEffect(QingdanViewSettings.doneExpanded) {
        if (!QingdanViewSettings.doneExpanded) donePageSize = 30
    }
    // 列表滚到接近底部 → 已完成多显示一批
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 3
        }.collect { nearBottom ->
            if (nearBottom && QingdanViewSettings.doneExpanded) donePageSize += 30
        }
    }
    // 滚动状态外报（0.5.0）：值变化才回调，不逐帧打扰宿主谓词。
    LaunchedEffect(listState.isScrollInProgress) {
        onListScrollInProgress(listState.isScrollInProgress)
    }
    // 描绘动效总闸快照（0.5.0）：事件回调（展开切换）里判系统动画开关用。
    val motionScale = qdMotionScale()
    // 极简（0.5.0）：行距归 0（行靠底分隔线分区），让位数学的间距同步归 0。
    val spacingPx = with(LocalDensity.current) {
        (if (AppStyleSettings.isMinimal()) 0.dp else 10.dp).toPx()
    }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    // 让位判定的迟滞死区（0.1.10）：单步变更要越过边界行中心再多走这段，
    // 防指针停在中心附近微抖时 target 反复翻转、兄弟行让位动画来回追赶
    val dragHysteresisPx = with(density) { 8.dp.toPx() }

    // 左右滑：同时只开一行；日期面板 / 移动面板 / 删除撤销的状态都托管在本页
    var openSwipeId by remember { mutableStateOf<String?>(null) }
    var datePanelTask by remember { mutableStateOf<QdTask?>(null) }
    var moveTask by remember { mutableStateOf<QdTask?>(null) }
    /**
     * 删除撤销快照（0.3.6 起为整棵子树）：删父任务时子任务被外键 CASCADE
     * 连带删除，撤销必须整棵原样恢复——快照按「父先于子」排列（含被删任务
     * 本身 + 全部子孙，各自带标签/检查事项/课节关联），撤销走 restoreTasks。
     */
    var deletedSnapshot by remember { mutableStateOf<List<QdTask>>(emptyList()) }

    // 长按拖动排序会话（0.1.8：浮层路线，拖动中列表布局静止，松手才改序落库；
    // 0.1.9：指针/抓握/浮层全程根坐标，拾起零偏移）
    val reorderSession = remember { TaskReorderSession() }

    // ── 下拉搜索（0.3.4，仅 searchEnabled 时生效）──
    // 触发走列表自己的 NestedScrollConnection：列表已到顶且继续下拉时，
    // LazyColumn 消费不掉的位移在 onPostScroll 里以 available.y > 0 出现，
    // 累计越过阈值即浮现搜索框。不碰宿主全局 overscroll，也不碰行手势：
    // 横滑是行内手势、长按拖动是长按手势，都不经过列表滚动通道。
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val searchThresholdPx = with(density) { 72.dp.toPx() }
    val searchOverscroll = remember(searchEnabled) {
        object : NestedScrollConnection {
            var accumulated = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 列表一旦能向上滚（离开顶部）就清零累计，避免半程下拉的
                // 残余量在回到顶部后被下一次小拉误触发
                if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                    accumulated = 0f
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (searchEnabled && !searchActive && reorderSession.draggingId == null &&
                    available.y > 0f &&
                    listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                ) {
                    accumulated += available.y
                    if (accumulated >= searchThresholdPx) {
                        accumulated = 0f
                        searchActive = true
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                accumulated = 0f
                return Velocity.Zero
            }
        }
    }
    fun exitSearch() {
        searchQuery = ""
        searchActive = false
    }
    // 搜索命中（全域：不受当前清单/视图/标签过滤限制）：标题/备注/标签名
    // 包含匹配、不分大小写；顺序沿用 Repo 序（未完成在前、组内序、创建时间）。
    val searchResults = remember(tasks, searchQuery, tagById) {
        val q = searchQuery.trim()
        if (!searchActive || q.isEmpty()) {
            emptyList()
        } else {
            tasks.filter { task ->
                task.title.contains(q, ignoreCase = true) ||
                    task.note.contains(q, ignoreCase = true) ||
                    task.tagIds.any { tagId -> tagById[tagId]?.name?.contains(q, ignoreCase = true) == true }
            }
        }
    }
    val showSearchResults = searchActive && searchQuery.isNotBlank()
    LaunchedEffect(searchActive) {
        if (searchActive) {
            // 等浮现动画起势后再聚焦，键盘与面板同帧抢焦点会互相打断
            delay(120)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }
    // 底栏上滑「打开搜索」（0.4.1）：手势经桥置位后浮现搜索框，与下拉
    // 搜索走同一个 searchActive 状态（聚焦/退出语义一致）；仅清单主页
    // （searchEnabled）消费，其余嵌入形态忽略
    LaunchedEffect(QingdanMenuBridge.searchPending) {
        if (QingdanMenuBridge.searchPending) {
            QingdanMenuBridge.searchPending = false
            if (searchEnabled) searchActive = true
        }
    }
    // 搜索激活时返回键先退出搜索（不跟手、完成即退，与管理浮层同口径）
    NavigationBackHandlerFor(
        enabled = searchEnabled && searchActive,
        onBackCompleted = { exitSearch() },
        onBackCancelled = {},
    )


    // 页面根 Box 的根坐标 Y（onGloballyPositioned 回填）：浮层 offset 的换算基准
    var pageRootYPx by remember { mutableFloatStateOf(0f) }

    // 拖动改序的提交帧标记（0.1.10）：置 true 的那一帧同时发生「数据改序
    // （Repo 乐观更新同步生效）+ 让位偏移清零 + 浮层撤除」，该帧所有行摘掉
    // animateItem、让位 Animatable 改 snapTo 瞬时清零，视觉位置与松手前
    // 一帧严丝合缝；两帧后自动恢复（恢复时各行已在最终位，不会再触发动画）。
    var suppressSettleAnim by remember { mutableStateOf(false) }
    LaunchedEffect(suppressSettleAnim) {
        if (suppressSettleAnim) {
            repeat(2) { withFrameNanos { } }
            suppressSettleAnim = false
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && openSwipeId != null) openSwipeId = null
    }
    LaunchedEffect(deletedSnapshot) {
        if (deletedSnapshot.isNotEmpty()) {
            delay(4000)
            deletedSnapshot = emptyList()
        }
    }
    // 批量模式「全选」的作用域 = 当前视图可见任务（含子任务，它们是独立任务）：
    // 作用域一变就回报告宿主，宿主的全选永远只作用于当前所见。
    LaunchedEffect(visible) {
        onBatchVisibleIds(visible.map { it.id })
    }

    fun onSwipeAction(task: QdTask, action: String) {
        when (action) {
            QingdanSwipeSettings.ACTION_DONE -> repo.setTaskDone(task, !task.done)
            QingdanSwipeSettings.ACTION_PIN -> repo.setTaskPinned(task, !task.pinned)
            QingdanSwipeSettings.ACTION_DATE -> datePanelTask = task
            QingdanSwipeSettings.ACTION_MOVE -> moveTask = task
            QingdanSwipeSettings.ACTION_DELETE -> {
                // 先整棵快照再删：deleteTask 只删根行，子孙由外键 CASCADE
                // 连带清除；撤销时按快照父先于子整棵写回（0.3.6）。
                deletedSnapshot = qdSubtreeParentFirst(childrenMap, task)
                repo.deleteTask(task)
            }
        }
        openSwipeId = null
    }

    fun startReorder(section: TaskSection, task: QdTask, pointerRootY: Float, grabOffsetY: Float) {
        // 会话总闸（0.1.10 审计修）：已有拖动会话时拒绝再起一个。多指竞态下，
        // 先按下的手指在会话开始前就过了行手势的总闸检查，它随后的长按若
        // 再进 startReorder 会整段覆盖正在进行的会话（快照/标定常数全被换掉）。
        if (reorderSession.active) return
        val info = listState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == task.id } ?: return
        reorderSession.draggingId = task.id
        reorderSession.task = task
        reorderSession.sectionKey = section.key
        if (nestedMode) {
            // 嵌套模式（0.3.6）：被拖任务的子孙行在拖动期间不参与——整支
            // 「收进」被拖行（渲染与快照同集，下标数学才成立），快照 =
            // 本组显示行序去掉子孙；子孙集另存，提交守卫比对时加回。
            // 防环由此天然成立：子孙不在快照里，落点判定命不中它们。
            val descendants = qdDescendantIds(childrenMap, task.id)
            val snapshotRows = section.rows.filter { it.task.id !in descendants }
            reorderSession.excludedDescendantIds = descendants
            reorderSession.orderSnapshot = snapshotRows.map { it.task.id }
            reorderSession.startIndex = snapshotRows.indexOfFirst { it.task.id == task.id }
        } else {
            reorderSession.orderSnapshot = section.tasks.map { it.id }
            reorderSession.startIndex = section.tasks.indexOfFirst { it.id == task.id }
        }
        reorderSession.targetIndex = reorderSession.startIndex
        reorderSession.itemHeightPx = info.size
        reorderSession.grabOffsetYPx = grabOffsetY
        reorderSession.pointerRootYPx.value = pointerRootY
        // 标定（0.1.9 修 A）：被拖行顶的根 Y = 指针根 Y − 抓握偏移（定义即如此，
        // 拾起瞬间浮层与原行严丝合缝）；layoutInfo 内容坐标 → 根坐标的平移
        // 常数由此反推，后续各行中心都用同一常数换算，不再假设两坐标系同原点
        // （0.1.8 直接拿 info.offset 当页面坐标，漏了顶部 contentPadding
        // ≈ 84dp + 状态栏高，拾起就上跳约 110dp）。
        reorderSession.layoutOriginRootYPx = (pointerRootY - grabOffsetY) - info.offset
        openSwipeId = null
    }

    fun dragReorder(pointerRootY: Float) {
        val session = reorderSession
        val id = session.draggingId ?: return
        // 指针根 Y 直接写给浮层（只在浮层 offset 布局期被读，不经任何动画/
        // 弹簧中转）。目标位按「指针根 Y 越过兄弟行布局中心（同经常数换算到
        // 根坐标）」算；列表布局全程静止（原位是空槽、禁滚），基线不追赶。
        session.pointerRootYPx.value = pointerRootY
        val start = session.startIndex
        val ids = session.orderSnapshot
        if (start < 0 || ids.isEmpty()) return
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        var rawTarget = start
        ids.forEachIndexed { j, itemId ->
            if (j == start || itemId == id) return@forEachIndexed
            val itemInfo = visibleItems.firstOrNull { it.key == itemId } ?: return@forEachIndexed
            val itemCenterRoot = session.layoutOriginRootYPx + itemInfo.offset + itemInfo.size / 2f
            if (j < start && pointerRootY < itemCenterRoot) rawTarget = minOf(rawTarget, j)
            if (j > start && pointerRootY > itemCenterRoot) rawTarget = maxOf(rawTarget, j)
        }
        if (rawTarget != session.targetIndex) {
            // 迟滞（0.1.10）：单步变更要求指针越过边界行（新目标位的行）中心再多
            // 走 dragHysteresisPx，死区内保持原 target——否则指针停在中心附近
            // ±1px 抖动就让 target 反复翻转、兄弟行 160ms 让位动画来回追赶。
            // 多步跳变（快速拖动一帧跨多行）直接放行，不被迟滞拖慢。
            val step = rawTarget - session.targetIndex
            val accept = if (abs(step) > 1) {
                true
            } else {
                val boundaryInfo = visibleItems.firstOrNull { it.key == ids[rawTarget] }
                if (boundaryInfo == null) {
                    true
                } else {
                    val boundaryCenter =
                        session.layoutOriginRootYPx + boundaryInfo.offset + boundaryInfo.size / 2f
                    if (step > 0) {
                        pointerRootY > boundaryCenter + dragHysteresisPx
                    } else {
                        pointerRootY < boundaryCenter - dragHysteresisPx
                    }
                }
            }
            if (accept) {
                session.targetIndex = rawTarget
                // 目标位每变一次给一个轻触感（拾起的 LongPress 之外唯一的拖动触感）
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        // 嵌套落点判定（0.3.6，只加判定层，不动上面的排序数学）：浮层包围盒
        // 与某行包围盒的重叠 ≥ 该行高的 50% 时，该行即嵌套目标（松手挂到它
        // 名下）；否则为普通行间落位。浮层顶 = 指针根 Y − 抓握偏移，与拾起
        // 标定同式；行包围盒走同一 layoutOrigin 换算。快照不含被拖任务的
        // 子孙行、占位槽是被拖行自身——两者都命不中，防环天然成立。
        if (nestedMode) {
            val floatTop = pointerRootY - session.grabOffsetYPx
            val floatBottom = floatTop + session.itemHeightPx
            var nest: String? = null
            for (itemId in ids) {
                if (itemId == id) continue
                val itemInfo = visibleItems.firstOrNull { it.key == itemId } ?: continue
                val rowTop = session.layoutOriginRootYPx + itemInfo.offset
                val rowBottom = rowTop + itemInfo.size
                val overlap = minOf(floatBottom, rowBottom) - maxOf(floatTop, rowTop)
                if (overlap >= itemInfo.size * 0.5f) {
                    nest = itemId
                    break
                }
            }
            if (nest != session.nestTargetId) {
                session.nestTargetId = nest
                if (nest != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
    }

    fun cancelReorder() {
        // 拖动被系统取消（来电/系统手势/节点移除，0.1.10）：不提交、直接撤
        // 会话。兄弟行的让位位移随之归 0 走 tween 平滑归位（不置
        // suppressSettleAnim，那是提交帧专用的瞬时清零），浮层随 active 撤除。
        reorderSession.reset()
    }

    fun endReorder() {
        val session = reorderSession
        val id = session.draggingId ?: return
        val start = session.startIndex
        val target = session.targetIndex
        if (!nestedMode) {
            // 扁平模式（时间视图 / 今日内嵌）：原有行间改序逻辑，一字未动。
            // 提交守卫（0.1.10）：会话期间分组内容若已变化（快照的 id 集合与当前
            // 分组对不上，如数据被刷新换掉），快照里的下标已不可信，宁可不落位
            // 也不能把 sort_order 按错位写库
            val sectionIntact = sections.firstOrNull { it.key == session.sectionKey }
                ?.tasks?.map { it.id }?.toSet() == session.orderSnapshot.toSet()
            if (start >= 0 && target >= 0 && target != start && session.orderSnapshot.isNotEmpty() && sectionIntact) {
                val newOrder = session.orderSnapshot.toMutableList().also {
                    it.removeAt(start)
                    it.add(target, id)
                }
                // 提交帧三件事必须同帧（0.1.10）：先置标记（本帧行摘 animateItem、
                // 让位偏移 snap 清零），再改序（Repo 同步乐观更新，与下面的 reset
                // 落进同一快照批次），最后 reset 撤浮层。三者任一慢一帧都会被看成
                // 「松手后又重放一遍顺序动画」（0.1.9 的病：reset 先落一帧、数据
                // 等 IO 回来再落一帧，两段动画接力）。
                suppressSettleAnim = true
                repo.reorderTasks(newOrder)
            }
            session.reset()
            return
        }
        // ── 嵌套模式落位（0.3.6）──
        // 两种落点：① nestTargetId 非空 → 挂到目标任务名下（追加为其末位
        // 子任务，并随之进入目标的清单）；② 行间落位 → 目标下标翻译成
        // 「新父级 + 同级顺序」：新父级 = 落位下方行的父级（无下方行则取
        // 上方行的父级）；同级顺序里被拖任务的位置 = 落位上方同父可见
        // 兄弟的个数（父任务收起时其子行不可见，落位只可能出现在顶级行
        // 之间，新父级即顶级，不受影响）。
        val draggedTask = session.task
        val section = sections.firstOrNull { it.key == session.sectionKey }
        val snapshotIds = session.orderSnapshot
        val descendants = session.excludedDescendantIds
        // 分组完整性守卫（嵌套口径）：快照集 + 被收起的子孙集 == 当前该组
        // 显示行集；数据中途被外部改过就放弃提交，绝不写错父子与顺序。
        val intact = draggedTask != null && section != null &&
            (snapshotIds.toSet() + descendants) == section.rows.map { it.task.id }.toSet()
        if (!intact || draggedTask == null || section == null) {
            session.reset()
            return
        }
        // 原地松手（下标没动、也没压中嵌套目标）= 纯无操作：不落库。
        // 否则「独子任务原地拖一下」会被下方行父级误判成脱离父任务。
        val nestId = session.nestTargetId
        if (nestId == null && target == start) {
            session.reset()
            return
        }
        // 提交帧（0.1.10 同款）：先置标记，再落库，最后清会话。
        suppressSettleAnim = true
        if (nestId != null && nestId != id && nestId !in descendants) {
            val parent = tasks.firstOrNull { it.id == nestId }
            if (parent != null) {
                val siblings = sortForSection(
                    childrenMap[parent.id].orEmpty().filter { it.id != id },
                )
                repo.moveTaskInHierarchy(
                    id,
                    parent.id,
                    parent.listId,
                    siblings.map { it.id } + id,
                )
                // 目标父任务自动展开，松手立刻能看到拖进去的子任务
                expandedIds = expandedIds + parent.id
            }
            session.reset()
            return
        }
        val ids = snapshotIds.toMutableList()
        if (start in ids.indices && target in ids.indices) {
            ids.removeAt(start)
            ids.add(target, id)
        }
        val gapIndex = ids.indexOf(id)
        val rowById = section.rows.associateBy { it.task.id }
        val belowRow = ids.getOrNull(gapIndex + 1)?.let { rowById[it] }
        val aboveRow = ids.getOrNull(gapIndex - 1)?.let { rowById[it] }
        // 父级只认本作用域内的任务：父被过滤掉时子任务本就按顶级显示，
        // 落位也按顶级处理（parentTaskId 写 null 与写域外 id 显示等价，
        // 写 null 更干净）。
        val newParentId: String? = when {
            belowRow != null -> belowRow.task.parentTaskId?.takeIf { it in scopeIds }
            aboveRow != null -> aboveRow.task.parentTaskId?.takeIf { it in scopeIds }
            else -> draggedTask.parentTaskId?.takeIf { it in scopeIds }
        }
        val orderedSiblingIds: List<String> = if (newParentId == null) {
            // 顶级顺序 = 最终行序里的全部 depth 0 行（被拖行已在 ids 中就位）
            ids.filter { rowId -> (rowById[rowId]?.depth ?: 0) == 0 }
        } else {
            val visibleSiblingsBefore = ids.take(gapIndex).count { rowId ->
                rowById[rowId]?.task?.parentTaskId == newParentId
            }
            val allSiblings = sortForSection(
                childrenMap[newParentId].orEmpty().filter { it.id != id },
            ).map { it.id }.toMutableList()
            allSiblings.add(visibleSiblingsBefore.coerceIn(0, allSiblings.size), id)
            allSiblings
        }
        // 换父即换清单（子任务跟随父任务所在清单）；同父纯排序不动清单
        val newListId = if (newParentId != draggedTask.parentTaskId) {
            newParentId?.let { pid -> tasks.firstOrNull { it.id == pid }?.listId }
        } else {
            null
        }
        repo.moveTaskInHierarchy(id, newParentId, newListId, orderedSiblingIds)
        if (newParentId != null) expandedIds = expandedIds + newParentId
        session.reset()
    }

    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { pageRootYPx = it.positionInRoot().y },
    ) {
        LazyColumn(
            state = listState,
            modifier = pageModifier()
                .then(
                    if (searchEnabled) {
                        Modifier.nestedScroll(searchOverscroll)
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (topBarScrollBehavior != null) {
                        Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection)
                    } else {
                        Modifier
                    },
                ),
            contentPadding = if (embedded) {
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = PAGE_BOTTOM_PADDING + with(density) { WindowInsets.navigationBars.getBottom(density).toDp() },
                )
            } else {
                // 搜索激活时列表整体下让搜索框高度，首行不被浮层压住（0.3.4）
                pageContentPadding(extraTop = if (searchActive) 54.dp else 0.dp)
            },
            verticalArrangement = if (AppStyleSettings.isMinimal()) {
                Arrangement.spacedBy(0.dp)
            } else {
                Arrangement.spacedBy(10.dp)
            },
            userScrollEnabled = reorderSession.draggingId == null,
        ) {
            // 0.3.4：页内入口行整组删除（视图条 / 过滤清除条 / 标签筛选入口 /
            // 已选标签条）——入口统一收回顶栏左上角按钮（打开合并面板），
            // 过滤是否生效靠顶栏按钮的小圆点指示，正文直接从分组标题开始。
            if (showSearchResults) {
                // 搜索结果（0.3.4）：扁平列表，行样式与滑动操作与分组列表同款；
                // 长按拖动排序在跨清单结果里无意义（onDrag* 传空实现即可）。
                // 0.3.6.1 修（真机反馈：搜出的行点不动、进不了编辑）：dragGateClosed
                // 就是手势总闸 gesturesBlocked——0.3.4 起这里传常闭 true，
                // detectTaskRowGestures 在 Initial pass 把每根手指的事件全
                // consume 掉，行内 clickable（整行/圆圈）永远拿不到完整点击、
                // 横滑也进不了状态机。改与分组行同式：只有真有拖动会话且
                // 本行不是被拖行时才关闸（搜索行不可能是被拖行——会话只能
                // 从分组行起、搜索激活也要求 draggingId == null）。
                item {
                    Text(
                        "找到 ${searchResults.size} 个任务",
                        fontSize = 12.5.sp,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
                if (searchResults.isEmpty()) {
                    item {
                        Box(
                            Modifier.fillMaxWidth().padding(top = 60.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "没有找到匹配的任务",
                                fontSize = 14.sp,
                                color = scheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
                itemsIndexed(searchResults, key = { _, task -> "search-${task.id}" }, contentType = { _, _ -> "task" }) { _, task ->
                    SwipeTaskRow(
                        // 停留中（2 秒内待落库）：界面上当作已完成显示（勾圈 + 删除线），
                        // 但库里仍是未完成；两秒后落库它才真正移区。
                        task = if (task.id in pendingDone) task.copy(done = true) else task,
                        // 收集箱视图内不显示清单名（规格）；其余视图仍显示
                        list = if (isInboxView) null else listById[task.listId],
                        tags = task.tagIds.mapNotNull { tagById[it] },
                        courseName = task.courseId?.let { courseById[it]?.name }?.let { name ->
                            qdCourseShortLabel(name)
                        },
                        courseColor = task.courseId?.let { courseById[it]?.let { c -> Color(c.colorRes.toInt()) } },
                        isOpen = openSwipeId == task.id,
                        onOpenRequest = { if (openSwipeId != task.id) openSwipeId = task.id },
                        onCloseRequest = { if (openSwipeId == task.id) openSwipeId = null },
                        onAction = { action -> onSwipeAction(task, action) },
                        onToggleDone = {
                            if (batchMode) {
                                onToggleBatchSelect(task)
                            } else if (openSwipeId != null) {
                                openSwipeId = null
                            } else {
                                // 勾选：延迟 2 秒落库（期间界面只改标记、可点回取消）
                                // 取消勾选（已完成的点回未完成）：立即落库
                                if (!task.done) scheduleDone(task)
                                else repo.setTaskDone(task, false)
                            }
                        },
                        onClick = {
                            if (batchMode) {
                                onToggleBatchSelect(task)
                            } else if (openSwipeId != null) {
                                openSwipeId = null
                            } else {
                                onEditTask(task)
                            }
                        },
                        isPlaceholder = false,
                        placeholderHeightPx = 0,
                        siblingDisplacementPx = 0f,
                        dragGateClosed = reorderSession.active && reorderSession.draggingId != task.id,
                        onDragStart = { _, _ -> },
                        onDragMove = {},
                        onDragEnd = {},
                        onDragCancel = {},
                        // 搜索是扁平模式（0.3.6）：子任务按命中独立成行，只带
                        // 计数、不带展开箭头（展开属于清单类视图的嵌套渲染）
                        swipeEnabled = !batchMode,
                        batchSelected = if (batchMode) task.id in batchSelection else null,
                        childDone = childCounts[task.id]?.first ?: 0,
                        childTotal = childCounts[task.id]?.second ?: 0,
                    )
                }
            } else {
            if (visible.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            when {
                                todayOnly || listFilter == QdTimeView.TODAY -> "今天还没有安排任务"
                                tagFilter.isNotEmpty() || courseFilter != null -> "当前筛选下没有任务"
                                listFilter == QdAbandonedView.FILTER -> "没有已放弃的任务"
                                else -> "这里还没有任务"
                            },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurface,
                        )
                        Text(
                            if (tagFilter.isNotEmpty() || courseFilter != null) "可以调整左上角筛选条件，或记录新的待办。" else "把要做的事记下来，腾出一点脑内空间。",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                        if (onAddTask != null && listFilter != QdAbandonedView.FILTER) {
                            Box(
                                Modifier.clip(RoundedCornerShape(10.dp))
                                    .background(scheme.surfaceContainerHigh)
                                    .clickable(onClick = onAddTask)
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 20.dp, vertical = 13.dp),
                            ) {
                                Text("＋ 添加任务", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scheme.primary)
                            }
                        }
                    }
                }
            }
            sections.forEach { section ->
                // ── 已完成区默认收起（0.8.x 派活清单 §三）───────────────
                // 默认只显示一行「已完成 · 数量」+ 展开入口，点展开才渲染列表；
                // 展开状态持久化（QingdanViewSettings.doneExpanded）。
                if (section.key == "done" && !QingdanViewSettings.doneExpanded) {
                    item(key = "header-done-collapsed") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { QingdanViewSettings.toggleDoneExpanded() }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GroupHeader("已完成 · ${section.tasks.size}")
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "展开",
                                fontSize = 12.sp,
                                color = NexioTheme.colorScheme.primary,
                            )
                        }
                    }
                    return@forEach
                }
                item(key = "header-${section.key}") {
                    // 分组标题同步位移（0.4.7 追加，真机反馈）：0.4.6 只给
                    // 任务行条目根挂了 animateItem，标题是独立 item 没挂——
                    // 上方分组展开/收起子任务时行在滑移、标题瞬移，视觉上
                    // 标题滞后一拍再闪现到位。标题外包一层条目根 Box 挂
                    // 同款规格（QdRow*Spec），与任务行同步滑移/淡入淡出；
                    // 摘除条件与行同口径：拖动会话进行中（reorderSession
                    // .active）与提交帧（suppressSettleAnim）不挂——拖动时
                    // 分组结构不变、标题本就不该动，挂了反而会被行增删的
                    // placement 带着乱飘。GroupHeader 本体是 wrap-content
                    // 的 Box，外包一层布局中性、尺寸不变。
                    Box(
                        if (reorderSession.active || suppressSettleAnim) {
                            Modifier
                        } else {
                            Modifier.animateItem(
                                fadeInSpec = QdRowFadeSpec,
                                fadeOutSpec = QdRowFadeSpec,
                                placementSpec = QdRowPlacementSpec,
                            )
                        },
                    ) {
                        // 标题显示**总数**（不是当前已加载数），
                        // 否则「已完成 · 30」会随着分页滚动不断变化，看着像数据在丢
                        GroupHeader("${section.title} · ${section.tasks.size}")
                    }
                }
                // 展开态：标题行给「收起」入口
                if (section.key == "done") {
                    item(key = "header-done-collapse") {
                        Text(
                            text = "收起",
                            fontSize = 12.sp,
                            color = NexioTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable { QingdanViewSettings.toggleDoneExpanded() }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
                // 拖动进行中，本组按会话快照渲染（0.3.6 嵌套模式下快照已剔除
                // 被拖任务的子孙行——整支收进被拖行，布局与快照下标严丝合缝；
                // 扁平模式快照 = 全组行序，与原渲染等价）
                val displayRows: List<FlatTaskRow> =
                    if (reorderSession.draggingId != null && reorderSession.sectionKey == section.key) {
                        val byId = section.rows.associateBy { it.task.id }
                        reorderSession.orderSnapshot.mapNotNull { byId[it] }
                    } else if (section.key == "done") {
                        // 已完成分页：只渲染前 donePageSize 条（滑到底再加）
                        section.rows.take(donePageSize)
                    } else {
                        section.rows
                    }
                itemsIndexed(displayRows, key = { _, row -> row.task.id }, contentType = { _, _ -> "task" }) { index, row ->
                    val task = row.task
                    val isDragging = reorderSession.draggingId == task.id
                    val siblingActive = reorderSession.active &&
                        reorderSession.sectionKey == section.key && !isDragging
                    // 子任务缩进（0.3.6）：每深一级左让 16dp。
                    // 展开/收起动画（0.4.6）：animateItem 必须挂在 LazyColumn 的
                    // 条目根节点上才驱动条目增删动画；0.3.6 加这层缩进包装后它
                    // 挂在内层 SwipeTaskRow 上，展开/收起实际是瞬间切换（本版
                    // 修复点）。现挂回条目根（本 Box）并给显式规格：子行淡入/
                    // 淡出 + 下方行 placement 滑开/滑回（规格见 QdRow*Spec）。
                    // 摘除条件与 0.1.10 口径一致（被拖行/提交帧不挂）：拖动会话
                    // 期间行集不增删、placement 无从触发，与拖动浮层/让位不打架。
                    // 场景 2 连接线（0.5.0 极简）：子行在条目根（padding 之前
                    // 的坐标系，x=0 为条目左缘）画 L 形连接线——竖线落在父行
                    // 勾选圈中心 x = (depth−1)×16 + 12dp，横 tick 在本行中高
                    // 指向自身。生长进度按父任务的展开 Animatable + 本行在
                    // 同父兄弟中的序号错峰（每行错开 40ms、各自 240ms 画完）。
                    // 与 0.4.6 animateItem 的分工：animateItem 仍管行集增删的
                    // 淡入/滑移（布局层，两风格共用）；连接线是极简专属的
                    // 内容描绘层，只在展开手势后随进度生长，不驱动布局，
                    // 两者作用域不同、不叠加同一种位移。拖动会话中恒满格
                    // （静态线），收起后 Animatable 已移除、行随 animateItem
                    // 淡出，线不单独重播。
                    val connector = if (AppStyleSettings.isMinimal() && row.depth > 0) {
                        var parentId: String? = null
                        var siblingOrdinal = 0
                        for (i in index - 1 downTo 0) {
                            val r = displayRows[i]
                            if (r.depth == row.depth) siblingOrdinal++
                            if (r.depth == row.depth - 1) {
                                parentId = r.task.id
                                break
                            }
                            if (r.depth < row.depth - 1) break
                        }
                        var isLastChild = true
                        for (i in index + 1 until displayRows.size) {
                            val d = displayRows[i].depth
                            if (d > row.depth) continue
                            isLastChild = d < row.depth
                            break
                        }
                        val anim = parentId?.let { expandAnims[it] }
                        val local = when {
                            reorderSession.active -> 1f
                            anim == null -> 1f
                            else -> {
                                val total = expandDurations[parentId] ?: 240
                                ((anim.value * total - siblingOrdinal * 40f) / 240f)
                                    .coerceIn(0f, 1f)
                            }
                        }
                        val hairline = NexioTheme.colorScheme.dividerLine
                        Modifier.drawWithContent {
                            drawContent()
                            if (local > 0f) {
                                val lineX = ((row.depth - 1) * 16 + 12).dp.toPx()
                                val tickEndX = (row.depth * 16).dp.toPx()
                                val midY = size.height / 2f
                                val vEnd = if (isLastChild) midY else size.height
                                drawLine(
                                    hairline,
                                    Offset(lineX, 0f),
                                    Offset(lineX, vEnd * local),
                                    1.dp.toPx(),
                                )
                                // 横 tick：竖线过本行中高后（local > 0.6）向
                                // 本行内容起点伸出；末位子行与中间子行同规。
                                if (local > 0.6f && vEnd * local >= midY) {
                                    val tickT = ((local - 0.6f) / 0.4f).coerceIn(0f, 1f)
                                    drawLine(
                                        hairline,
                                        Offset(lineX, midY),
                                        Offset(lineX + (tickEndX - lineX) * tickT, midY),
                                        1.dp.toPx(),
                                    )
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                    Box(
                        (if (isDragging || suppressSettleAnim) {
                            Modifier
                        } else {
                            Modifier.animateItem(
                                fadeInSpec = QdRowFadeSpec,
                                fadeOutSpec = QdRowFadeSpec,
                                placementSpec = QdRowPlacementSpec,
                            )
                        }).then(connector).padding(start = (row.depth * 16).dp)
                    ) {
                    SwipeTaskRow(
                        // 停留中（2 秒内待落库）：界面上当作已完成显示（勾圈 + 删除线），
                        // 但库里仍是未完成；两秒后落库它才真正移区。
                        task = if (task.id in pendingDone) task.copy(done = true) else task,
                        // 收集箱视图内不显示清单名（规格）；其余视图仍显示
                        list = if (isInboxView) null else listById[task.listId],
                        tags = task.tagIds.mapNotNull { tagById[it] },
                        courseName = task.courseId?.let { courseById[it]?.name }?.let { name ->
                            qdCourseShortLabel(name)
                        },
                        courseColor = task.courseId?.let { courseById[it]?.let { c -> Color(c.colorRes.toInt()) } },
                        isOpen = openSwipeId == task.id,
                        onOpenRequest = { if (openSwipeId != task.id) openSwipeId = task.id },
                        onCloseRequest = { if (openSwipeId == task.id) openSwipeId = null },
                        onAction = { action -> onSwipeAction(task, action) },
                        onToggleDone = {
                            if (batchMode) {
                                onToggleBatchSelect(task)
                            } else if (openSwipeId != null) {
                                openSwipeId = null
                            } else {
                                // 勾选：延迟 2 秒落库（期间界面只改标记、可点回取消）
                                // 取消勾选（已完成的点回未完成）：立即落库
                                if (!task.done) scheduleDone(task)
                                else repo.setTaskDone(task, false)
                            }
                        },
                        onClick = {
                            if (batchMode) {
                                onToggleBatchSelect(task)
                            } else if (openSwipeId != null) {
                                openSwipeId = null
                            } else {
                                onEditTask(task)
                            }
                        },
                        isPlaceholder = isDragging,
                        placeholderHeightPx = reorderSession.itemHeightPx,
                        siblingDisplacementPx = if (siblingActive) {
                            reorderSession.siblingDisplacement(index, spacingPx)
                        } else {
                            0f
                        },
                        // 提交帧标记透传（0.1.10）：该帧让位位移归 0 要 snap
                        // 瞬时清零而不是 tween 归位，见 QingdanSwipeRow
                        siblingSnap = suppressSettleAnim,
                        // 总闸（0.1.9 修 B）：会话进行中，非被拖行的手势整体停用
                        dragGateClosed = reorderSession.active && !isDragging,
                        onDragStart = { pointerRootY, grabY ->
                            // 批量多选时拖动禁用（0.3.6）：不起会话，行点按走勾选。
                            // 非手动排序时拖动同样停用（0.4.4）：不起会话即无浮层
                            // 无让位，长按只是无反应——与批量模式同一道门（在
                            // TasksPage 的 lambda 层拦，不碰行手势状态机、不用
                            // dragGateClosed 总闸——那会连点按一起吞，0.3.6.1 教训）
                            if (!batchMode &&
                                QingdanViewSettings.sortMode == QingdanViewSettings.SORT_MANUAL
                            ) {
                                startReorder(section, task, pointerRootY, grabY)
                            }
                        },
                        // 转发守卫（0.1.10）：只有会话属主行能推进/结束会话。
                        // 多指竞态下别行的手势循环若漏进来，它的 move/end 不许
                        // 碰别人的会话（startReorder 的 active 总闸是第一道，
                        // 这里是第二道）
                        onDragMove = { pointerRootY ->
                            if (reorderSession.draggingId == task.id) dragReorder(pointerRootY)
                        },
                        onDragEnd = {
                            if (reorderSession.draggingId == task.id) endReorder()
                        },
                        onDragCancel = {
                            if (reorderSession.draggingId == task.id) cancelReorder()
                        },
                        // 条目动画（0.4.6）：animateItem 已移到条目根的缩进
                        // 包装 Box 上（见上），本行不再重复挂——同一条目挂两处
                        // 会双重淡入/位移。其摘除条件（提交帧/被拖行，0.1.10
                        // 口径：改序那一帧各行布局位置直达最终位、不许再触发
                        // 条目位置动画）在根 Box 处同表达式执行。
                        modifier = Modifier,
                        // 0.3.6：横滑开关（批量时关）/ 嵌套落点高亮 / 批量角标 /
                        // 子任务计数与展开箭头——全部只透传渲染与判定，不碰手势机制
                        swipeEnabled = !batchMode,
                        nestHighlighted = reorderSession.nestTargetId == task.id,
                        batchSelected = if (batchMode) task.id in batchSelection else null,
                        childDone = childCounts[task.id]?.first ?: 0,
                        childTotal = childCounts[task.id]?.second ?: 0,
                        childExpanded = task.id in expandedIds,
                        // 场景 6 入场标记（0.5.0）：仅透传，玻璃行不消费。
                        freshEntry = task.id in freshIds,
                        onToggleChildExpand = if (nestedMode && !batchMode) {
                            {
                                if (task.id in expandedIds) {
                                    expandedIds = expandedIds - task.id
                                    // 场景 2：收起即摘除进度，下次展开重播。
                                    expandAnims.remove(task.id)
                                    expandDurations.remove(task.id)
                                } else {
                                    expandedIds = expandedIds + task.id
                                    // 场景 2（0.5.0 极简）：为本次展开起一条
                                    // 生长时钟——总时长按将出现的后代行数
                                    // （作用域内、递归）算 240 + 40×(n−1)；
                                    // 系统动画关时直接满格（线静态全显）。
                                    if (AppStyleSettings.isMinimal()) {
                                        fun countDescendants(id: String): Int {
                                            val kids = childrenMap[id].orEmpty()
                                                .filter { it.id in scopeIds }
                                            return kids.size + kids.sumOf { countDescendants(it.id) }
                                        }
                                        val childRows = countDescendants(task.id)
                                        val total = 240 + 40 * maxOf(0, childRows - 1)
                                        val anim = Animatable(0f)
                                        expandAnims[task.id] = anim
                                        expandDurations[task.id] = total
                                        expandScope.launch {
                                            if (motionScale == 0f) {
                                                anim.snapTo(1f)
                                            } else {
                                                anim.animateTo(1f, tween(total))
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            null
                        },
                    )
                    }
                }
            }
            }
        }

        // 拖动排序浮层（0.1.8 浮层路线；0.1.9 根坐标）：被拖行真身脱离列表
        // 布局在此绘制，位移只在 offset 布局期读——浮层顶（页面坐标）=
        // 指针根 Y − 抓握偏移 − 页面根 Box 根 Y，全程同一套根坐标换算，
        // 拾起瞬间与原行重合（偏移为零），之后 1:1 贴着抓握点走，不经任何
        // 动画中转；原位行只留等高空槽（见 SwipeTaskRow）。浮层自身吞掉
        // 落在其上的全部指针事件（Initial pass），不让第二根手指穿透到
        // 底下的列表行（0.1.9 修 B 的总闸一环）。
        if (reorderSession.active) {
            reorderSession.task?.let { dragTask ->
                val pageBase = if (NexioTheme.isDark) Color(0xFF131318) else Color(0xFFEFF0EE)
                Box(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .offset {
                            IntOffset(
                                0,
                                (reorderSession.pointerRootYPx.value -
                                    reorderSession.grabOffsetYPx - pageRootYPx).roundToInt(),
                            )
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                var drained = false
                                while (!drained) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                    if (event.changes.none { it.pressed }) drained = true
                                }
                            }
                        }
                        .height(with(density) { reorderSession.itemHeightPx.toDp() })
                        .graphicsLayer {
                            scaleX = 1.02f
                            scaleY = 1.02f
                            alpha = 0.97f
                            // 不设 shadowElevation（0.1.10）：graphicsLayer 没给
                            // shape 时阴影按默认矩形轮廓投，会在卡片四周多出一圈
                            // 矩形暗影、压暗底下的兄弟行；浮层只画卡片本体
                            // （continuousSurface 与原卡同款底衬，不超出卡片边界）。
                        }
                        .then(
                            // 极简（0.5.0）：浮层底衬换页面纯色 + 1dp 强线框
                            // （4dp 角），浮起靠描边不靠影；几何/手势零改动。
                            if (AppStyleSettings.isMinimal()) {
                                Modifier
                                    .background(NexioTheme.colorScheme.background)
                                    .border(
                                        1.dp,
                                        NexioTheme.colorScheme.outline,
                                        RoundedCornerShape(qdMinimalCorner()),
                                    )
                            } else {
                                Modifier.continuousSurface(pageBase, 20.dp)
                            },
                        ),
                ) {
                    TaskRow(
                        task = dragTask,
                        list = if (isInboxView) null else listById[dragTask.listId],
                        tags = dragTask.tagIds.mapNotNull { tagById[it] },
                        onToggleDone = {},
                        onClick = {},
                        courseName = dragTask.courseId?.let { courseById[it]?.name }?.let { name ->
                            qdCourseShortLabel(name)
                        },
                        courseColor = dragTask.courseId?.let { courseById[it]?.let { c -> Color(c.colorRes.toInt()) } },
                        childDone = childCounts[dragTask.id]?.first ?: 0,
                        childTotal = childCounts[dragTask.id]?.second ?: 0,
                    )
                }
            }
        }

        // 删除撤销条（4 秒内可撤销；0.3.6 起快照是整棵子树，撤销整棵恢复）
        if (deletedSnapshot.isNotEmpty()) {
            val rootTask = deletedSnapshot.first()
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 92.dp + with(density) { WindowInsets.navigationBars.getBottom(density).toDp() })
                    .clip(RoundedCornerShape(50))
                    .background(scheme.surfaceContainerHigh)
                    .padding(start = 16.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (deletedSnapshot.size > 1) {
                        "已删除「${rootTask.title}」等 ${deletedSnapshot.size} 条（含子任务）"
                    } else {
                        "已删除「${rootTask.title}」"
                    },
                    fontSize = 13.sp,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            repo.restoreTasks(deletedSnapshot)
                            deletedSnapshot = emptyList()
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("撤销", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scheme.primary)
                }
            }
        }

        // 左右滑「设置日期」：与编辑弹窗共用同一个日期面板
        QingdanDateSheet(
            show = datePanelTask != null,
            initial = datePanelTask?.let {
                QdDateSelection(
                    it.dueDate, it.dueTimeMinutes, it.reminderOffsetMinutes, it.repeatRule,
                    reminders = it.reminderOffsets,
                    startDate = it.startDate,
                    startTimeMinutes = it.startTimeMinutes,
                )
            } ?: QdDateSelection(null, null, null, ""),
            onDismiss = { datePanelTask = null },
            onConfirm = { selection ->
                datePanelTask?.let { repo.applyDateSelection(it, selection) }
                datePanelTask = null
            },
        )

        // 左右滑「移动到清单」
        MoveToListSheet(
            show = moveTask != null,
            task = moveTask,
            lists = lists,
            onDismiss = { moveTask = null },
            onPick = { target ->
                moveTask?.let { repo.moveTaskToList(it, target.id) }
                moveTask = null
            },
        )

        // 搜索框浮层（0.3.4）：贴在页面内容顶（pageTopBase + 状态栏，
        // 与列表 contentPadding 同基准），列表本体再 extraTop 让 54dp。
        // 浮现/收起走对称的展开+淡入 / 收缩+淡出；宽度随根 Box（平板
        // 已被外层限宽）自然成立。0.5.3：基准随 pageTopBase 风格感知，
        // 极简下浮层跟随内容顶一起上移，不与列表脱节。
        if (searchEnabled) {
            AnimatedVisibility(
                visible = searchActive,
                enter = expandVertically(tween(240)) + fadeIn(tween(240)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(200)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(
                        start = if (isTabletWidth()) 24.dp else 16.dp,
                        end = if (isTabletWidth()) 24.dp else 16.dp,
                        top = pageTopBase() + with(density) {
                            WindowInsets.statusBars.getTop(density).toDp()
                        },
                    ),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(scheme.surfaceContainerHigh)
                        .border(1.dp, scheme.outline.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 15.sp, color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocusRequester),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    "搜索全部任务（标题 / 备注 / 标签）",
                                    fontSize = 15.sp,
                                    color = scheme.onSurfaceVariantSummary,
                                )
                            }
                            inner()
                        },
                    )
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .clickable { searchQuery = "" }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text("清除", fontSize = 13.sp, color = scheme.onSurfaceVariantSummary)
                        }
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primary.copy(alpha = 0.12f))
                            .clickable { exitSearch() }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text("取消", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scheme.primary)
                    }
                }
            }
        }

    }
}

/** 左右滑「移动到清单」的玻璃弹窗：列出全部清单，点选即移动。 */
@Composable
private fun MoveToListSheet(
    show: Boolean,
    task: QdTask?,
    lists: List<QdList>,
    onDismiss: () -> Unit,
    onPick: (QdList) -> Unit,
) {
    // 0.1.7：与编辑/日期弹窗同款保活——show 变 false（task 同时被置空）先不卸载，
    // 用 lastTask 快照撑住画面，等 BlurBottomSheet 的 320ms 退出动画播完再移除；
    // 返回不跟手、走常规收起动画，分级返回链路不变。
    var mounted by remember { mutableStateOf(show) }
    var lastTask by remember { mutableStateOf(task) }
    LaunchedEffect(show, task) {
        if (task != null) lastTask = task
        if (show) {
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    val renderTask = task ?: lastTask
    if (!mounted || renderTask == null) return
    val scheme = NexioTheme.colorScheme
    QingdanAdaptiveSheet(
        show = show,
        title = "移动到清单",
        dimBackground = true,
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
    ) {
        // 0.3.4 高度修：原先自然高度裸 Column、无滚动无下移补偿——清单一多
        // 底部行够不着，清单少时最后一行也被容器下移量裁掉一截。改与选择
        // 清单面板同口径：可用高度 85% 封顶 + 内部滚动 + 底部补 overflow。
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = (sheetAvailableHeight() * 0.85f).coerceAtLeast(0.dp))
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 18.dp + sheetBottomOverflow()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            lists.forEach { list ->
                val current = list.id == renderTask.listId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (current) scheme.primary.copy(alpha = 0.12f)
                            else scheme.surfaceContainerHigh,
                        )
                        .clickable(enabled = !current) { onPick(list) }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(list.color)))
                    Spacer(Modifier.width(10.dp))
                    Text(list.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    if (current) {
                        Text("当前清单", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                    }
                }
            }
        }
    }
}
// ── 清单页 ───────────────────────────────────────────────

@Composable
fun ListsPage(
    repo: QingdanRepo,
    lists: List<QdList>,
    tasks: List<QdTask>,
    onOpenList: (QdList) -> Unit,
    /** 壳层统一顶栏的共享折叠行为（0.2.3 界面统一）。 */
    topBarScrollBehavior: com.haooz.nexioui.topappbar.SharedScrollBehavior? = null,
    /** 文件夹（0.3.6）：两级结构「文件夹 → 清单」，本页按文件夹分组展示。 */
    folders: List<QdFolder> = emptyList(),
    onCreateFolder: (String) -> Unit = {},
    onEditFolder: (QdFolder) -> Unit = {},
    /** 路由整页形态（0.4.2）：同 MinePage 的 docSkeleton，页签内嵌浮层保持 false。 */
    docSkeleton: Boolean = false,
) {
    var newName by remember { mutableStateOf("") }
    var newColor by remember { mutableIntStateOf(QdPalette.defaultListColor) }
    var newFolderName by remember { mutableStateOf("") }
    val scheme = NexioTheme.colorScheme
    val folderById = remember(folders) { folders.associateBy { it.id } }

    /** 有效归属：folder_id 指向已不存在的文件夹时按未归类处理（防御，不丢行）。 */
    fun effectiveFolderId(list: QdList): String? = list.folderId?.takeIf { it in folderById }

    /**
     * 分组显示序（0.3.6）：文件夹按其 sort_order 在前（组内保持清单自身
     * 顺序），未归类垫底。localLists 恒持这个序，拖动下标数学才不用换算；
     * 拖动只在同组内换位（onDrag 里钳制），改归属走编辑面板。
     */
    fun groupedOrder(source: List<QdList>): List<QdList> {
        val byFolder = source.groupBy { effectiveFolderId(it) }
        return buildList {
            folders.forEach { folder -> addAll(byFolder[folder.id].orEmpty()) }
            addAll(byFolder[null].orEmpty())
        }
    }

    // ── 管理补齐（0.3.2）：拖动排序 + 编辑（改名/改色/删除）──
    // 拖动排序：本地顺序在拖动中先行（被拖行手写 translation、兄弟行 animateItem
    // 让位），松手才把最终顺序交给 Repo 落库；数据流回来时顺序已一致，不跳。
    var localLists by remember { mutableStateOf(groupedOrder(lists)) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var dragCurrentIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var slotPx by remember { mutableFloatStateOf(0f) }
    // 长按拖动松手后 clickable 还会补发一次 onClick，用这个标志吞掉那一次
    var suppressOpen by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<QdList?>(null) }
    LaunchedEffect(lists, folders) {
        if (draggingId == null) localLists = groupedOrder(lists)
    }
    val spacingPx = with(LocalDensity.current) { 10.dp.toPx() }

    LazyColumn(
        pageModifier().then(
            if (topBarScrollBehavior != null) {
                if (docSkeleton) {
                    Modifier
                        .collapsibleTopInset(topBarScrollBehavior)
                        .nestedScroll(topBarScrollBehavior.nestedScrollConnection)
                } else {
                    Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection)
                }
            } else {
                Modifier
            },
        ),
        contentPadding = if (docSkeleton) qingdanDocPadding(hasSmallTitle = false) else pageContentPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = draggingId == null,
    ) {
        item {
            Text(
                "点按打开清单 · 长按拖动排序（文件夹组内）· 「编辑」里改名、改颜色、改文件夹或删除",
                fontSize = 12.sp, color = scheme.onSurfaceVariantSummary,
            )
        }
        localLists.forEachIndexed { index, list ->
            // 文件夹分组标题行（0.3.6）：仅当存在文件夹时出现；未归类组在最后
            val groupKey = effectiveFolderId(list)
            val prevGroupKey = localLists.getOrNull(index - 1)?.let { effectiveFolderId(it) }
            if (folders.isNotEmpty() && groupKey != prevGroupKey) {
                item(key = "folder-header-${groupKey ?: "none"}") {
                    Row(
                        Modifier.fillMaxWidth().padding(top = if (index == 0) 2.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            groupKey?.let { folderById[it]?.name } ?: "未归类",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariantSummary,
                            modifier = Modifier.weight(1f),
                        )
                        if (groupKey != null) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(scheme.surfaceContainerHigh)
                                    .clickable {
                                        folderById[groupKey]?.let { onEditFolder(it) }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Text("编辑", fontSize = 12.sp, color = scheme.onSurface)
                            }
                        }
                    }
                }
            }
            item(key = list.id) {
            val listTasks = tasks.filter { it.listId == list.id }
            val open = listTasks.count { !it.done }
            val isDragging = draggingId == list.id
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isDragging) Modifier else Modifier.animateItem())
                    .zIndex(if (isDragging) 1f else 0f)
                    .onSizeChanged { size ->
                        if (size.height > 0) slotPx = size.height + spacingPx
                    }
                    .graphicsLayer {
                        if (isDragging && slotPx > 0f) {
                            translationY =
                                dragOffsetPx - (dragCurrentIndex - dragStartIndex) * slotPx
                        }
                    }
                    .pointerInput(list.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                // 下标按下时现查：itemsIndexed 的捕获下标在
                                // 重排后会过期，本地顺序才是准的
                                val idx = localLists.indexOfFirst { it.id == list.id }
                                if (idx >= 0) {
                                    draggingId = list.id
                                    dragStartIndex = idx
                                    dragCurrentIndex = idx
                                    dragOffsetPx = 0f
                                    suppressOpen = true
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (draggingId == list.id && slotPx > 0f) {
                                    dragOffsetPx += dragAmount.y
                                    val steps = (dragOffsetPx / slotPx).roundToInt()
                                    // 文件夹组内钳制（0.3.6）：拖动不许跨组，
                                    // 改归属走编辑面板的「所属文件夹」
                                    val groupKey = effectiveFolderId(list)
                                    val groupIndices = localLists.indices.filter {
                                        effectiveFolderId(localLists[it]) == groupKey
                                    }
                                    val target = (dragStartIndex + steps)
                                        .coerceIn(
                                            groupIndices.firstOrNull() ?: 0,
                                            groupIndices.lastOrNull() ?: localLists.lastIndex,
                                        )
                                    if (target != dragCurrentIndex) {
                                        localLists = localLists.toMutableList().also {
                                            val moved = it.removeAt(dragCurrentIndex)
                                            it.add(target, moved)
                                        }
                                        dragCurrentIndex = target
                                    }
                                }
                            },
                            onDragEnd = {
                                if (draggingId == list.id) {
                                    if (localLists.map { it.id } != lists.map { it.id }) {
                                        repo.reorderLists(localLists.map { it.id })
                                    }
                                    draggingId = null
                                }
                            },
                            onDragCancel = {
                                if (draggingId == list.id) {
                                    localLists = groupedOrder(lists)
                                    draggingId = null
                                }
                            },
                        )
                    }
                    .clickable {
                        if (suppressOpen) {
                            suppressOpen = false
                        } else {
                            onOpenList(list)
                        }
                    },
                colors = CardDefaults.defaultColors(Color(list.color).copy(alpha = 0.16f), scheme.onSurface),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 清单图标（0.4.4）：设了图标显示图标，未设回落颜色点（旧版一致）
                    // 极简（0.5.0，§3.12）：图标收进 1dp 弱线方框、色点缩到
                    // 配额内的 5dp——清单色在极简下只以点/框出现，不成面。
                    if (qdMinimal()) {
                        Box(
                            Modifier
                                .size(26.dp)
                                .border(
                                    1.dp,
                                    rememberQdMinimalPalette().hairline,
                                    RoundedCornerShape(qdMinimalCorner()),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!list.icon.isNullOrEmpty()) {
                                Text(list.icon, fontSize = 15.sp)
                            } else {
                                Box(
                                    Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(Color(list.color)),
                                )
                            }
                        }
                    } else if (!list.icon.isNullOrEmpty()) {
                        Text(list.icon, fontSize = 18.sp)
                    } else {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(Color(list.color)))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(list.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(
                        // 所属文件夹（0.3.6）：有归属时行尾信息带上文件夹名
                        buildString {
                            folderById[list.folderId]?.let { append(it.name).append(" · ") }
                            if (open > 0) append("$open 待办 · ")
                            append("共 ${listTasks.size}")
                        },
                        fontSize = 12.sp, color = scheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.surfaceContainerHigh)
                            .clickable { editingList = list }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text("编辑", fontSize = 12.sp, color = scheme.onSurface)
                    }
                }
            }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("新建清单", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    // 0.1.4：原 material3 OutlinedTextField 在本页首次组合时崩溃
                    // （ClassCastException: OutlinedTextFieldDefaults$… cannot be cast to
                    // foundation Style$Companion，material3 1.5.0-alpha19 与 foundation
                    // Style 系统不兼容）。换成与编辑弹窗一致的自绘 BasicTextField 输入框。
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.surface)
                            .border(1.dp, scheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    ) {
                        BasicTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 15.sp, color = scheme.onSurface),
                            cursorBrush = SolidColor(scheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (newName.isEmpty()) {
                                    Text("清单名称", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                                }
                                inner()
                            },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QdPalette.colors.forEach { c ->
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .then(
                                        if (c == newColor) Modifier.border(2.dp, scheme.onSurface, CircleShape) else Modifier,
                                    )
                                    .clickable { newColor = c },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (newName.isBlank()) scheme.surfaceContainer else scheme.primary)
                            .clickable(enabled = newName.isNotBlank()) {
                                repo.addList(newName.trim(), newColor)
                                newName = ""
                            }
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Text("添加", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
                    }
                }
            }
        }
        // 新建文件夹（0.3.6）：与新建清单同款卡片；文件夹只装清单不装任务，
        // 建好后在清单编辑面板里把清单归进去，或在分组标题行「编辑」里管理。
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("新建文件夹", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.surface)
                            .border(1.dp, scheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    ) {
                        BasicTextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 15.sp, color = scheme.onSurface),
                            cursorBrush = SolidColor(scheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (newFolderName.isEmpty()) {
                                    Text("文件夹名称（如：学习、生活）", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                                }
                                inner()
                            },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (newFolderName.isBlank()) scheme.surfaceContainer else scheme.primary)
                            .clickable(enabled = newFolderName.isNotBlank()) {
                                onCreateFolder(newFolderName.trim())
                                newFolderName = ""
                            }
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Text("添加", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
                    }
                }
            }
        }
    }

    // 清单编辑弹窗（0.3.2）：改名 / 改颜色 / 删除（带确认）
    ListEditSheet(
        list = editingList,
        taskCount = editingList?.let { current ->
            tasks.count { it.listId == current.id }
        } ?: 0,
        onDismiss = { editingList = null },
        onSave = { updated ->
            repo.updateList(updated)
            editingList = null
        },
        onDelete = { target ->
            repo.deleteList(target)
            editingList = null
        },
        folders = folders,
    )
}

/**
 * 清单编辑弹窗（0.3.2）：与课程关联页同款 BlurBottomSheet（✕ 取消 / ✓ 保存）。
 * 内容：名称输入（自绘框，与新建清单卡同款，避开 material3 输入框的既往崩溃）、
 * 粉彩色板选色、任务数信息；底部是删除区——先点「删除清单」再进入确认态，
 * 确认文案把数据层既定规则说清：qd_task.list_id 是 ON DELETE CASCADE，
 * 删清单会连带删掉其下全部任务，不做「转移到收集箱」之类的新规则。
 */
@Composable
private fun ListEditSheet(
    list: QdList?,
    taskCount: Int,
    onDismiss: () -> Unit,
    onSave: (QdList) -> Unit,
    onDelete: (QdList) -> Unit,
    /** 文件夹候选（0.3.6）：「所属文件夹」单选（未归类 + 各文件夹）。 */
    folders: List<QdFolder> = emptyList(),
) {
    // 与移动/筛选弹窗同款保活：list 置空后先不卸载，用快照撑住退出动画；
    // session 在每次打开新清单时 +1，字段状态以它做 key 全新初始化。
    var mounted by remember { mutableStateOf(list != null) }
    var lastList by remember { mutableStateOf(list) }
    var session by remember { mutableIntStateOf(0) }
    LaunchedEffect(list) {
        if (list != null) {
            lastList = list
            session++
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    val renderList = lastList
    if (!mounted || renderList == null) return
    val scheme = NexioTheme.colorScheme
    var name by remember(session) { mutableStateOf(renderList.name) }
    var color by remember(session) { mutableIntStateOf(renderList.color) }
    var folderId by remember(session) { mutableStateOf(renderList.folderId) }
    // 图标与背景色（0.4.4）：null = 无图标（行首回落颜色点）/ 无背景
    var icon by remember(session) { mutableStateOf(renderList.icon) }
    var bgColor by remember(session) { mutableStateOf(renderList.bgColor) }
    var confirmingDelete by remember(session) { mutableStateOf(false) }

    QingdanAdaptiveSheet(
        show = list != null,
        title = "编辑清单",
        dimBackground = true,
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
        startAction = {
            Box(
                Modifier
                    .padding(start = 18.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", fontSize = 15.sp, color = scheme.onSurface)
            }
        },
        endAction = {
            Box(
                Modifier
                    .padding(end = 18.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (name.isBlank()) scheme.surfaceContainer else scheme.primary)
                    .clickable(enabled = name.isNotBlank()) {
                        onSave(
                            renderList.copy(
                                name = name.trim(),
                                color = color,
                                folderId = folderId,
                                icon = icon,
                                bgColor = bgColor,
                            ),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scheme.onPrimary)
            }
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                // 0.3.4 高度修（用户截图实锤）：原底 padding 只有 20dp、没补
                // 容器下移量（状态栏 + 5dp），删除区整段落在屏幕外、必须上拖
                // 才够得着。内容本身是短面板、自然高度即全高，补齐 overflow
                // 后默认打开即完整显示，删除/确认不用拖。
                // 0.4.4：加了图标/背景两段后内容变高，补 85% 上限 + 滚动兜底
                // （同 QingdanListPickSheet 口径），矮屏不裁切。
                .heightIn(max = sheetAvailableHeight() * 0.85f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 18.dp + sheetBottomOverflow()),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surface)
                    .border(1.dp, scheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 15.sp, color = scheme.onSurface),
                    cursorBrush = SolidColor(scheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (name.isEmpty()) {
                            Text("清单名称", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                        }
                        inner()
                    },
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QdPalette.colors.forEach { c ->
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .then(
                                if (c == color) Modifier.border(2.dp, scheme.onSurface, CircleShape) else Modifier,
                            )
                            .clickable { color = c },
                    )
                }
            }
            // 图标（0.4.4）：一排常用 emoji + 无图标；选中后切换面板/全部
            // 清单页/顶栏标题都以它替代颜色点。随 ✓ 保存。
            Spacer(Modifier.height(14.dp))
            Text("图标", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val noIconSelected = icon.isNullOrEmpty()
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (noIconSelected) scheme.primary.copy(alpha = 0.16f)
                            else scheme.surfaceContainerHigh,
                        )
                        .then(
                            if (noIconSelected) {
                                Modifier.border(1.dp, scheme.primary, RoundedCornerShape(50))
                            } else {
                                Modifier
                            },
                        )
                        .clickable { icon = null }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        "无图标",
                        fontSize = 12.5.sp,
                        color = if (noIconSelected) scheme.primary else scheme.onSurface,
                    )
                }
                QD_LIST_ICON_CHOICES.forEach { emoji ->
                    val selected = icon == emoji
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) scheme.primary.copy(alpha = 0.16f)
                                else scheme.surfaceContainerHigh,
                            )
                            .then(
                                if (selected) {
                                    Modifier.border(1.dp, scheme.primary, CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { icon = emoji },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(emoji, fontSize = 16.sp)
                    }
                }
            }
            // 背景色（0.4.4）：与清单自身颜色分开的一套选择——作用于清单页
            // 顶部区域的淡色渐变衬底；「无」= 不绘制（旧清单默认即此）。
            Spacer(Modifier.height(14.dp))
            Text("背景色（清单页顶部衬底）", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (bgColor == null) scheme.primary.copy(alpha = 0.16f)
                            else scheme.surfaceContainerHigh,
                        )
                        .then(
                            if (bgColor == null) {
                                Modifier.border(1.dp, scheme.primary, RoundedCornerShape(50))
                            } else {
                                Modifier
                            },
                        )
                        .clickable { bgColor = null }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        "无背景",
                        fontSize = 12.5.sp,
                        color = if (bgColor == null) scheme.primary else scheme.onSurface,
                    )
                }
                QdPalette.colors.forEach { c ->
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(c).copy(alpha = 0.45f))
                            .then(
                                if (c == bgColor) Modifier.border(2.dp, scheme.onSurface, CircleShape) else Modifier,
                            )
                            .clickable { bgColor = c },
                    )
                }
            }
            // 所属文件夹（0.3.6）：单选 chips——未归类 + 各文件夹，点选即定，
            // 随 ✓ 一起保存；没有文件夹时整段不显示（页面与旧版一致）
            if (folders.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("所属文件夹", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val options: List<Pair<String?, String>> =
                        listOf(null to "未归类") + folders.map { it.id to it.name }
                    options.forEach { (id, label) ->
                        val selected = folderId == id
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (selected) scheme.primary.copy(alpha = 0.16f)
                                    else scheme.surfaceContainerHigh,
                                )
                                .then(
                                    if (selected) {
                                        Modifier.border(1.dp, scheme.primary, RoundedCornerShape(50))
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { folderId = id }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                label,
                                fontSize = 12.5.sp,
                                color = if (selected) scheme.primary else scheme.onSurface,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "共 $taskCount 个任务",
                fontSize = 12.sp, color = scheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(18.dp))
            if (!confirmingDelete) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scheme.error.copy(alpha = 0.12f))
                        .clickable { confirmingDelete = true }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text("删除清单", fontSize = 13.sp, color = scheme.error)
                }
            } else {
                Text(
                    if (taskCount > 0) {
                        "删除「${renderList.name}」后，其下的 $taskCount 个任务将一并删除，不可撤销。"
                    } else {
                        "删除「${renderList.name}」？不可撤销。"
                    },
                    fontSize = 13.sp, color = scheme.error,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.error)
                            .clickable { onDelete(renderList) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text("确认删除", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.surfaceContainerHigh)
                            .clickable { confirmingDelete = false }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text("取消", fontSize = 13.sp, color = scheme.onSurface)
                    }
                }
            }
        }
    }
}

// ── 专注页 ───────────────────────────────────────────────

@Composable
fun FocusPage(
    repo: QingdanRepo? = null,
    scrollBehavior: com.haooz.nexioui.topappbar.SharedScrollBehavior? = null,
    /** 路由整页形态（0.4.2）：顶部让位走原版文档页骨架；旧壳调用保持 false。 */
    docSkeleton: Boolean = false,
) {
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    val focusRepo = repo ?: remember { QingdanRepo(context) }
    var modeMinutes by remember { mutableIntStateOf(25) }
    var remaining by remember { mutableIntStateOf(25 * 60) }
    var running by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    // 专注统计（0.4.0）：经通知「专注」动作/编辑页进来时桥里带着任务 id，
    // 本页打开时领走；一轮自然跑完落一条 qd_focus_session（中途重置不记）
    val focusTaskId = remember {
        QingdanMenuBridge.focusTaskId.also { QingdanMenuBridge.focusTaskId = null }
    }
    var sessionStartMs by remember { mutableStateOf<Long?>(null) }

    // 专注环境音（0.5.1）：与会话绑定——开始自动播、暂停停在原处（继续
    // 从原处接）、整轮完成/重置释放、切声音即时换缓冲；页面离开释放，
    // 不残留播放。落库口径不变（仍只有整轮完成才记 session）。
    val noisePlayer = remember { QdNoisePlayer() }
    val noiseKind = QdFocusNoiseSettings.kind
    DisposableEffect(Unit) {
        onDispose { noisePlayer.stop() }
    }
    LaunchedEffect(running, noiseKind) {
        if (running) {
            if (noiseKind == QdNoiseKind.NONE) {
                noisePlayer.stop()
            } else {
                noisePlayer.start(noiseKind)
            }
        } else {
            noisePlayer.pause()
        }
    }
    LaunchedEffect(finished) {
        if (finished) noisePlayer.stop()
    }

    LaunchedEffect(running, modeMinutes) {
        if (!running) return@LaunchedEffect
        while (remaining > 0 && running) {
            delay(1000)
            remaining -= 1
        }
        if (remaining == 0) {
            running = false
            finished = true
            sessionStartMs?.let { started ->
                focusRepo.recordFocusSession(focusTaskId, started, modeMinutes * 60)
                sessionStartMs = null
            }
        }
    }

    val density = LocalDensity.current
    val topPad = if (docSkeleton) {
        qingdanDocTopPadding(hasSmallTitle = false)
    } else {
        PAGE_TOP_PADDING + with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    }
    val bottomPad = PAGE_BOTTOM_PADDING + with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }

    val total = modeMinutes * 60
    val fraction = if (total == 0) 0f else remaining.toFloat() / total.toFloat()

    Column(
        pageModifier()
            .then(
                if (docSkeleton && scrollBehavior != null) {
                    Modifier.collapsibleTopInset(scrollBehavior)
                } else {
                    Modifier
                },
            )
            .padding(top = topPad, bottom = bottomPad, start = 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(25 to "专注 25", 5 to "休息 5", 50 to "专注 50").forEach { (minutes, label) ->
                val activeMode = modeMinutes == minutes
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (activeMode) scheme.primary else scheme.surfaceContainerHigh)
                        .clickable {
                            modeMinutes = minutes
                            remaining = minutes * 60
                            running = false
                            finished = false
                            noisePlayer.stop()
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (activeMode) scheme.onPrimary else scheme.onSurface)
                }
            }
        }
        Spacer(Modifier.height(36.dp))
        Box(Modifier.size(230.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(color = scheme.surfaceContainerHigh, style = Stroke(width = 12.dp.toPx()))
                drawArc(
                    color = scheme.primary,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // 极简（0.5.4）：计时大数字走方点像素字（5×7 字模查表绘制，
                // 逐秒变化也只是重画方格，尺寸恒定、无闪烁无抖动）。
                if (qdMinimal()) {
                    PixelText(
                        text = "%02d:%02d".format(remaining / 60, remaining % 60),
                        color = scheme.onSurface,
                        fontSize = 42.sp,
                    )
                } else {
                    Text(
                        "%02d:%02d".format(remaining / 60, remaining % 60),
                        fontSize = 44.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface,
                    )
                }
                Text(
                    when {
                        finished -> "完成啦"
                        running -> "专注中…"
                        else -> "番茄钟"
                    },
                    fontSize = 13.sp, color = scheme.onSurfaceVariantSummary,
                )
            }
        }
        Spacer(Modifier.height(36.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(scheme.primary)
                    .clickable {
                        if (finished) {
                            remaining = total
                            finished = false
                        }
                        if (!running && sessionStartMs == null) {
                            sessionStartMs = System.currentTimeMillis()
                        }
                        running = !running
                    }
                    .padding(horizontal = 30.dp, vertical = 12.dp),
            ) {
                Text(if (running) "暂停" else if (finished) "再来一轮" else "开始", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(scheme.surfaceContainerHigh)
                    .clickable {
                        running = false
                        finished = false
                        remaining = total
                        // 中途重置 = 本轮不落统计（0.4.0 口径）
                        sessionStartMs = null
                        noisePlayer.stop()
                    }
                    .padding(horizontal = 30.dp, vertical = 12.dp),
            ) {
                Text("重置", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            }
        }
        // 环境音选择（0.5.1）：四档单选，选中即落盘记上次选择；
        // 专注跑动中切换即时换声（走上面的 LaunchedEffect）。
        Spacer(Modifier.height(30.dp))
        Text("环境音", fontSize = 12.5.sp, color = scheme.onSurfaceVariantSummary)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QdNoiseKind.entries.forEach { kind ->
                val active = noiseKind == kind
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) scheme.primary else scheme.surfaceContainerHigh)
                        .clickable { QdFocusNoiseSettings.updateKind(kind) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        kind.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (active) scheme.onPrimary else scheme.onSurface,
                    )
                }
            }
        }
    }
}

// ── 我的页 ───────────────────────────────────────────────

/** 「我的」页导航行（0.4.0 抽出）：标题 + 右侧小字说明 + ›。[statusColor] 非空时在说明前加一个状态点。 */
@Composable
private fun MineNavRow(title: String, note: String, onClick: () -> Unit, statusColor: Color? = null) {
    val scheme = NexioTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (statusColor != null) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(statusColor))
            Spacer(Modifier.width(6.dp))
        }
        Text(note, fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
        Spacer(Modifier.width(6.dp))
        Text("›", fontSize = 16.sp, color = scheme.onSurfaceVariantSummary)
    }
}

/** 「我的」页迷你习惯卡数据（IA Step 1）。 */
data class MineHabitCard(
    val todayDone: Int,
    val todayTotal: Int,
    /** 近 7 天（含今天）每天是否至少打过一次卡。 */
    val week: List<Boolean>,
    /** 最近两个倒数/纪念日：(名称, 天数)。天数可为负（已过）。 */
    val upcoming: List<Pair<String, Int>>,
)

/** 从仓库三份数据算迷你卡（供 QingdanMineRoute 调用）。 */
internal fun buildMineHabitCard(
    habits: List<QdHabit>,
    checkins: Set<Pair<String, Long>>,
    countdowns: List<QdCountdown>,
    today: LocalDate = LocalDate.now(),
): MineHabitCard {
    val todayEpoch = today.toEpochDay()
    val todayDone = habits.count { (it.id to todayEpoch) in checkins }
    val week = (6 downTo 0).map { back ->
        val day = todayEpoch - back
        habits.any { (it.id to day) in checkins }
    }
    val upcoming = countdowns
        .map { cd -> cd.name to qdCountdownDays(cd, today) }
        .sortedBy { it.second }
        .take(2)
    return MineHabitCard(todayDone, habits.size, week, upcoming)
}

@Composable
private fun HabitMineCard(card: MineHabitCard, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("习惯", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                Text(
                    "今日 ${card.todayDone}/${card.todayTotal}",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f),
                )
                Text("›", fontSize = 16.sp, color = scheme.onSurfaceVariantSummary)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                card.week.forEach { done ->
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (done) scheme.primary else scheme.surface),
                    )
                }
            }
            if (card.upcoming.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    card.upcoming.joinToString("  ·  ") { (name, days) -> "$name ${mineCountdownLabel(days)}" },
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

private fun mineCountdownLabel(days: Int): String = when {
    days == 0 -> "今天"
    days > 0 -> "${days}天后"
    else -> "已过${-days}天"
}

@Composable
fun MinePage(
    lists: List<QdList>,
    tasks: List<QdTask>,
    tags: List<QdTag>,
    onOpenAppearance: () -> Unit,
    onOpenSettings: () -> Unit,
    /** 壳层统一顶栏的共享折叠行为（0.2.3 界面统一）。 */
    topBarScrollBehavior: com.haooz.nexioui.topappbar.SharedScrollBehavior? = null,
    /** 搬家阶段 0 临时入口：打开原版宿主预览（非空才渲染这一行，验收后去留再议）。 */
    onOpenHostPreview: (() -> Unit)? = null,
    /**
     * 路由整页形态（0.4.2）：true 时顶部让位走原版文档页骨架
     * （qingdanDocPadding + collapsibleTopInset），取代旧壳时代的
     * pageContentPadding 魔数；内嵌/旧壳调用保持 false 走旧口径。
     */
    docSkeleton: Boolean = false,
    /** 清单设置入口（0.4.2 融合进原版设置体系的新页，非空才渲染）。 */
    onOpenQingdanSettings: (() -> Unit)? = null,
    // ── 0.4.0 新增入口（全部可空，旧调用点不传即不渲染）──
    /** 成就值卡片数据（完成任务/打卡/专注算分，规则见 QingdanExtraPages）。 */
    achievement: QdAchievement? = null,
    onOpenHabits: (() -> Unit)? = null,
    onOpenTemplates: (() -> Unit)? = null,
    onOpenStats: (() -> Unit)? = null,
    trashCount: Int = 0,
    onOpenTrash: (() -> Unit)? = null,
    /** 任务提醒总开关（QdReminderSettings）与精确闹钟授权状态。 */
    reminderEnabled: Boolean = true,
    onToggleReminder: ((Boolean) -> Unit)? = null,
    exactAlarmAllowed: Boolean = true,
    onOpenExactAlarmSettings: (() -> Unit)? = null,
    onOpenDataManagement: (() -> Unit)? = null,
    onOpenEdu: (() -> Unit)? = null,
    /** 洗澡（0.6.3）：趣智校园 · 余额/设备/用水状态（只读，不开阀）。 */
    onOpenShower: (() -> Unit)? = null,
    /** 首页组件管理（IA Step 2）：选择首页显示哪些卡片 + 排序。 */
    onOpenHomeCards: (() -> Unit)? = null,
    // ── IA Step 1：入口带状态（可空，旧调用点不传即走原静态文案）──
    /** 习惯/倒数日迷你卡数据（今日完成度 + 近7天热力 + 最近两个日子）。 */
    habitCard: MineHabitCard? = null,
    /** 洗澡行状态文案（如「已绑定 1 台水表」「用水进行中」「未登录」）。 */
    showerStatus: String? = null,
    /** 洗澡是否有可用状态（决定状态点颜色）。 */
    showerActive: Boolean = false,
    /** 教务行状态文案（如「已同步 12-05 21:30」「未登录」）。 */
    eduStatus: String? = null,
    /** 教务是否已有本地同步数据（决定状态点颜色）。 */
    eduSynced: Boolean = false,
) {
    val scheme = NexioTheme.colorScheme
    val router = LocalAppRouter.current
    val profileContext = LocalContext.current
    // 首次使用处加载用户资料（昵称 + 头像）。
    LaunchedEffect(Unit) { UserProfile.load(profileContext) }
    var showAbout by remember { mutableStateOf(false) }
    LazyColumn(
        pageModifier().then(
            if (topBarScrollBehavior != null) {
                if (docSkeleton) {
                    Modifier
                        .collapsibleTopInset(topBarScrollBehavior)
                        .nestedScroll(topBarScrollBehavior.nestedScrollConnection)
                } else {
                    Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection)
                }
            } else {
                Modifier
            },
        ),
        contentPadding = if (docSkeleton) qingdanDocPadding(hasSmallTitle = false) else pageContentPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(scheme.primary.copy(alpha = 0.14f), scheme.onSurface),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { router.navigate(AppRoute.ProfileEdit) }
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(size = 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(UserProfile.nickname, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("有事 · v${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                    }
                    Text(
                        "编辑",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "清单" to lists.size.toString(),
                    "任务" to tasks.size.toString(),
                    "已完成" to tasks.count { it.done }.toString(),
                    "标签" to tags.size.toString(),
                ).forEach { (label, value) ->
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
                    ) {
                        Column(
                            Modifier.padding(vertical = 12.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(value, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text(label, fontSize = 11.sp, color = scheme.onSurfaceVariantSummary)
                        }
                    }
                }
            }
        }
        // 成就值卡片（0.4.0）：积分 + 等级 + 距下一级差额，点进专注统计页看明细
        if (achievement != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().then(
                        if (onOpenStats != null) Modifier.clickable(onClick = onOpenStats) else Modifier,
                    ),
                    colors = CardDefaults.defaultColors(scheme.primary.copy(alpha = 0.14f), scheme.onSurface),
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("成就值 · Lv${achievement.level}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (achievement.nextAt != null) {
                                    "距 Lv${achievement.level + 1} 还差 ${achievement.nextAt - achievement.points} 分"
                                } else {
                                    "已达最高等级"
                                },
                                fontSize = 11.5.sp,
                                color = scheme.onSurfaceVariantSummary,
                            )
                        }
                        Text("${achievement.points} 分", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                    }
                }
            }
        }
        // 工具与数据（0.4.0）：习惯/模板/统计/垃圾桶/任务提醒/备份六组入口
        if (onOpenHabits != null || onOpenTemplates != null || onOpenTrash != null ||
            onToggleReminder != null || onOpenDataManagement != null || onOpenEdu != null ||
            onOpenShower != null
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
                ) {
                    Column {
                        if (onOpenHabits != null) {
                            if (habitCard != null) {
                                HabitMineCard(habitCard, onOpenHabits)
                            } else {
                                MineNavRow("习惯与倒数日", "打卡 · 热力图 · 倒数纪念日", onOpenHabits)
                            }
                        }
                        if (onOpenTemplates != null) {
                            MineNavRow("任务模板", "从模板一键新建任务", onOpenTemplates)
                        }
                        if (onOpenStats != null) {
                            MineNavRow("专注统计", "今日/本周专注 · 近 7 天", onOpenStats)
                        }
                        if (onOpenTrash != null) {
                            MineNavRow("垃圾桶", if (trashCount > 0) "$trashCount 个待处理 · 30 天自动清" else "空的", onOpenTrash)
                        }
                        if (onToggleReminder != null) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("任务提醒", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        "到点弹通知（完成/稍后/忽略/专注）",
                                        fontSize = 12.sp,
                                        color = scheme.onSurfaceVariantSummary,
                                    )
                                }
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (reminderEnabled) scheme.primary else scheme.surface)
                                        .clickable { onToggleReminder(!reminderEnabled) }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        if (reminderEnabled) "已开" else "开启",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (reminderEnabled) scheme.onPrimary else scheme.onSurface,
                                    )
                                }
                            }
                            if (reminderEnabled && !exactAlarmAllowed && onOpenExactAlarmSettings != null) {
                                Row(
                                    Modifier.fillMaxWidth().clickable(onClick = onOpenExactAlarmSettings)
                                        .padding(horizontal = 16.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("精确闹钟未授权", fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                    Text("提醒可能延后 · 去开启", fontSize = 12.sp, color = scheme.error)
                                    Spacer(Modifier.width(6.dp))
                                    Text("›", fontSize = 16.sp, color = scheme.onSurfaceVariantSummary)
                                }
                            }
                        }
                        if (onOpenDataManagement != null) {
                            MineNavRow("数据管理", "全量备份 · 导入恢复 · 自动备份", onOpenDataManagement)
                        }
                        // 0.7.0：教务服务在「设置区」恢复为单一入口（其内已含会话管理与
                        // 教务实验室）；洗澡只在校园页出现，这里不重复列。
                        if (onOpenEdu != null) {
                            MineNavRow(
                                "教务服务",
                                eduStatus ?: "临沂大学 · 成绩查询 · 会话管理",
                                onOpenEdu,
                                statusColor = if (eduSynced) NexioTheme.colorScheme.primary else null,
                            )
                        }

                    }
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable(onClick = onOpenAppearance).padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("外观", fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("原版偏好 · 材质/主题/莫奈取色", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                        Spacer(Modifier.width(6.dp))
                        Text("›", fontSize = 16.sp, color = scheme.onSurfaceVariantSummary)
                    }
                    if (onOpenQingdanSettings != null) {
                        Row(
                            Modifier.fillMaxWidth().clickable(onClick = onOpenQingdanSettings).padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("清单设置", fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text("任务提醒 · 滑动操作 · 底栏手势", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                            Spacer(Modifier.width(6.dp))
                            Text("›", fontSize = 16.sp, color = scheme.onSurfaceVariantSummary)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable(onClick = onOpenSettings).padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("课表与提醒设置", fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("原版设置 · 学期/节次/提醒/导入", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                        Spacer(Modifier.width(6.dp))
                        Text("›", fontSize = 16.sp, color = scheme.onSurfaceVariantSummary)
                    }
                    if (onOpenHostPreview != null) {
                        Row(
                            Modifier.fillMaxWidth().clickable(onClick = onOpenHostPreview).padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("新家预览（原版宿主）", fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text("搬家验收 · 临时入口", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                            Spacer(Modifier.width(6.dp))
                            Text("›", fontSize = 16.sp, color = scheme.onSurfaceVariantSummary)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable { showAbout = !showAbout }.padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("关于", fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("›", fontSize = 16.sp, color = scheme.onSurfaceVariantSummary)
                    }
                    if (showAbout) {
                        Text(
                            "有事 v${BuildConfig.VERSION_NAME} —— 基于 NexioSchedule（AGPL-3.0）改造的课表与清单应用，数据只存在本机。本版：⑤编辑页体验收口：「···」面板补开合动画（右下角弹出、收起淡出）；「添加子任务」不再点了没反应——子任务面板顶部有输入框，回车/点「添加」就地建子任务，父任务还没保存的会先自动存下来；底部工具栏改为真常驻：整卡高度与下移量统一补偿，开「···」不再改变卡片几何、工具栏不再被推下屏幕或闪现；两档手势（上滑展开/下滑收回）去掉防抖丢事件的毛病，快速反向滑不会被吞；整页态的返回箭头改为渐显渐隐，不再突然出现；极简深色下弹窗（含设置页「界面风格」）底色改用极简色板，文字看得清；开关的关态轨道加了对比度，「开着还是关着」一眼可辨；今日页「当日任务」标题与计数同基线对齐，并显示「N 待办 / M 项」。本版之前：①教务服务（临沂大学正方 V9）：「我的」与设置页新增「教务服务」入口——教务 hub 本版实装成绩查询：按学期分组，筛选学年/学期/课程标记，成绩原样直显（绩点只用系统返回值、不自算），不合格标红、补考/重修及格标蓝；接口取全部分页，结果本地缓存可离线看；考试信息/空闲教室/体测成绩为占位（即将推出）。教务账号在账号页本机录入，Keystore 加密、独立存储、永不进备份包；会话过期可自动登录（先 WebVPN 后正方，每段只自动提交一次防锁号，遇验证码转前台由你补一步）。②全量备份与数据管理：新增「数据管理」页（设置页与我的页都有入口）——一份备份包装下清单全部数据 + 课表 + 设置（外观/节假日/清单偏好）+ 附件原文件，包里另附人能直接看的「备份说明.md」（任务按清单分组带勾选与备注全文、课表按星期铺开）和机器可读的计数清单；导出可另存为或系统分享；导入先看预览（备份时间/各类计数/是否含课表）再确认，任何覆盖导入前自动给当前数据拍快照存应用内（保留 3 份），导错了在本页一键回滚；自动备份默认关，在数据页选一次文件夹后开启，打开 App 距上次满 24 小时自动备一份、保留最近 7 份轮转；WebDAV 密码与教务凭据从不进备份包。旧版（v0.5.7 及更早）的清单备份包仍可导入。③编辑页按滴答实拍对齐：头部左是清单选择、右是优先级小旗子与「···」，浮窗态无叉勾、整页态多一枚返回箭头，退出一律保存并关闭（新建空标题不创建）；顶部属性行撤销，标签进工具栏首位；「···」是滴答式面板——顶部置顶/分享/放弃/删除四个大钮，下方添加子任务/关联课程/开始专注/存为模板/保存并新建/创建副本；常驻底栏随之撤销。空白处上滑可把编辑页展开成整页、下滑收回。④编辑页小修五连：格式功能收进「A̲」钮（点开整行变格式 chip）、编辑/预览切换移到备注区右上角小钮、键盘展开收起掉帧已定位修复、备注加撤销/重做（A̲ 后两枚箭头）、成对格式钮可再点一次取消。此前内容不变：备注 Markdown 增强、附件进正文、编辑页工具栏瘦身（v0.5.7），改名「有事」与手账本图标、平板清单二级导航向右展开、二级菜单「废一次」根因修复（v0.5.6），极简掉帧修复、导航栏圆角独立设置、节次时间缩放、极简线图标集、课程卡片圆角回归（v0.5.5），课表线框化、大标题点阵字、数字像素字、线框圆角设置（v0.5.4），任务时间段、专注环境音（v0.5.1）。界面风格包（原版「偏好设置」顶部「界面风格」：玻璃/极简，MD 即将推出）与设置融合保持不变。",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

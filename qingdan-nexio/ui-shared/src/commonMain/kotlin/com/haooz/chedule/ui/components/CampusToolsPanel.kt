// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.navigationback.NavigationBackHandlerFor
import com.haooz.nexioui.theme.LocalNexioMotionScale
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.launch

/**
 * 常用工具面板（0.7.1 动效定版）。
 *
 * 动画全部 transform/alpha 驱动（不改布局尺寸）：
 * - 展开：把手为锚点「长出来」——面板自底部以 scaleY 0.55→1、scaleX 0.72→1、
 *   translationY 由把手高度落位，配合 `CampusMotion.PanelOpen`（阻尼 0.72 的弹簧）；
 *   遮罩同步淡入；瓷砖按 46ms 错峰、弹簧轻微过冲入场。
 * - 收起：反向，时长略短（`PanelClose` tween 180ms）。
 * - 减动效（LocalNexioMotionScale ≤ 0）：整段退化为淡入淡出，无位移与错峰。
 */
object CampusMotion {
    /** 面板展开弹簧：阻尼 0.72（一点点过冲），刚度偏低给「果冻」尾韵。 */
    fun <T> panelOpen() = spring<T>(
        dampingRatio = 0.72f,
        stiffness = 320f,
    )

    /** 面板收起：比展开快（150ms 定长）。选中工具时导航等收起播完才走，收起不能拖。 */
    fun <T> panelClose() = tween<T>(durationMillis = 150)

    /** 瓷砖错峰步长（毫秒）。 */
    const val TILE_STAGGER_MS = 46

    /** 瓷砖入场弹簧：过冲很轻，避免和面板主运动叠成眼花。 */
    fun <T> tileEnter() = spring<T>(dampingRatio = 0.82f, stiffness = 520f)

    /** 把手探头位移。 */
    val PEEK_DP = 7.dp
}

/** 面板打开状态桥：让全局返回处理器知道「现在该先关面板」。 */
object CampusOverlayState {
    var toolsPanelOpen by androidx.compose.runtime.mutableStateOf(false)
}

object CampusToolPrefs {
    private const val PREFS = "app_preferences"
    const val KEY_ENABLED = "campus_tool_panel_enabled"
    const val KEY_ITEMS = "campus_tool_items"

    val DEFAULT_IDS = listOf("grades", "shower", "new_task", "dorm_power", "classroom", "express")

    fun enabled(): Boolean = AppStorage.store(PREFS).getBoolean(KEY_ENABLED, true)

    fun setEnabled(value: Boolean) {
        AppStorage.store(PREFS).edit { putBoolean(KEY_ENABLED, value) }
    }

    fun items(): List<String> {
        val raw = AppStorage.store(PREFS).getString(KEY_ITEMS, DEFAULT_IDS.joinToString(",")).orEmpty()
        val ids = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return ids.ifEmpty { DEFAULT_IDS }
    }

    fun setItems(ids: List<String>) {
        AppStorage.store(PREFS).edit { putString(KEY_ITEMS, ids.joinToString(",")) }
    }
}

/** 工具面板条目取自注册表（单一数据源，0.7.3）。 */
private val toolCatalog: List<CampusModule> get() = CampusRegistry.toolCandidates()

private object HandleSessionState {
    /** 本次进程内是否已经探头过（避免无限呼吸）。 */
    var peeked = false
}

/**
 * 底栏上方的小把手。
 *
 * - 待机：冷启后「探头」一次（上浮 PEEK_DP 再回落），之后不再循环；
 * - 点按 → 打开面板；
 * - 拖动：跟手位移 + 按拖动速度横向拉伸（果冻），松手按阈值决定开/回弹。
 */
@Composable
fun CampusToolsHandle(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = NexioTheme.colorScheme
    val motion = LocalNexioMotionScale.current
    val peek = remember { Animatable(0f) }
    var dragY by remember { mutableStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // 拖动限高（0.8.x 修）：向上最多 72dp，防止把手被无限拖到屏幕顶
    val maxUpPx = with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.toPx() }

    LaunchedEffect(Unit) {
        if (motion > 0f && !HandleSessionState.peeked) {
            HandleSessionState.peeked = true
            peek.animateTo(-CampusMotion.PEEK_DP.value, tween((160 * motion).toInt().coerceAtLeast(1)))
            peek.animateTo(0f, tween((220 * motion).toInt().coerceAtLeast(1)))
        }
    }

    val stretch = if (!dragging || motion <= 0f) 1f else
        (1f + (-dragY / 220f)).coerceIn(1f, 1.28f)

    Box(
        modifier = modifier
            .size(width = 56.dp, height = 22.dp)
            // 把手是「裸条」：不要背景、不要按压变色（indication = null）
            .graphicsLayer {
                translationY = peek.value.dp.toPx() + if (motion <= 0f) 0f else dragY.coerceIn(-maxUpPx, 0f)
                scaleX = stretch
                scaleY = 1f / stretch.coerceAtLeast(0.85f)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onOpen() }
            .pointerInput(onOpen, motion) {
                detectDragGestures(
                    onDragStart = { dragging = true; dragY = 0f },
                    onDrag = { _, delta -> dragY = (dragY + delta.y).coerceIn(-maxUpPx, 0f) },
                    onDragEnd = {
                        val shouldOpen = dragY < -18.dp.toPx()
                        dragging = false
                        if (motion > 0f) {
                            scope.launch {
                                peek.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 600f),
                                )
                            }
                        }
                        dragY = 0f
                        if (shouldOpen) onOpen()
                    },
                    onDragCancel = {
                        dragging = false
                        dragY = 0f
                        scope.launch {
                            peek.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 600f))
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(scheme.outline.copy(alpha = 0.55f)),
        )
    }
}

/**
 * 工具面板。
 *
 * @param show 是否显示。
 * @param onDismiss 关闭回调（点遮罩 / 返回 / 选中工具后）。
 * @param onTool 选中工具 id，由宿主分发。
 */
@Composable
fun CampusToolsPanel(
    show: Boolean,
    onDismiss: () -> Unit,
    onTool: (String) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val motion = LocalNexioMotionScale.current
    var editing by remember { mutableStateOf(false) }
    var ids by remember { mutableStateOf(CampusToolPrefs.items()) }
    val progress = remember { Animatable(0f) }
    // 选中工具后先把面板收完再导航：此前 onDismiss 与 onTool 同帧触发，面板收起
    // （180ms）+ 页面入场（600ms）+ 目标页首帧组合三件事叠在一起，过渡必卡一下。
    // 串行后任一时刻只有一段动画在跑，目标页首帧也不再和面板动画抢主线程。
    var pendingTool by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(show) {
        CampusOverlayState.toolsPanelOpen = show
        if (show) {
            pendingTool = null
            if (motion <= 0f) progress.snapTo(1f) else progress.animateTo(1f, CampusMotion.panelOpen())
        } else {
            if (motion <= 0f) progress.snapTo(0f) else progress.animateTo(0f, CampusMotion.panelClose())
            pendingTool?.let { id ->
                pendingTool = null
                onTool(id)
            }
        }
    }

    NavigationBackHandlerFor(
        enabled = show,
        onBackCompleted = { if (editing) editing = false else onDismiss() },
        onBackCancelled = {},
    )

    // 可见性只在跨阈值时重组；progress 的逐帧值只在 graphicsLayer lambda 里读
    // （延迟读），不再让整棵面板树跟着动画每帧重组。
    val showState = rememberUpdatedState(show)
    val visible by remember { derivedStateOf { showState.value || progress.value > 0.001f } }
    if (!visible) return

    Box(Modifier.fillMaxSize()) {
        // 遮罩：alpha 跟随进度，点外关闭
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(Color.Black.copy(alpha = 0.35f))
                // 遮罩不参与按压反馈：indication = null，点按静默关闭
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onDismiss() },
        )
        // 面板：以底部把手为锚点「长出来」——纯 transform，不改布局尺寸
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    val v = if (motion <= 0f) 1f else progress.value
                    alpha = v
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    scaleY = 0.55f + 0.45f * v
                    scaleX = 0.72f + 0.28f * v
                    translationY = (1f - v) * 40.dp.toPx()
                },
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (editing) "编辑常用工具" else "常用工具",
                            color = scheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (editing) "完成" else "编辑",
                            color = scheme.primary,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable {
                                if (editing) {
                                    CampusToolPrefs.setItems(ids)
                                    editing = false
                                } else editing = true
                            },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (editing) {
                        // 编辑页（0.7.3）：已添加项用模块卡渲染 + 上移/下移排序 + 移除；
                        // 下方列出「全部在册模块」，点 + 添加 —— 与瓷砖全集自动一致（同一张注册表）。
                        val added = ids.mapNotNull { id -> toolCatalog.firstOrNull { it.id == id } }
                        Text("已添加（${added.size}）", color = scheme.onSurfaceVariant, fontSize = 11.sp)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            added.forEachIndexed { i, tool ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CampusModuleCard(
                                        icon = tool.icon,
                                        title = tool.title,
                                        subtitle = tool.subtitle,
                                        badge = tool.badge,
                                        enabled = false,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MiniArrow("↑", enabled = i > 0) {
                                        ids = ids.toMutableList().also { it.removeAt(i); it.add(i - 1, tool.id) }
                                    }
                                    MiniArrow("↓", enabled = i < added.lastIndex) {
                                        ids = ids.toMutableList().also { it.removeAt(i); it.add(i + 1, tool.id) }
                                    }
                                    MiniArrow("×", enabled = true) { ids = ids - tool.id }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val rest = toolCatalog.filter { !ids.contains(it.id) }
                        Text("全部模块（${rest.size}）", color = scheme.onSurfaceVariant, fontSize = 11.sp)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            rest.forEach { tool ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CampusModuleCard(
                                        icon = tool.icon,
                                        title = tool.title,
                                        subtitle = tool.subtitle,
                                        badge = tool.badge,
                                        enabled = false,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MiniArrow("+", enabled = true) { ids = ids + tool.id }
                                }
                            }
                        }
                    } else {
                        val tools = ids.mapNotNull { id -> toolCatalog.firstOrNull { it.id == id } }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            var index = 0
                            tools.chunked(2).forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    row.forEach { tool ->
                                        val tileIdx = index++
                                        PanelTile(tileIdx, progress, motion, Modifier.weight(1f)) {
                                            CampusModuleCard(
                                                icon = tool.icon,
                                                title = tool.title,
                                                subtitle = tool.subtitle,
                                                badge = tool.badge,
                                                enabled = tool.available,
                                                onClick = if (tool.available) {
                                                    // 只登记待办并关面板，导航等收起动画播完（见 pendingTool）
                                                    { pendingTool = tool.id; onDismiss() }
                                                } else null,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }
                                    if (row.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

/** 瓷砖错峰入场：46ms 步长，弹簧轻微过冲；进度由面板总进度驱动（不单独计时）。 */
@Composable
private fun PanelTile(
    index: Int,
    panelProgress: Animatable<Float, *>,
    motion: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val stagger = (index * CampusMotion.TILE_STAGGER_MS / 260f)
    Box(
        modifier
            .graphicsLayer {
                // 进度在 layer lambda 里读：动画逐帧只重绘，不重组瓷砖内容
                val raw = if (motion <= 0f) 1f
                    else ((panelProgress.value - stagger * 0.35f) / 0.65f).coerceIn(0f, 1f)
                // 轻微过冲：1.0 附近用超调曲线压回，避免逐条起弹簧导致抖动
                val eased = if (raw >= 1f) 1f else (raw * 1.06f).coerceAtMost(1f)
                alpha = eased
                translationY = (1f - eased) * 14.dp.toPx()
                scaleX = 0.97f + 0.03f * eased
                scaleY = 0.97f + 0.03f * eased
            },
    ) { content() }
}

/** 编辑页的小操作按钮（上移/下移/移除/添加）。 */
@Composable
private fun MiniArrow(text: String, enabled: Boolean, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(scheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.4f),
            fontSize = 14.sp,
        )
    }
}

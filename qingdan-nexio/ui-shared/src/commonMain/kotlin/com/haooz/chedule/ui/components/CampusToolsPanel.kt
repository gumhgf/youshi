// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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

    /** 面板收起：比展开快（180ms 定长），阻尼略大避免回弹拖尾。 */
    fun <T> panelClose() = tween<T>(durationMillis = 180)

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
 * 底栏上方小把手：上拖过程中面板随进度跟随升起（覆盖把手），
 * 松手按进度决定展开/收回；拖一半反向下拖可打断收回。
 */
@Composable
fun CampusToolsHandle(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    progress: () -> Float = { 0f },
    onDragProgress: (Float) -> Unit = {},
    onDragEnd: (Boolean) -> Unit = {},
) {
    val scheme = NexioTheme.colorScheme
    val motion = LocalNexioMotionScale.current
    var dragY by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val travelPx = with(androidx.compose.ui.platform.LocalDensity.current) { 220.dp.toPx() }
    Box(
        modifier = modifier
            .size(width = 72.dp, height = 24.dp)
            .graphicsLayer {
                // 面板升起覆盖把手：把手随进度淡出
                alpha = (1f - progress() * 1.6f).coerceIn(0f, 1f)
                val stretch = if (dragging && motion > 0f) (1f + (-dragY / travelPx) * 0.35f).coerceIn(1f, 1.35f) else 1f
                scaleX = stretch
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onOpen() }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragging = true; dragY = 0f },
                    onDrag = { change, delta ->
                        change.consume()
                        dragY = (dragY + delta.y).coerceIn(-travelPx, 0f)
                        onDragProgress((-dragY / travelPx).coerceIn(0f, 1f))
                    },
                    onDragEnd = {
                        dragging = false
                        onDragEnd(-dragY / travelPx > 0.28f)
                        dragY = 0f
                    },
                    onDragCancel = { dragging = false; onDragEnd(false); dragY = 0f },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.width(44.dp).height(5.dp).clip(RoundedCornerShape(3.dp))
                .background(scheme.outline.copy(alpha = 0.55f)),
        )
    }
}

/**
 * 常用工具面板：进度由宿主持有，把手上拖/面板顶条下拖都直接驱动进度，
 * 松手吸附展开或收回。编辑页：预览区实时效果 + 长按拖动排序 + 点选增删。
 */
@Composable
fun CampusToolsPanel(
    show: Boolean,
    onDismiss: () -> Unit,
    onTool: (String) -> Unit,
    progress: Animatable<Float, *> = remember { Animatable(0f) },
    dragging: Boolean = false,
    onDragProgress: (Float) -> Unit = {},
    onDragEnd: (Boolean) -> Unit = {},
) {
    val scheme = NexioTheme.colorScheme
    val motion = LocalNexioMotionScale.current
    var editing by remember { mutableStateOf(false) }
    var ids by remember { mutableStateOf(CampusToolPrefs.items()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(show, dragging) {
        CampusOverlayState.toolsPanelOpen = show
        if (dragging) return@LaunchedEffect
        if (motion <= 0f) progress.snapTo(if (show) 1f else 0f)
        else if (show) progress.animateTo(1f, CampusMotion.panelOpen())
        else progress.animateTo(0f, CampusMotion.panelClose())
    }
    NavigationBackHandlerFor(
        enabled = show,
        onBackCompleted = { if (editing) editing = false else onDismiss() },
        onBackCancelled = {},
    )
    val showState = rememberUpdatedState(show)
    val visible by remember { derivedStateOf { showState.value || progress.value > 0.001f } }
    if (!visible) return
    val travelPx = with(androidx.compose.ui.platform.LocalDensity.current) { 220.dp.toPx() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(Color.Black.copy(alpha = 0.32f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        )
        Box(
            // 浮起来：四边留边 + 阴影 + 全圆角，不再半贴底半悬空
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 14.dp)
                .graphicsLayer {
                    val v = if (motion <= 0f) 1f else progress.value.coerceIn(0f, 1f)
                    alpha = (v * 1.4f).coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    // 随拖动进度从底部升起覆盖把手，而非原地缩放
                    translationY = (1f - v) * size.height * 0.92f
                    scaleX = 0.94f + 0.06f * v
                },
        ) {
            Card(
                modifier = Modifier.fillMaxWidth()
                    .shadow(20.dp, RoundedCornerShape(28.dp)),
                cornerRadius = 28.dp,
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(scheme.surface, scheme.onSurface),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    // 顶条：下拖打断收回，上拖继续展开
                    var startProgress by remember { mutableFloatStateOf(1f) }
                    var dragAccum by remember { mutableFloatStateOf(0f) }
                    Box(
                        Modifier.fillMaxWidth().height(28.dp)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { startProgress = progress.value; dragAccum = 0f },
                                    onDrag = { change, delta ->
                                        change.consume()
                                        dragAccum += delta.y
                                        onDragProgress((startProgress - dragAccum / travelPx).coerceIn(0f, 1f))
                                    },
                                    onDragEnd = { onDragEnd(progress.value > 0.35f) },
                                    onDragCancel = { onDragEnd(progress.value > 0.35f) },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.width(44.dp).height(5.dp).clip(RoundedCornerShape(3.dp))
                            .background(scheme.outline.copy(alpha = 0.45f)))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (editing) "编辑常用工具" else "常用工具",
                            color = scheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (editing) "完成" else "编辑",
                            color = scheme.primary, fontSize = 13.sp,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                if (editing) { CampusToolPrefs.setItems(ids); editing = false } else editing = true
                            }.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (editing) {
                        ToolsEditor(ids = ids, onIdsChange = { ids = it }, modifier = Modifier.heightIn(max = 540.dp))
                    } else {
                        val tools = ids.mapNotNull { id -> toolCatalog.firstOrNull { it.id == id } }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            var index = 0
                            tools.chunked(2).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    row.forEach { tool ->
                                        val tileIdx = index++
                                        PanelTile(tileIdx, progress, motion, Modifier.weight(1f)) {
                                            CampusModuleCard(
                                                icon = tool.icon, title = tool.title, subtitle = tool.subtitle,
                                                badge = tool.badge, enabled = tool.available,
                                                onClick = if (tool.available) ({ onDismiss(); onTool(tool.id) }) else null,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }
                                    if (row.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}

/**
 * 编辑页：紧凑预览条（顺序筹片）+ 已添加长按拖动排序、点 × 移除 + 下方点选添加。
 * 整页可滚动且高度封顶，内容再多也不超出屏幕；拖动排序期间关滚动防抢手势。
 * 旧版顶部整块瓷砖预览占掉大半屏、与底色同色糊成一片，已撤。
 */
@Composable
private fun ToolsEditor(ids: List<String>, onIdsChange: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    val scheme = NexioTheme.colorScheme
    val added = ids.mapNotNull { id -> toolCatalog.firstOrNull { it.id == id } }
    val rest = toolCatalog.filter { !ids.contains(it.id) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) { 54.dp.toPx() }
    Column(
        modifier.verticalScroll(rememberScrollState(), enabled = dragIndex < 0),
    ) {
        Text("预览顺序", color = scheme.onSurfaceVariant, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceContainerHigh).padding(10.dp),
        ) {
            if (added.isEmpty()) {
                Text("还没有工具，点下方添加", color = scheme.onSurfaceVariant, fontSize = 12.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    added.chunked(3).forEachIndexed { rowIdx, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEachIndexed { colIdx, tool ->
                                Box(
                                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                        .background(scheme.surface)
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "${rowIdx * 3 + colIdx + 1} ${tool.title}",
                                        color = scheme.onSurface, fontSize = 12.sp, maxLines = 1,
                                    )
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("已添加 · 长按拖动排序（${added.size}）", color = scheme.onSurfaceVariant, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            added.forEachIndexed { i, tool ->
                Row(
                    Modifier.fillMaxWidth().height(54.dp)
                        .graphicsLayer {
                            translationY = if (i == dragIndex) dragOffsetY else 0f
                            scaleX = if (i == dragIndex) 1.02f else 1f
                            scaleY = if (i == dragIndex) 1.02f else 1f
                            alpha = if (i == dragIndex) 0.92f else 1f
                        }
                        .clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHigh)
                        .pointerInput(tool.id, ids) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { dragIndex = i; dragOffsetY = 0f },
                                onDrag = { change, delta ->
                                    change.consume()
                                    dragOffsetY += delta.y
                                    val target = (i + (dragOffsetY / rowHeightPx).toInt())
                                        .coerceIn(0, added.lastIndex)
                                    if (target != dragIndex && dragIndex >= 0) {
                                        val next = ids.toMutableList()
                                        val moved = next.removeAt(dragIndex)
                                        next.add(target, moved)
                                        dragOffsetY -= (target - dragIndex) * rowHeightPx
                                        dragIndex = target
                                        onIdsChange(next)
                                    }
                                },
                                onDragEnd = { dragIndex = -1; dragOffsetY = 0f },
                                onDragCancel = { dragIndex = -1; dragOffsetY = 0f },
                            )
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("≡", color = scheme.onSurfaceVariant, fontSize = 16.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(tool.title, color = scheme.onSurface, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    MiniArrow("×", enabled = true) { onIdsChange(ids - tool.id) }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("点选添加（${rest.size}）", color = scheme.onSurfaceVariant, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rest.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { tool ->
                        Box(
                            Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp))
                                .background(scheme.surfaceContainerHigh)
                                .clickable { onIdsChange(ids + tool.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("+ ${tool.title}", color = scheme.onSurface, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 瓷砖错峰入场。 */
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
        modifier.graphicsLayer {
            val raw = if (motion <= 0f) 1f
                else ((panelProgress.value - stagger * 0.35f) / 0.65f).coerceIn(0f, 1f)
            val eased = if (raw >= 1f) 1f else (raw * 1.06f).coerceAtMost(1f)
            alpha = eased
            translationY = (1f - eased) * 14.dp.toPx()
            scaleX = 0.97f + 0.03f * eased
            scaleY = 0.97f + 0.03f * eased
        },
    ) { content() }
}

@Composable
private fun MiniArrow(text: String, enabled: Boolean, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
            .background(scheme.surface)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.4f), fontSize = 14.sp)
    }
}

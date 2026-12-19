// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.utils.AppStyleSettings
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

/**
 * 通用左右滑壳子（0.8.x）：**从清单任务行抽出的机制，任务行与快递卡片共用**。
 *
 * 机制与 `QingdanSwipeRow` 完全同源（同一套「手势节点在变换内侧 / 位移走 offset 布局期 /
 * Conflated Channel 落位」的口径，那套口径是 0.1.2~0.1.8 踩出来的，别改），
 * 区别只有两点：
 * 1. **不带长按拖动排序**（任务行有，快递卡片不需要）——只保留横向滑动；
 * 2. 动作以**数据描述**（[SwipeAction]）传入，不耦合 `QdTask`。
 *
 * 露钮样式（46dp 圆钮 + 极简实心 / 玻璃语义色）与任务行一致。
 *
 * @param leftActions 左滑露出的动作（画在右侧）
 * @param rightActions 右滑露出的动作（画在左侧）
 * @param content 卡片内容
 */
@Composable
fun SwipeActionRow(
    key: Any,
    leftActions: List<SwipeAction>,
    rightActions: List<SwipeAction>,
    onSwipeStart: () -> Unit = {},
    onSwipeEnd: () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // 每钮占位 54dp（46 圆 + 8 间距），两侧再各留一点呼吸
    val rightReveal = if (rightActions.isEmpty()) 0f else with(density) { (16 + rightActions.size * 54).dp.toPx() }
    val leftReveal = if (leftActions.isEmpty()) 0f else with(density) { (16 + leftActions.size * 54).dp.toPx() }

    val offsetX = remember(key) { Animatable(0f) }
    // 滑动落位管道：手势只 trySend 最新目标位（Conflated：旧值被新值覆盖，不排队）
    val swipeSink = remember(key) { Channel<Float>(Channel.CONFLATED) }
    LaunchedEffect(key) {
        for (value in swipeSink) offsetX.snapTo(value)
    }
    var gesturing by remember(key) { mutableStateOf(false) }
    var dragBase by remember(key) { mutableFloatStateOf(0f) }

    // Animatable 边界即两侧露宽：snapTo 自动夹紧
    LaunchedEffect(leftReveal, rightReveal) {
        offsetX.updateBounds(-leftReveal, rightReveal)
    }

    fun settle(velocityX: Float) {
        val current = offsetX.value
        val anchors = buildList {
            if (leftReveal > 0f) add(-leftReveal)
            add(0f)
            if (rightReveal > 0f) add(rightReveal)
        }
        var target = anchors.minByOrNull { abs(it - current) } ?: 0f
        if (abs(velocityX) > 900f) {
            target = if (velocityX > 0) {
                anchors.filter { it > current + 1f }.minOrNull() ?: target
            } else {
                anchors.filter { it < current - 1f }.maxOrNull() ?: target
            }
        }
        scope.launch { offsetX.animateTo(target, tween(220)) }
        if (target != 0f) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    // 前景垫底色：与页面背景一致（壳层底色），动作钮只随内容层平移被揭开
    val pageBase = if (NexioTheme.isDark) Color(0xFF131318) else Color(0xFFEFF0EE)

    Box(modifier.fillMaxWidth()) {
        // 右滑露出：左侧动作钮（画在手势节点之下，靠内容层平移揭开）
        if (rightActions.isNotEmpty()) {
            Row(
                Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rightActions.forEach { action ->
                    SwipeActionButton(action) { action.onClick() }
                }
            }
        }
        // 左滑露出：右侧动作钮
        if (leftActions.isNotEmpty()) {
            Row(
                Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leftActions.forEach { action ->
                    SwipeActionButton(action) { action.onClick() }
                }
            }
        }
        // 手势节点在变换内侧：链上只有 fillMaxWidth + pointerInput，坐标系恒定
        Box(
            Modifier.fillMaxWidth().pointerInput(key) {
                detectHorizontalSwipe(
                    base = { dragBase },
                    onSwipeStart = {
                        gesturing = true
                        dragBase = offsetX.value
                        onSwipeStart()
                    },
                    onOffset = { target -> swipeSink.trySend(target) },
                    onSwipeEnd = { velocity ->
                        gesturing = false
                        settle(velocity)
                        onSwipeEnd()
                    },
                )
            },
        ) {
            // 视觉层：位移在此应用（offset 布局期读，不触发重组）
            Box(
                Modifier
                    .applyOffsetX(offsetX)
                    .then(
                        if (AppStyleSettings.isMinimal()) {
                            Modifier.background(NexioTheme.colorScheme.background)
                        } else {
                            Modifier.background(pageBase)
                        },
                    ),
            ) {
                content()
            }
        }
        // 露钮点击命中层（0.3.2 修）：手势节点盖满整行，露钮点不到点击事件。
        // 滑开落位后（非手势中），在最上层按同样位置补透明命中盒。
        if (!gesturing && offsetX.value != 0f) {
            if (offsetX.value > 0f && rightActions.isNotEmpty()) {
                Row(
                    Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rightActions.forEach { action ->
                        Box(
                            Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .noRippleClick { action.onClick() },
                        )
                    }
                }
            }
            if (offsetX.value < 0f && leftActions.isNotEmpty()) {
                Row(
                    Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    leftActions.forEach { action ->
                        Box(
                            Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .noRippleClick { action.onClick() },
                        )
                    }
                }
            }
        }
    }
}

/** 一个滑出动作。 */
data class SwipeAction(
    val label: String,
    val icon: ImageVector,
    /** 语义色（删除红 / 完成绿…）；null = 走主题 primary。 */
    val color: Color? = null,
    val onClick: () -> Unit,
)

/** 动作钮：46dp 圆钮 + 图标（极简用线框圆，玻璃用语义色圆）。 */
@Composable
private fun SwipeActionButton(action: SwipeAction, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    val bg = action.color ?: if (action.label == "复制") scheme.primary else Color(0xFF3E9B4F)
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(bg)
            .noRippleClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = action.icon,
            contentDescription = action.label,
            modifier = Modifier.size(21.dp),
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(scheme.onPrimary),
        )
    }
}

/** 不给可见反馈的点击（露钮命中层）。 */
@Composable
private fun Modifier.noRippleClick(onClick: () -> Unit): Modifier {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    return this.then(
        Modifier.clickable(
            interactionSource = source,
            indication = null,
            onClick = onClick,
        ),
    )
}

/** 位移（布局期读，不触发重组）。 */
private fun Modifier.applyOffsetX(offset: Animatable<Float, *>): Modifier =
    this.then(
        Modifier.offset {
            androidx.compose.ui.unit.IntOffset(offset.value.roundToInt(), 0)
        },
    )

/**
 * 横向滑动手势（**机制与 `QingdanSwipeRow.detectTaskRowGestures` 的横滑分支一致**，
 * 去掉了长按拖动排序分支）。
 *
 * 关键口径（来自任务行 0.1.2~0.1.8 的踩坑记录）：
 * - 手势节点必须在**变换内侧**（否则手势测得的位移 = 手指位移 − 行自身位移，会抖动）；
 * - 位移走 `offset`（布局期读）而不是 `graphicsLayer`；
 * - 落位走 Conflated Channel（`trySend` 最新目标），不在手势里直接 `snapTo`；
 * - 判定只在第一阶段发生一次：|dx| ≥ |dy| 且超 slop → 横滑；否则放弃让给列表滚动。
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectHorizontalSwipe(
    base: () -> Float,
    onSwipeStart: () -> Unit,
    onOffset: (Float) -> Unit,
    onSwipeEnd: (Float) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        val slop = viewConfiguration.touchSlop
        // 第一阶段：判定方向（超时无结论 = 长按，这里直接放弃——没有拖动排序）
        var direction = 0 // 0=待定 1=横滑 2=放弃
        var lastDx = 0f
        val phase = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var result = 2
            var keepGoing = true
            while (keepGoing) {
                val change: PointerInputChange? =
                    awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    result = 2
                    keepGoing = false
                } else {
                    tracker.addPosition(change.uptimeMillis, change.position)
                    if (!change.pressed) {
                        result = 2
                        keepGoing = false
                    } else {
                        lastDx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (abs(lastDx) > slop || abs(dy) > slop) {
                            result = if (abs(lastDx) >= abs(dy)) 1 else 2
                            keepGoing = false
                        }
                    }
                }
            }
            result
        } ?: 2 // 长按超时：没有拖动排序 → 放弃
        direction = phase
        if (direction != 1) return@awaitEachGesture

        onSwipeStart()
        onOffset(base() + lastDx)
        var finished = false
        try {
            var ended = false
            while (!ended) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                if (change == null) break
                tracker.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) {
                    ended = true
                    finished = true
                    onSwipeEnd(tracker.calculateVelocity().x)
                } else {
                    change.consume()
                    onOffset(base() + (change.position.x - down.position.x))
                }
            }
        } finally {
            if (!finished) onSwipeEnd(0f)
        }
    }
}

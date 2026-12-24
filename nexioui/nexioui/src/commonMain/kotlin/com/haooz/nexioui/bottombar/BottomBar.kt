package com.haooz.nexioui.bottombar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.zIndex
import com.haooz.nexioui.capsuleslider.CapsuleFlingTracker
import com.haooz.nexioui.capsuleslider.CapsuleSelector
import com.haooz.nexioui.capsuleslider.CapsuleSlider
import com.haooz.nexioui.capsuleslider.capsuleSliderPill
import com.haooz.nexioui.interaction.InteractiveHighlight
import com.haooz.nexioui.interaction.ProvideGlassPressLight
import com.haooz.nexioui.internal.computeDragTransform
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.LocalNexioMinimalNavCorner
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.LocalNexioMotionScale
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.theme.isNexioNavCornerCapsule
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BarFill
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.melt.glassTransform
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

private const val LIVE_BOTTOM_BAR_PILL_GLASS_KEY = "NexioSoftGlassLiveBottomBarPill"

/** 底栏中的一个页签。 */
@Immutable
data class BottomBarItem(
    val icon: ImageVector,
    val label: String,
    val contentDescription: String? = label,
)

/**
 * 柔光玻璃底栏：左侧页签胶囊。右侧圆钮由调用方单独叠 [com.haooz.nexioui.iconbutton.IconButton]，不归本组件。
 * 手势由胶囊观察层统一处理：点按切换、拖动跟手、松手吸附最近页签。
 *
 * @param items 页签。
 * @param selectedIndex 当前页签。
 * @param onSelect 页签切换回调。
 * @param backdrop 底层玻璃采样。
 * @param modifier 外层修饰符。
 * @param height 底栏高度。
 * @param tabWidthFraction 单个页签占可用宽度的比例。
 * @param iconSize 图标尺寸。
 * @param labelFontSize 标签字号。
 */
@Composable
fun BottomBar(
    items: List<BottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    height: Dp = BottomBarDefaults.Height,
    tabWidthFraction: Float = BottomBarDefaults.TabWidthFraction,
    iconSize: Dp = BottomBarDefaults.IconSize,
    labelFontSize: TextUnit = BottomBarDefaults.LabelFontSize,
    /** false 时选中胶囊淡出（选中态落在右侧动作按钮上时用，如「我的」页）。fork 保留参数。 */
    selectorVisible: Boolean = true,
) {
    if (items.isEmpty()) return
    val isLightTheme = !NexioTheme.isDark
    // 极简风格包（fork）：容器面换页面纯色、胶囊描 1dp 强线、图标单色 ink、选中另加指示短线。
    val minimal = LocalNexioMinimalStyle.current
    val containerColor = if (minimal) {
        NexioTheme.colorScheme.background
    } else {
        bottomBarSurfaceColor(isLightTheme)
    }
    val iconTint = if (minimal) {
        NexioTheme.colorScheme.onSurface
    } else {
        NexioTheme.colorScheme.onSurfaceContainer.copy(alpha = 0.8f)
    }
    val us = LocalDensity.current
    val animationScope = rememberCoroutineScope()
    val hapticFeedback = LocalHapticFeedback.current
    val glassBlur = NexioMaterial.glassBlurDp()
    val glassEffectsOn = NexioMaterial.glassEffectsEnabled()
    val glassStyle = NexioMaterial.chromeGlassStyle(
        base = NexioGlassStyle,
        isDark = !isLightTheme,
        fill = BarFill,
        tone = BrightLargeTone,
    )
    // 极简下底栏胶囊改读导航栏圆角令牌；玻璃恒胶囊。只换形状，手势/布局/采样不动。
    val minimalNavCorner = LocalNexioMinimalNavCorner.current
    val capsuleShape: () -> Shape = remember(minimal, minimalNavCorner) {
        {
            if (minimal && !minimalNavCorner.isNexioNavCornerCapsule()) {
                ContinuousRoundedRectangle(minimalNavCorner)
            } else {
                ContinuousCapsule()
            }
        }
    }
    val pillEffects: GlassEffectScope.() -> Unit = remember(glassBlur, glassEffectsOn, glassStyle) {
        {
            if (glassEffectsOn) {
                blur(glassBlur.dp.toPx(), TileMode.Mirror)
                padding = 0f
                runtimeShaderEffect(
                    key = LIVE_BOTTOM_BAR_PILL_GLASS_KEY,
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(style = glassStyle, width = size.width, height = size.height)
                }
            }
        }
    }
    val surface: DrawScope.() -> Unit = remember(containerColor) { { drawRect(containerColor) } }
    val pillHighlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope,
            isDark = { !isLightTheme },
            useGlassLight = { NexioMaterial.glassEffectsEnabled() },
        )
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        contentAlignment = Alignment.CenterStart,
    ) {
        val viewConfiguration = LocalViewConfiguration.current
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val itemCount = items.size
        val pillWidthDp = maxWidth * tabWidthFraction * itemCount
        val startX = ((maxWidth - pillWidthDp) / 2).coerceAtLeast(0.dp)
        val pillPx = with(us) { pillWidthDp.toPx() }
        val padPx = with(us) { 4.dp.toPx() }
        val tabWidthPx = (pillPx - padPx * 2f) / itemCount
        val selectorInsetPx = with(us) { CapsuleSlider.Inset.toPx() }
        val selectorWidthPx = tabWidthPx - selectorInsetPx * 2f
        val selectorHeightPx = with(us) { (height - CapsuleSlider.VerticalInset).roundToPx() }
        val trailMaxPx = with(us) { CapsuleSlider.TrailMax.toPx() }
        val flingVelocityThresholdPxPerSec =
            with(us) { CapsuleSlider.FlingVelocityDpPerSecond.toPx() }
        val ltrSign = if (isLtr) 1f else -1f
        var currentIndex by remember { mutableIntStateOf(selectedIndex.coerceIn(0, itemCount - 1)) }
        val latestSelected by rememberUpdatedState(selectedIndex)
        val slotLeft: (Float) -> Float = { index ->
            if (isLtr) {
                padPx + index * tabWidthPx + selectorInsetPx
            } else {
                pillPx - padPx - (index + 1f) * tabWidthPx + selectorInsetPx
            }
        }
        val capsule =
            remember(animationScope, itemCount, tabWidthPx, pillPx, padPx, selectorInsetPx) {
                CapsuleSelector(
                    scope = animationScope,
                    widthPx = selectorWidthPx,
                    startLeftPx = slotLeft(currentIndex.toFloat()),
                    leftLimit = { padPx..(pillPx - padPx - selectorWidthPx) },
                )
            }
        val settleToSlot: (Int) -> Unit = { index ->
            val target = slotLeft(index.toFloat())
            capsule.settleTo(target, forward = target > capsule.leftPx)
        }
        val indexAtCapsule: () -> Int = {
            val raw = if (isLtr) {
                (capsule.centerPx - padPx) / tabWidthPx - 0.5f
            } else {
                (pillPx - padPx - capsule.centerPx) / tabWidthPx - 0.5f
            }
            raw.fastRoundToInt().fastCoerceIn(0, itemCount - 1)
        }
        LaunchedEffect(capsule) {
            snapshotFlow { latestSelected }.collectLatest { index ->
                val target = index.coerceIn(0, itemCount - 1)
                if (target != currentIndex) {
                    currentIndex = target
                    settleToSlot(target)
                }
            }
        }

        // 左侧页签胶囊：层级高于右侧圆钮。
        ProvideGlassPressLight(pillHighlight) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = startX)
                    .width(pillWidthDp)
                    .height(height)
                    .zIndex(1f)
                    .glassTransform {
                        clip = false
                        val drag = computeDragTransform(
                            width = size.width,
                            height = size.height,
                            fraction = 1f,
                            pressProgress = pillHighlight.pressProgress,
                            offset = pillHighlight.offset,
                            shapeAspectRatio = 1f,
                            )
                        scaleX = drag.scaleX
                        scaleY = drag.scaleY
                        translationX = drag.translationX
                        translationY = drag.translationY
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = capsuleShape,
                        effects = pillEffects,
                        onDrawSurface = if (glassEffectsOn) null else surface,
                        // 底栏控件参与融球

                        melt = glassEffectsOn,
                        )
                    .then(
                        if (minimal) {
                            Modifier.border(1.dp, NexioTheme.colorScheme.outline, capsuleShape())
                        } else {
                            Modifier
                        },
                    ),
                ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .then(pillHighlight.modifier)
                        .clip(capsuleShape()),
                    )
                val selectorAlpha by animateFloatAsState(
                    targetValue = if (selectorVisible) 1f else 0f,
                    animationSpec = tween(220),
                    label = "bottomBarSelectorAlpha",
                )
                Box(
                    modifier = Modifier.capsuleSliderPill(
                        selector = capsule,
                        heightPx = selectorHeightPx,
                        pressProgress = { pillHighlight.pressProgress },
                        visibility = { selectorAlpha },
                        ),
                    )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    ) {
                    items.forEach { item ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(capsuleShape())
                                .semantics { role = Role.Tab },
                            verticalArrangement = Arrangement.spacedBy(
                                2.dp,
                                Alignment.CenterVertically
                            ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.contentDescription,
                                modifier = Modifier.size(iconSize),
                                tint = iconTint,
                                )
                            NexioText(
                                text = item.label,
                                fontSize = labelFontSize,
                                fontWeight = FontWeight.Medium,
                                color = iconTint,
                                maxLines = 1,
                                )
                        }
                    }
                }

                // 极简指示短线（fork，规格 §2.5 场景 4）：1.5dp × 24dp 贴胶囊内侧上沿，
                // 随选中页签滑移、起步伸长抵达收回。纯绘制层，不消费手势、不参与布局。
                if (minimal && selectorVisible) {
                    val motionScale = LocalNexioMotionScale.current
                    val lineIndex = remember { Animatable(currentIndex.toFloat()) }
                    LaunchedEffect(currentIndex, motionScale) {
                        val target = currentIndex.toFloat()
                        if (motionScale == 0f) {
                            lineIndex.snapTo(target)
                        } else {
                            lineIndex.animateTo(
                                target,
                                tween(
                                    durationMillis = (260 * motionScale).toInt().coerceAtLeast(1),
                                    easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f),
                                ),
                            )
                        }
                    }
                    val frameColor = NexioTheme.colorScheme.outline
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawWithContent {
                                val pos = lineIndex.value.coerceIn(0f, (itemCount - 1).toFloat())
                                val i0 = floor(pos).toInt().coerceIn(0, itemCount - 1)
                                val i1 = (i0 + 1).coerceAtMost(itemCount - 1)
                                val frac = (pos - i0).coerceIn(0f, 1f)
                                val center0 = padPx + tabWidthPx * (i0 + 0.5f)
                                val center1 = padPx + tabWidthPx * (i1 + 0.5f)
                                val center = center0 + (center1 - center0) * frac
                                val baseLen = 24.dp.toPx()
                                val stretch = sin(frac * PI.toFloat()) *
                                    (tabWidthPx - baseLen).coerceAtLeast(0f) * 0.85f
                                val len = baseLen + stretch
                                val stroke = 1.5.dp.toPx()
                                val y = 5.dp.toPx() + stroke / 2f
                                drawLine(
                                    color = frameColor,
                                    start = Offset(center - len / 2f, y),
                                    end = Offset(center + len / 2f, y),
                                    strokeWidth = stroke,
                                )
                            },
                    )
                }
            }
        }

        // 手势层只覆盖胶囊宽度。
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = startX)
                .width(pillWidthDp)
                .fillMaxHeight()
                .then(pillHighlight.gestureModifier)
                .pointerInput(
                    capsule,
                    itemCount,
                    tabWidthPx,
                    isLtr,
                    padPx,
                    pillPx,
                    trailMaxPx,
                    flingVelocityThresholdPxPerSec,
                ) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        val startIndex = currentIndex.coerceIn(0, itemCount - 1)
                        val fling = CapsuleFlingTracker(down.uptimeMillis, downX)
                        val capsuleHalf = tabWidthPx * CapsuleSlider.GrabHalfWidthRatio
                        var dragging = abs(downX - capsule.centerPx) <= capsuleHalf
                        var pressedTab = -1
                        var dragAnchorLeft = capsule.leftPx
                        var dragAnchorX = downX
                        var trailVelocity = 0f
                        if (!dragging) {
                            pressedTab = if (isLtr) {
                                floor((downX - padPx) / tabWidthPx).toInt()
                            } else {
                                floor((pillPx - padPx - downX) / tabWidthPx).toInt()
                            }.fastCoerceIn(0, itemCount - 1)
                            currentIndex = pressedTab
                            settleToSlot(pressedTab)
                        }
                        var lastX = downX
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                val positionalTarget = if (dragging) {
                                    indexAtCapsule()
                                } else {
                                    pressedTab.fastCoerceIn(0, itemCount - 1)
                                }
                                val flingDir = if (dragging) {
                                    fling.flingDirection(
                                        flingVelocityThresholdPxPerSec,
                                        touchSlop
                                    ) *
                                            ltrSign.toInt()
                                } else {
                                    0
                                }
                                val target = CapsuleSlider.flingTarget(
                                    startIndex = startIndex,
                                    positionalTarget = positionalTarget,
                                    indexDirection = flingDir,
                                    lastIndex = itemCount - 1,
                                )
                                currentIndex = target
                                settleToSlot(target)
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(target)
                                break
                            }
                            val dx = change.position.x - lastX
                            val totalDx = change.position.x - downX
                            fling.onMove(change.uptimeMillis, change.position, downX)
                            if (!dragging && abs(totalDx) > touchSlop) {
                                dragging = true
                                dragAnchorLeft = capsule.leftPx
                                dragAnchorX = change.position.x
                                trailVelocity = 0f
                                lastX = change.position.x
                            }
                            if (dragging) {
                                trailVelocity = trailVelocity * CapsuleSlider.TrailSmoothing +
                                        dx * (1f - CapsuleSlider.TrailSmoothing)
                                val trail = (abs(trailVelocity) * CapsuleSlider.TrailGain)
                                    .coerceAtMost(trailMaxPx)
                                val dir = when {
                                    trailVelocity > 0.5f -> 1
                                    trailVelocity < -0.5f -> -1
                                    else -> 0
                                }
                                capsule.onDrag(
                                    leftPx = dragAnchorLeft + (change.position.x - dragAnchorX),
                                    trailPx = trail,
                                    dir = dir,
                                )
                                currentIndex = indexAtCapsule()
                            }
                            lastX = change.position.x
                            change.consume()
                        }
                    }
                },
        )
    }
}

@Composable
private fun bottomBarSurfaceColor(isLight: Boolean): Color =
    if (isLight) {
        Color(0xFFFAFAFA).copy(alpha = NexioMaterial.solidSurfaceAlpha(0.5f))
    } else {
        Color(0xFF242424).copy(alpha = NexioMaterial.solidSurfaceAlpha(0.6f))
    }

package com.haooz.chedule.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.haooz.chedule.ui.components.GlassDragStretchRatio
import com.haooz.chedule.ui.components.GlassDragTranslationDamping
import com.haooz.chedule.ui.components.text.material.Text as Text
import com.haooz.nexioui.interaction.InteractiveHighlight
import com.haooz.softglass.GlassEnvironment
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.CustomizeFill
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.chedule.ui.glass.ScheduleSoftGlassStyle
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.chedule.ui.utils.isAppDarkTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import kotlin.math.roundToInt
import kotlin.math.tanh
import com.haooz.nexioui.dropdown.computeDragTransform
import com.haooz.nexioui.internal.drawBlurredPathShadow
import com.haooz.nexioui.theme.LocalNexioMinimalCorner
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.NexioTheme

/** 「回到今天/本周」悬浮按钮的柔光 shader 缓存键：尺寸与其他玻璃件不同，不能共用 uniform。 */
private const val LIVE_BACK_TO_NOW_GLASS_KEY = "NexioSoftGlassLiveBackToNow"

/**
 * 底部导航栏上方的液态玻璃悬浮「返回今天/本周」按钮。
 * 结构对齐 ShortcutMenu：外层留 ShadowPadding 供阴影外溢，graphicsLayer clip=false，
 * 避免进/退动画时阴影被布局边界裁掉。
 */
@Composable
fun BackToNowFloatingButton(
    onClick: () -> Unit,
    backdrop: GlassBackdrop,
    label: String,
    modifier: Modifier = Modifier,
    /** 玻璃内文字左右内边距；侧栏折叠轨用紧凑值，避免被面板裁切 */
    horizontalTextPadding: Dp = 30.dp,
    /** 阴影外溢预留 */
    shadowPadding: Dp = 12.dp,
    /** 侧栏：内边距随折叠↔展开插值（折叠紧凑、展开饱满） */
    adaptiveToSidebarExpand: Boolean = false,
) {
    val animationScope = rememberCoroutineScope()
    val hapticFeedback = LocalHapticFeedback.current
    val isLightTheme = !isAppDarkTheme()
    // 极简（0.5.3）：极简把材质锁 NONE——glassEffectsEnabled()=false、实色
    // alpha 拉满 1，本钮的填充/阴影/玻璃 fill 全取 primary，而极简色板的
    // primary 是单色（深色纯白 / 浅色纯黑），深色下遂成白底 + 写死白字 +
    // 白色光晕阴影 = 发光的纯白胶囊、字完全看不见（用户真机截图）。
    // 极简改与底栏换皮同规矩：surface 实色（深 #000 / 浅 #FFF）+ 1dp 强线
    // （outline：深 #E8E8E8 / 浅 #000）+ onSurface 字色、无阴影无光晕；
    // 玻璃分支（含玻璃包下的无材质档）零改动。
    val minimal = LocalNexioMinimalStyle.current
    val minimalFill = NexioTheme.colorScheme.surface
    val minimalLine = NexioTheme.colorScheme.outline
    val minimalContent = NexioTheme.colorScheme.onSurface
    // 主题色半透明叠在玻璃上；无材质档改实色
    val resolvedContainerColor = if (minimal) {
        minimalFill
    } else if (isLightTheme) {
        NexioTheme.colorScheme.primary.copy(alpha = com.haooz.chedule.ui.utils.AppMaterialSettings.solidSurfaceAlpha(0.72f))
    } else {
        NexioTheme.colorScheme.primary.copy(alpha = com.haooz.chedule.ui.utils.AppMaterialSettings.solidSurfaceAlpha(0.62f))
    }

    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope,
            isDark = { GlassEnvironment.isDark },
        )
    }

    val shadowColor = NexioTheme.colorScheme.primary
    val shadowAlpha = 0.4f
    val interactionSource = remember { MutableInteractionSource() }
    // 0.5.4：极简下形状改读线框圆角令牌（缺省档由全胶囊变 4dp 圆角矩形，
    // 圆角设置管辖范围含本钮）；玻璃恒胶囊。
    val buttonShape: Shape = if (minimal) {
        ContinuousRoundedRectangle(LocalNexioMinimalCorner.current)
    } else {
        ContinuousCapsule()
    }

    val buttonShapeBlock: () -> Shape = remember(buttonShape) { { buttonShape } }
    val glassBlur = com.haooz.chedule.ui.utils.AppMaterialSettings.glassBlurDp()
    val glassEffectsOn = com.haooz.chedule.ui.utils.AppMaterialSettings.glassEffectsEnabled()
    // 白字按钮：主题色混进玻璃本色保证对比度。
    val buttonGlassStyle = com.haooz.chedule.ui.utils.AppMaterialSettings.chromeGlassStyle(
        base = ScheduleSoftGlassStyle,
        isDark = !isLightTheme,
        fill = CustomizeFill(NexioTheme.colorScheme.primary),
        tone = BrightTone,
    )
    // drawBackdrop 按引用比较 shape / effects / onDrawSurface，lambda 每帧新建会重录采样层。
    val buttonEffects: com.haooz.softglass.backdrop.GlassEffectScope.() -> Unit =
        remember(glassBlur, glassEffectsOn, buttonGlassStyle, minimal) {
            {
                if (glassEffectsOn && !minimal) {
                    blur(glassBlur.dp.toPx())
                    runtimeShaderEffect(
                        key = LIVE_BACK_TO_NOW_GLASS_KEY,
                        shaderString = SOFT_GLASS_LIVE_SHADER,
                        uniformShaderName = "content",
                    ) {
                        applySoftGlass(
                            style = buttonGlassStyle,
                            width = size.width,
                            height = size.height,
                        )
                    }
                }
            }
        }
    val buttonOnDrawSurface: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
        remember(resolvedContainerColor, interactiveHighlight) {
            {
                drawRect(resolvedContainerColor)
                drawRect(Color.Black.copy(alpha = 0.03f * interactiveHighlight.pressProgress))
            }
        }

    Box(
        modifier = modifier
            .wrapContentSize()
            // 位移放外层：阴影(drawBehind)与玻璃一起跟手，拖动时阴影不脱落
            .graphicsLayer {
                clip = false
                val offset = interactiveHighlight.offset
                val contentMin = (size.minDimension - shadowPadding.toPx() * 2).coerceAtLeast(1f)
                translationX = contentMin * tanh(GlassDragTranslationDamping * offset.x / contentMin)
                translationY = contentMin * tanh(GlassDragTranslationDamping * offset.y / contentMin)
            }
            .drawBehind {
                // 极简无阴影（规格：阴影归零；且阴影色取 primary，极简深色
                // 下是白色光晕，正是「发光胶囊」的来源之一）
                if (minimal) return@drawBehind
                // 阴影画在 shadowPadding 内缩矩形上，模糊半径落在预留边距里，不会被父级裁切
                val inset = shadowPadding.toPx()
                // 略偏下，更像自然光投影
                val offsetY = 4.dp.toPx()
                if (size.width <= inset * 2 || size.height <= inset * 2) return@drawBehind
                val blurRadius = 10f * density
                val radius = (size.height - inset * 2) / 2f
                // 跨平台阴影：compose Path + miuix expect/actual（原为 Paint+BlurMaskFilter）
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(
                                inset,
                                inset + offsetY,
                                size.width - inset,
                                size.height - inset + offsetY,
                            ),
                            cornerRadius = CornerRadius(radius, radius),
                        ),
                    )
                }
                drawBlurredPathShadow(
                    path = path,
                    color = shadowColor.copy(alpha = shadowAlpha),
                    blurRadius = blurRadius.coerceAtLeast(0.1f),
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (adaptiveToSidebarExpand) {
                        Modifier.adaptiveHorizontalPadding(collapsed = 6.dp, expanded = ShadowPadding)
                    } else {
                        Modifier.padding(shadowPadding)
                    }
                )
                // 不用 clip：layerBlock 的拖动/拉伸会超出原 layout bounds
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                        onClick()
                    }
                )
                .drawBackdrop(
                    backdrop = backdrop,
                    shadow = null,
                    shape = buttonShapeBlock,
                    effects = buttonEffects,
                    layerBlock = {
                        // 与 TextButton 同一套玻璃档手感
                        val drag = computeDragTransform(
                            width = size.width,
                            height = size.height,
                            fraction = 1f,
                            pressProgress = interactiveHighlight.pressProgress,
                            offset = interactiveHighlight.offset,
                            density = this,
                            shapeAspectRatio = 1f,
                            stretchRatio = GlassDragStretchRatio,
                            translationDamping = GlassDragTranslationDamping,
                            pressScaleDp = 2f,
                        )
                        scaleX = drag.scaleX
                        scaleY = drag.scaleY
                    },
                    // 柔光自己画玻璃色与方向光，再叠容器色会把折射盖住；
                    // 无材质档不跑 shader，必须留容器色，否则按钮变成透空圆孔。
                    // 极简恒走实色面（填充已换 surface，见 resolvedContainerColor）。
                    onDrawSurface = if (glassEffectsOn && !minimal) null else buttonOnDrawSurface
                )
                // 极简：1dp 强线描边（与底栏换皮同规矩），落在胶囊真实边界
                .then(
                    if (minimal) {
                        Modifier.border(1.dp, minimalLine, buttonShape)
                    } else {
                        Modifier
                    }
                )
                .then(interactiveHighlight.modifier)
                .then(interactiveHighlight.gestureModifier)
                .then(
                    if (adaptiveToSidebarExpand) {
                        Modifier.adaptiveHorizontalPadding(collapsed = 12.dp, expanded = 30.dp)
                    } else {
                        Modifier.padding(horizontal = horizontalTextPadding)
                    }
                )
                .padding(vertical = 8.dp)
                .zIndex(0f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = if (minimal) minimalContent else Color.White,
            )
        }
    }
}

/** 默认阴影外溢预留，见 ShortcutMenu */
private val ShadowPadding = 12.dp

/**
 * 左右对称水平 padding，宽度随侧栏展开进度在 [collapsed]↔[expanded] 间插值。
 * 只在 layout 读进度，不进组合。
 */
private fun Modifier.adaptiveHorizontalPadding(
    collapsed: Dp,
    expanded: Dp,
): Modifier = this then AdaptiveHorizontalPaddingElement(collapsed, expanded)

private class AdaptiveHorizontalPaddingElement(
    private val collapsed: Dp,
    private val expanded: Dp,
) : androidx.compose.ui.layout.LayoutModifier {

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val padPx = lerp(
            collapsed.toPx(),
            expanded.toPx(),
            TabletNavSideState.expandProgress.floatValue,
        )
        val padInt = padPx.roundToInt().coerceAtLeast(0)
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = 0,
                maxWidth = (constraints.maxWidth - padInt * 2).coerceAtLeast(0),
            )
        )
        val width = (placeable.width + padInt * 2)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = placeable.height.coerceIn(constraints.minHeight, constraints.maxHeight)
        return layout(width, height) {
            placeable.place(padInt, 0)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AdaptiveHorizontalPaddingElement) return false
        return collapsed == other.collapsed && expanded == other.expanded
    }

    override fun hashCode(): Int {
        var result = collapsed.hashCode()
        result = 31 * result + expanded.hashCode()
        return result
    }
}

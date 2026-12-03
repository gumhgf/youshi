package com.haooz.chedule.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.LocalNexioMinimalCorner
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.chedule.ui.glass.ScheduleSoftGlassStyle
import com.haooz.chedule.ui.qingdan.QingdanRailEntry
import com.haooz.chedule.ui.utils.AppMaterialSettings
import com.haooz.chedule.ui.utils.isAppDarkTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BarFill
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousRoundedRectangle

/**
 * 平板清单二级导航飞出面板（0.5.6「向右展开」）。
 *
 * 取代 0.3.3 把二级条目塞进 rail 内部向下展开的做法：清单一多，栏内纵向
 * 空间不够，条目展开不全还会挤压其余主条目。本面板由 [LiquidNavigationRail]
 * 定位在侧栏右沿之外，纵向占满可用高度，条目（智能视图 + 全部清单 + 管理
 * 入口，数据仍走 QingdanMenuBridge 的同一份过滤状态）多了在面板内滚动。
 * 每条带未完成计数——计数一直在 [QingdanRailEntry.openCount] 里，旧 rail
 * 条目没有计数槽才没显示，自绘面板顺手带上。
 *
 * 表面口径与全应用弹出面一致：玻璃走既有玻璃面（柔光采样 + 近不透明底色，
 * 配方同 QingdanGlassCapsule），极简走实色 surface + 1dp 强线描边 + 线框
 * 圆角令牌（0.5.5 弹出面收口同款）。
 */
@Composable
fun QingdanRailFlyoutPanel(
    entries: List<QingdanRailEntry>,
    currentFilter: String?,
    backdrop: GlassBackdrop,
    onEntrySelected: (QingdanRailEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    val minimal = LocalNexioMinimalStyle.current
    val minimalCorner = LocalNexioMinimalCorner.current
    val shape: Shape = remember(minimal, minimalCorner) {
        if (minimal) {
            RoundedCornerShape(minimalCorner)
        } else {
            ContinuousRoundedRectangle(24.dp)
        }
    }

    val surfaceModifier = if (minimal) {
        Modifier
            .background(scheme.surface, shape)
            .border(1.dp, scheme.outline, shape)
    } else {
        val isDark = isAppDarkTheme()
        // 与 QingdanGlassCapsule 同口径：底色恒定垫在玻璃采样层之上，
        // 花背景上也读得清；无材质档 effects 自动空转、只剩底色。
        val containerColor =
            if (!isDark) Color(0xFFFAFAFA).copy(alpha = 0.82f) else Color(0xFF121212).copy(alpha = 0.85f)
        val glassBlur = AppMaterialSettings.glassBlurDp()
        val glassEffectsOn = AppMaterialSettings.glassEffectsEnabled()
        val barGlassStyle = AppMaterialSettings.chromeGlassStyle(
            base = ScheduleSoftGlassStyle,
            isDark = isDark,
            fill = BarFill,
            tone = BrightLargeTone,
        )
        val density = LocalDensity.current
        val effects: GlassEffectScope.() -> Unit =
            remember(glassBlur, glassEffectsOn, barGlassStyle, density) {
                {
                    if (glassEffectsOn) {
                        blur(glassBlur.dp.toPx(), TileMode.Mirror)
                        padding = 0f
                        runtimeShaderEffect(
                            key = "QingdanRailFlyout",
                            shaderString = SOFT_GLASS_LIVE_SHADER,
                            uniformShaderName = "content",
                        ) {
                            applySoftGlass(
                                style = barGlassStyle,
                                width = size.width,
                                height = size.height,
                            )
                        }
                    }
                }
            }
        val surface: DrawScope.() -> Unit =
            remember(containerColor) { { drawRect(containerColor) } }
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = effects,
            onDrawSurface = surface,
        )
    }

    Box(modifier = modifier) {
        Box(Modifier.fillMaxSize().then(surfaceModifier)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .padding(8.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                entries.forEachIndexed { index, entry ->
                    if (entry.sectionTitle != null) {
                        Text(
                            entry.sectionTitle,
                            fontSize = 12.5.sp,
                            color = scheme.onSurfaceVariantSummary.copy(alpha = 0.75f),
                            modifier = Modifier.padding(
                                start = 12.dp,
                                top = if (index == 0) 6.dp else 14.dp,
                                bottom = 6.dp,
                            ),
                        )
                    }
                    QingdanRailFlyoutRow(
                        entry = entry,
                        selected = !entry.isManage && entry.filter == currentFilter,
                        minimal = minimal,
                        onClick = { onEntrySelected(entry) },
                    )
                }
            }
        }
    }
}

/** 飞出面板里的一行：图标 + 名称 + 未完成计数；选中高亮与 rail 行同语义。 */
@Composable
private fun QingdanRailFlyoutRow(
    entry: QingdanRailEntry,
    selected: Boolean,
    minimal: Boolean,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val minimalCorner = LocalNexioMinimalCorner.current
    val rowShape = remember(minimal, minimalCorner) {
        if (minimal) RoundedCornerShape(minimalCorner) else RoundedCornerShape(12.dp)
    }
    // 极简选中 = 反色块（0.5.5 长按菜单 chip 同款）；玻璃 = 主题色淡洗。
    val rowBackground = when {
        !selected -> Color.Transparent
        minimal -> scheme.onSurface
        else -> scheme.primary.copy(alpha = 0.14f)
    }
    val foreground = if (selected && minimal) scheme.surface else scheme.onSurface
    val countColor = if (selected && minimal) {
        scheme.surface.copy(alpha = 0.7f)
    } else {
        scheme.onSurfaceVariantSummary
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(rowBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = qingdanEntryIcon(entry.icon),
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            entry.label,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!entry.isManage) {
            Text(
                entry.openCount.toString(),
                fontSize = 12.5.sp,
                color = countColor,
            )
        }
    }
}

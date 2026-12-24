// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.LocalNexioMinimalCorner
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 校园模块卡片组（0.6.34）。
 *
 * 从教务 hub 的 `EduModuleCard` 抽出来，成为**共享组件**：教务 hub 与校园页
 * 共用同一套卡片，避免两处各画一套。设计口径（SchedR 那一类「服务即模块」）：
 * - 卡片优先于链接行：每个服务是一块卡片，不是设置式文字行；
 * - 状态先行：副标题一行说清「能干什么 / 还差什么」，占位卡用角标而不是灰字链；
 * - 双风格在**组件内部**分支，页面不判风格：
 *   玻璃档 = 14dp 圆角 + `surfaceContainerHigh` 实色面（与旧 EduModuleCard 一致）；
 *   极简档 = 线框圆角令牌 + `surface` 面 + 1dp `outline` 强线。
 *
 * @param icon 图标（线框图标集，双风格共用；玻璃档由调用点给填充图标也可）。
 * @param title 模块名。
 * @param subtitle 一行副标题 / 状态。
 * @param badge 右上角角标文案（如「即将推出」）；null 不画。
 * @param enabled 是否可点；false 时标题与图标走弱化色。
 * @param onClick 点击回调，仅 enabled 时生效。
 */
@Composable
fun CampusModuleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    val minimal = LocalNexioMinimalStyle.current
    val corner: Dp = if (minimal) LocalNexioMinimalCorner.current else 14.dp
    val shape = RoundedCornerShape(corner)
    val surface = if (minimal) scheme.surface else scheme.surfaceContainerHigh
    val titleColor = if (enabled) scheme.onSurface else scheme.onSurfaceVariant
    val iconTint = if (enabled) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.55f)
    // 大图标块（0.7.0 定稿）：40dp 圆角淡彩底 + 22dp 线图标；玻璃档用 primary 低透明，
    // 极简档用 surfaceContainerHigh + 1dp 线，保持两种风格的「块面」语言一致。
    val blockShape = RoundedCornerShape(if (minimal) LocalNexioMinimalCorner.current else 12.dp)
    val blockBg = if (minimal) {
        scheme.surfaceContainerHigh
    } else {
        scheme.primary.copy(alpha = if (enabled) 0.10f else 0.06f)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(surface)
            .then(if (minimal) Modifier.border(1.dp, scheme.outline, shape) else Modifier)
            .then(if (enabled && onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            // 角标放图标行右端：挤在标题行会把「空闲教室」这类四字标题挤成两行
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(blockShape)
                        .background(blockBg)
                        .then(if (minimal) Modifier.border(1.dp, scheme.outline, blockShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        colorFilter = ColorFilter.tint(iconTint),
                    )
                }
                if (badge != null) {
                    Spacer(Modifier.weight(1f))
                    CampusBadge(text = badge)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                color = titleColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = if (enabled) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.75f),
                fontSize = 12.sp,
            )
        }
    }
}

/** 「即将推出」类角标：小圆角描边chip，颜色只说状态不说业务。 */
@Composable
private fun CampusBadge(text: String) {
    val scheme = NexioTheme.colorScheme
    val minimal = LocalNexioMinimalStyle.current
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .then(if (minimal) Modifier.border(1.dp, scheme.outline, shape) else Modifier)
            .background(if (minimal) Color.Transparent else scheme.primary.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = if (minimal) scheme.onSurfaceVariant else scheme.primary,
            fontSize = 10.sp,
        )
    }
}

/**
 * 顶部状态卡（0.6.34）：教务 / 洗澡各一张，横向并排。
 *
 * 与 [CampusModuleCard] 同一套材质口径，只是信息层级更高：状态行是主信息，
 * 细节行是次信息。**不编造数据**：调用点拿不到的字段，这里就显示调用点给的
 * 降级文案（例如「余额 · 进页面查询」）。
 */
@Composable
fun CampusStatusCard(
    icon: ImageVector,
    title: String,
    /** 英雄主数字（大号等宽）。null 时退化为纯状态卡。 */
    heroValue: String? = null,
    /** 主数字前缀小单位（如「¥」）。 */
    heroPrefix: String? = null,
    /** 主数字后缀小单位（如「kWh」「元」）。 */
    heroUnit: String? = null,
    /** 主数字字号：全宽卡 62sp；半宽卡按比例降到 48sp（余额类因串更长取 40sp）。 */
    heroSize: TextUnit = 48.sp,
    /** 副行状态小字（如「已登录 · 上次同步 12-05 21:30」）。 */
    status: String? = null,
    /** 第三行细节小字（可空）。 */
    detail: String? = null,
    /** 迷你走势（英雄卡上的折线/柱状）；点不足 2 个不画。 */
    sparkline: List<Float>? = null,
    /** 迷你图类型：smooth / line / bar。 */
    sparklineKind: String = "smooth",
    /** 卡片右上角小刷新（等效页内刷新）；null 不显示。 */
    onRefresh: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    val minimal = LocalNexioMinimalStyle.current
    val corner: Dp = if (minimal) LocalNexioMinimalCorner.current else 14.dp
    val shape = RoundedCornerShape(corner)
    val surface = if (minimal) scheme.surface else scheme.surfaceContainerHigh
    // 等宽数字（tabular）：数字变化时宽度不跳，配合 Text 自带的换字过渡
    val numberStyle = remember { TextStyle(fontFeatureSettings = "tnum") }

    Box(
        modifier = modifier
            .clip(shape)
            .background(surface)
            .then(if (minimal) Modifier.border(1.dp, scheme.outline, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    colorFilter = ColorFilter.tint(scheme.onSurfaceVariant),
                )
                Spacer(Modifier.width(6.dp))
                Text(text = title, color = scheme.onSurfaceVariant, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                if (onRefresh != null) {
                    Text(
                        text = "刷新",
                        color = scheme.primary,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onRefresh() }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            if (heroValue != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    if (!heroPrefix.isNullOrBlank()) {
                        Text(
                            text = heroPrefix,
                            color = scheme.onSurface,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(bottom = heroSize.value.dp * 0.14f, end = 2.dp),
                        )
                    }
                    Text(
                        text = heroValue,
                        color = scheme.onSurface,
                        fontSize = heroSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        style = numberStyle,
                    )
                    if (!heroUnit.isNullOrBlank()) {
                        Text(
                            text = heroUnit,
                            color = scheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(bottom = heroSize.value.dp * 0.14f, start = 3.dp),
                        )
                    }
                }
            } else if (!status.isNullOrBlank()) {
                Text(
                    text = status,
                    color = scheme.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (!status.isNullOrBlank() && heroValue != null) {
                Spacer(Modifier.height(4.dp))
                Text(text = status, color = scheme.onSurfaceVariant, fontSize = 12.sp)
            }
            if (!detail.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(text = detail, color = scheme.onSurfaceVariant, fontSize = 11.sp)
            }
            if (sparkline != null && sparkline.size >= 2) {
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(4.dp))
                com.haooz.chedule.ui.components.charts.TrendChart(
                    points = sparkline.mapIndexed { i, v -> i.toFloat() to v },
                    kind = com.haooz.chedule.ui.components.charts.TrendChartKind.SMOOTH_LINE,
                    modifier = Modifier.height(38.dp),
                    lineColor = scheme.primary,
                    showValueLabels = false,
                )
            }
        }
    }
}

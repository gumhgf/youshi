// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.components.charts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import com.haooz.chedule.ui.components.text.miuix.Text
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.theme.NexioTheme
import kotlin.math.abs

/**
 * 走势图风格。
 *
 * - [SMOOTH_LINE]：Catmull-Rom 转 cubicTo 的平滑曲线；
 * - [LINE]：折线段；
 * - [BAR]：圆角柱状图。
 */
enum class TrendChartKind { SMOOTH_LINE, LINE, BAR }

/**
 * 通用走势图（纯 Canvas 手绘，不依赖 material3）。
 *
 * 只在 [NexioTheme.colorScheme] 的 token 上取色，玻璃 / 极简两套风格自动跟随，
 * 组件内部不做风格分支。
 *
 * @param points x 为顺序索引（0..n-1），y 为数值；同一条序列内按 x 升序排列。
 * @param kind 走势风格。
 * @param modifier 外层修饰符（默认全宽、高 160dp）。
 * @param lineColor 主色；柱状、折线、曲线共用。
 * @param lowThresholdColor 低于阈值的「点 / 段」转用此色；为 null 时不做阈值着色。
 * @param markers 需要额外打点的索引（如充值点）：画一圈空心强调环。
 * @param lowThreshold 低值阈值（配合 [lowThresholdColor]）；为 null 时不判定低值，
 *   只会保留主色。[lowThresholdColor] 单独存在时无法得知「低」的基准，故两者需同时给。
 */
@Composable
fun TrendChart(
    points: List<Pair<Float, Float>>,
    kind: TrendChartKind,
    modifier: Modifier = Modifier,
    lineColor: Color = NexioTheme.colorScheme.primary,
    lowThresholdColor: Color? = null,
    markers: List<Int> = emptyList(),
    lowThreshold: Float? = null,
    /** 是否标注具体数值（峰值 + 末点）；详情页打开。 */
    showValueLabels: Boolean = true,
    /** 数值格式化（默认一位小数）。 */
    labelFormat: (Float) -> String = { String.format(java.util.Locale.US, "%.1f", it) },
) {
    val gridColor = NexioTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.12f)
    val ringColor = NexioTheme.colorScheme.surface

    Box(modifier = modifier.fillMaxWidth().height(160.dp)) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        if (points.isEmpty()) return@Canvas

        val padX = 4.dp.toPx()
        val padTop = 12.dp.toPx()
        val padBottom = 12.dp.toPx()
        val w = size.width - padX * 2f
        val h = size.height - padTop - padBottom
        val baseY = padTop + h
        val n = points.size
        val values = points.map { it.second }
        val reference = lowThreshold?.takeIf { lowThresholdColor != null && it.isFinite() }
        val hi = maxOf(values.maxOrNull() ?: 0f, reference ?: Float.NEGATIVE_INFINITY)
        val lo = minOf(values.minOrNull() ?: 0f, reference ?: Float.POSITIVE_INFINITY)
        val markerSet = markers.toSet()
        val thr = lowThreshold
        val lowColor = lowThresholdColor

        fun xAt(i: Int): Float = if (n == 1) padX + w / 2f else padX + w * i / (n - 1f)
        fun barCenter(i: Int): Float = padX + w / n * (i + 0.5f)

        fun isLow(i: Int): Boolean = thr != null && lowColor != null && values[i] < thr
        fun colorAt(i: Int): Color = if (isLow(i)) (lowColor ?: lineColor) else lineColor

        if (kind == TrendChartKind.BAR) {
            drawLine(gridColor, Offset(padX, baseY), Offset(padX + w, baseY), 1.dp.toPx())
            val yMax = maxOf(hi, 1e-4f)
            val cell = w / n
            val barW = (cell * 0.56f).coerceAtLeast(2.dp.toPx())
            values.forEachIndexed { i, v ->
                val frac = (v / yMax).coerceIn(0f, 1f)
                val barH = if (v <= 0f) 0f else (h * frac).coerceAtLeast(2.dp.toPx())
                if (barH <= 0f) return@forEachIndexed
                val left = barCenter(i) - barW / 2f
                val top = baseY - barH
                drawRoundRect(
                    color = colorAt(i),
                    topLeft = Offset(left, top),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(minOf(barW / 2f, barH / 2f)),
                )
                if (markerSet.contains(i)) {
                    val c = Offset(barCenter(i), top)
                    drawCircle(ringColor, radius = 2.dp.toPx(), center = c)
                    drawCircle(lineColor, radius = 4.dp.toPx(), center = c, style = Stroke(width = 1.5.dp.toPx()))
                }
            }
            return@Canvas
        }

        // 折线 / 平滑曲线：三条横向网格
        for (i in 0..2) {
            val y = padTop + h * i / 2f
            drawLine(gridColor, Offset(padX, y), Offset(padX + w, y), 1.dp.toPx())
        }

        val span = hi - lo
        val flat = abs(span) < 1e-4f
        fun yAt(v: Float): Float =
            if (flat) padTop + h / 2f
            else baseY - h * ((v - lo) / span).coerceIn(0f, 1f)

        val pts = points.indices.map { Offset(xAt(it), yAt(values[it])) }

        // 阈值参考线（虚线）
        if (thr != null && lowColor != null) {
            val ty = yAt(thr)
            drawLine(
                color = lowColor.copy(alpha = 0.55f),
                start = Offset(padX, ty),
                end = Offset(padX + w, ty),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
        }

        // 逐段绘制，低值段整段转红
        for (i in 0 until n - 1) {
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val segLow = thr != null && lowColor != null &&
                (values[i] < thr || values[i + 1] < thr)
            val color = if (segLow) (lowColor ?: lineColor) else lineColor
            if (kind == TrendChartKind.SMOOTH_LINE) {
                val p0 = pts.getOrElse(i - 1) { pts[i] }
                val p3 = pts.getOrElse(i + 2) { pts[i + 1] }
                val path = Path().apply {
                    moveTo(p1.x, p1.y)
                    cubicTo(
                        p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
                        p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
                        p2.x, p2.y,
                    )
                }
                drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            } else {
                drawLine(color, p1, p2, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
        }

        // 数据点 + 标记点
        pts.forEachIndexed { i, p ->
            val c = colorAt(i)
            drawCircle(c, radius = 2.2.dp.toPx(), center = p)
            if (markerSet.contains(i)) {
                drawCircle(ringColor, radius = 2.dp.toPx(), center = p)
                drawCircle(lineColor, radius = 4.dp.toPx(), center = p, style = Stroke(width = 1.5.dp.toPx()))
            }
        }
    }
    // 具体数值：峰值与末点各标一处（用 Compose Text 叠在 Canvas 上，跨平台、不依赖 nativeCanvas）
    if (showValueLabels && points.isNotEmpty()) {
        val peakIdx = points.indices.maxByOrNull { points[it].second } ?: 0
        val peakText = labelFormat(points[peakIdx].second)
        val lastText = labelFormat(points.last().second)
        Text(
            text = peakText,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 2.dp),
        )
        Text(
            text = lastText,
            color = NexioTheme.colorScheme.onSurface,
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 2.dp),
        )
    }
    }
}

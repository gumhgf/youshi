// Copyright 2026, NexioSchedule fork contributors
// SPDX-License-Identifier: AGPL-3.0

package com.haooz.chedule.ui.activities.today

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.theme.NexioTheme

/**
 * 极简天气线图标（0.5.5）：与 [com.haooz.nexioui.icon.MinimalIcons] 同一套
 * 设计语言（24 视口、1.8 线宽、方端点、圆转角、无填充，点为例外），替代
 * 极简风格下天气的光栅图标族（Res.drawable.icon_* 共 18 张）。玻璃风格
 * 不读本文件，原光栅图标保留。
 *
 * [minimalWeatherIcon] 与 [weatherIconRes] 走**同一套关键词级联与同一
 * 判断顺序**（强度从重到轻），保证两风格下同一天气文字命中同一语义，
 * 只是绘制换成线框：雨按 2/3/4 滴、雪按 2/3/4 点区分强度。
 */
object MinimalWeatherIcons {

    val Sunny: ImageVector by lazy {
        strokeIcon("MinimalWeatherSunny") {
            circle(12f, 12f, 3.6f)
            // 八向光芒（内 5.6 / 外 7.4 半径）
            moveTo(17.6f, 12f); lineTo(19.4f, 12f)
            moveTo(6.4f, 12f); lineTo(4.6f, 12f)
            moveTo(12f, 6.4f); lineTo(12f, 4.6f)
            moveTo(12f, 17.6f); lineTo(12f, 19.4f)
            moveTo(15.96f, 8.04f); lineTo(17.24f, 6.76f)
            moveTo(8.04f, 15.96f); lineTo(6.76f, 17.24f)
            moveTo(8.04f, 8.04f); lineTo(6.76f, 6.76f)
            moveTo(15.96f, 15.96f); lineTo(17.24f, 17.24f)
        }
    }

    val Moon: ImageVector by lazy {
        strokeIcon("MinimalWeatherMoon") {
            moveTo(21f, 12.8f)
            arcToRelative(9f, 9f, 0f, true, true, -9.8f, -9.8f)
            arcToRelative(7f, 7f, 0f, false, false, 9.8f, 9.8f)
            close()
        }
    }

    val PartlyCloudy: ImageVector by lazy {
        strokeIcon("MinimalWeatherPartlyCloudy") {
            circle(8.2f, 7.8f, 2.3f)
            moveTo(8.2f, 4.4f); lineTo(8.2f, 3.2f)
            moveTo(4.8f, 7.8f); lineTo(3.6f, 7.8f)
            moveTo(5.8f, 5.4f); lineTo(4.9f, 4.5f)
            moveTo(10.6f, 5.4f); lineTo(11.5f, 4.5f)
            cloud(1.6f, 2.4f)
        }
    }

    val CloudyNight: ImageVector by lazy {
        strokeIcon("MinimalWeatherCloudyNight") {
            moveTo(12.6f, 9.9f)
            arcToRelative(4.6f, 4.6f, 0f, true, true, -5f, -5f)
            arcToRelative(3.6f, 3.6f, 0f, false, false, 5f, 5f)
            close()
            cloud(1.6f, 2.4f)
        }
    }

    val Overcast: ImageVector by lazy {
        strokeIcon("MinimalWeatherOvercast") { cloud(0f, 0f) }
    }

    val RainLight: ImageVector by lazy {
        strokeIcon("MinimalWeatherRainLight") {
            cloud(0f, -2.6f)
            rainDrops(9.5f, 14.5f)
        }
    }

    val RainModerate: ImageVector by lazy {
        strokeIcon("MinimalWeatherRainModerate") {
            cloud(0f, -2.6f)
            rainDrops(8f, 12f, 16f)
        }
    }

    val RainHeavy: ImageVector by lazy {
        strokeIcon("MinimalWeatherRainHeavy") {
            cloud(0f, -2.6f)
            rainDrops(7f, 10.7f, 14.3f, 18f)
        }
    }

    val SnowLight: ImageVector by lazy {
        snowIcon("MinimalWeatherSnowLight", 9.5f to 20f, 14.5f to 20f)
    }

    val SnowModerate: ImageVector by lazy {
        snowIcon("MinimalWeatherSnowModerate", 8f to 20f, 12f to 21f, 16f to 20f)
    }

    val SnowHeavy: ImageVector by lazy {
        snowIcon("MinimalWeatherSnowHeavy", 7f to 19.6f, 10.7f to 21.2f, 14.3f to 19.6f, 18f to 21.2f)
    }

    val Storm: ImageVector by lazy {
        strokeIcon("MinimalWeatherStorm") {
            cloud(0f, -2.6f)
            moveTo(13f, 13f)
            lineTo(9.8f, 17.6f)
            lineTo(12.2f, 17.6f)
            lineTo(10.8f, 21.4f)
            lineTo(15.2f, 16.2f)
            lineTo(12.8f, 16.2f)
            lineTo(14.4f, 13f)
            close()
        }
    }

    val Fog: ImageVector by lazy {
        strokeIcon("MinimalWeatherFog") {
            cloud(0f, -2.2f)
            moveTo(6.5f, 19.6f); lineTo(17.5f, 19.6f)
            moveTo(8.5f, 22f); lineTo(15.5f, 22f)
        }
    }

    /** 霾/浮尘：云 + 一排悬浮点。 */
    val Haze: ImageVector by lazy {
        dotsIcon("MinimalWeatherHaze", cloudDy = -2.2f, dots = arrayOf(8f to 20.6f, 12f to 20.6f, 16f to 20.6f))
    }

    /** 沙尘：云 + 下方三条短横线（被风吹起的尘线）。 */
    val Dust: ImageVector by lazy {
        strokeIcon("MinimalWeatherDust") {
            cloud(0f, -2.2f)
            moveTo(5.5f, 19.4f); lineTo(11f, 19.4f)
            moveTo(9f, 21.8f); lineTo(15.5f, 21.8f)
            moveTo(14.5f, 19.4f); lineTo(18.5f, 19.4f)
        }
    }

    /** 雨夹雪：一滴雨 + 一点雪。 */
    val Sleet: ImageVector by lazy {
        dotsIcon(
            "MinimalWeatherSleet",
            cloudDy = -2.6f,
            drops = floatArrayOf(9.5f),
            dots = arrayOf(14.5f to 20.2f),
        )
    }

    /** 冰雹/冻雨：三点冰粒。 */
    val Hail: ImageVector by lazy {
        dotsIcon("MinimalWeatherHail", cloudDy = -2.6f, dots = arrayOf(8.5f to 19.8f, 12f to 21.4f, 15.5f to 19.8f))
    }
}

/**
 * 天气文字 → 极简线图标：级联与 [weatherIconRes] 逐条对应（顺序即语义，
 * 改一处必须同步另一处）。冰雹与雷在光栅侧共用暴风雨图标，线框侧拆开
 * （冰雹 = [MinimalWeatherIcons.Hail]、雷 = [MinimalWeatherIcons.Storm]），
 * 语义更准、仍属同一象。
 */
internal fun minimalWeatherIcon(type: String, isNight: Boolean = false): ImageVector = when {
    type.contains("雷") -> MinimalWeatherIcons.Storm
    type.contains("冰雹") -> MinimalWeatherIcons.Hail
    type.contains("冻") -> MinimalWeatherIcons.Hail
    type.contains("雨夹雪") -> MinimalWeatherIcons.Sleet
    type.contains("霾") -> MinimalWeatherIcons.Haze
    type.contains("沙尘") || type.contains("扬沙") -> MinimalWeatherIcons.Dust
    type.contains("浮尘") -> MinimalWeatherIcons.Haze
    type.contains("雾") -> MinimalWeatherIcons.Fog
    type.contains("暴雨") || type.contains("大雨") -> MinimalWeatherIcons.RainHeavy
    type.contains("中雨") -> MinimalWeatherIcons.RainModerate
    type.contains("小雨") || type.contains("阵雨") || type.contains("雨") -> MinimalWeatherIcons.RainLight
    type.contains("暴雪") || type.contains("大雪") -> MinimalWeatherIcons.SnowHeavy
    type.contains("中雪") -> MinimalWeatherIcons.SnowModerate
    type.contains("小雪") || type.contains("阵雪") || type.contains("雪") -> MinimalWeatherIcons.SnowLight
    type.contains("风") -> MinimalWeatherIcons.Overcast
    type.contains("阴") -> MinimalWeatherIcons.Overcast
    type.contains("多云") -> if (isNight) MinimalWeatherIcons.CloudyNight else MinimalWeatherIcons.PartlyCloudy
    type.contains("晴") -> if (isNight) MinimalWeatherIcons.Moon else MinimalWeatherIcons.Sunny
    else -> MinimalWeatherIcons.Overcast
}

/** 极简天气图标的统一渲染：线色跟随当前墨色（onSurface），尺寸与光栅版一致。 */
@Composable
internal fun MinimalWeatherIcon(type: String, isNight: Boolean, size: Dp) {
    Image(
        imageVector = minimalWeatherIcon(type, isNight),
        contentDescription = null,
        modifier = Modifier.size(size),
        colorFilter = ColorFilter.tint(NexioTheme.colorScheme.onSurface),
    )
}

private fun strokeIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Square,
            strokeLineJoin = StrokeJoin.Round,
        ) { block() }
    }.build()

/** 云 + 实心点（雪/霾/冰雹）组合图标。 */
private fun dotsIcon(
    name: String,
    cloudDy: Float,
    drops: FloatArray = floatArrayOf(),
    dots: Array<Pair<Float, Float>>,
): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
    path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        cloud(0f, cloudDy)
        rainDrops(*drops)
    }
    path(fill = SolidColor(Color.Black)) {
        dots.forEach { (cx, cy) ->
            val r = 1.05f
            moveTo(cx - r, cy)
            arcToRelative(r, r, 0f, true, true, r * 2, 0f)
            arcToRelative(r, r, 0f, true, true, -r * 2, 0f)
            close()
        }
    }
}.build()

private fun snowIcon(name: String, vararg dots: Pair<Float, Float>): ImageVector =
    dotsIcon(name, cloudDy = -2.6f, dots = arrayOf(*dots))

/** 描边圆（两段半圆弧）。 */
private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcToRelative(r, r, 0f, true, true, r * 2, 0f)
    arcToRelative(r, r, 0f, true, true, -r * 2, 0f)
    close()
}

/** 斜落雨滴：每滴一条短斜线。 */
private fun PathBuilder.rainDrops(vararg xs: Float) {
    xs.forEach { x ->
        moveTo(x, 18.8f)
        lineTo(x - 1.1f, 21.6f)
    }
}

/**
 * 云轮廓（三段贝塞尔隆起 + 平底），(dx, dy) 平移——雨雪变体上移让位给
 * 降水符号，多云变体右下移让位给左上角的太阳/月亮。
 */
private fun PathBuilder.cloud(dx: Float, dy: Float) {
    moveTo(7.2f + dx, 19.2f + dy)
    lineTo(16.6f + dx, 19.2f + dy)
    curveTo(19.6f + dx, 19.2f + dy, 21f + dx, 17.2f + dy, 20.6f + dx, 14.9f + dy)
    curveTo(20.3f + dx, 12.9f + dy, 18.7f + dx, 11.7f + dy, 16.9f + dx, 11.9f + dy)
    curveTo(16.2f + dx, 8.6f + dy, 13.6f + dx, 6.6f + dy, 10.7f + dx, 7.2f + dy)
    curveTo(8.2f + dx, 7.7f + dy, 6.6f + dx, 9.6f + dy, 6.9f + dx, 12.1f + dy)
    curveTo(5.2f + dx, 12.6f + dy, 4.2f + dx, 14.3f + dy, 4.5f + dx, 16.2f + dy)
    curveTo(4.8f + dx, 18.1f + dy, 5.8f + dx, 19.2f + dy, 7.2f + dx, 19.2f + dy)
    close()
}

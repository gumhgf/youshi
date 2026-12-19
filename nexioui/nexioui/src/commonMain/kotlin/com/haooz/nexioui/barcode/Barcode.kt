// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.nexioui.barcode

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.LocalNexioMinimalCorner
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.NexioTheme

/** 码面尺寸档位。 */
enum class BarcodeSize(val barHeight: Dp) {
    /** 紧凑：列表/卡片内。 */
    COMPACT(56.dp),

    /** 标准：详情页。 */
    NORMAL(88.dp),

    /** 大码：驿站扫码距离远时。 */
    LARGE(120.dp),
}

/**
 * 码面外框（**条码与二维码共用**）。
 *
 * 不变式（两条风格都成立）：
 * - 码面永远是**纯白底**（扫码对比度），黑色内容由调用方画；
 * - 主题只影响**外框**：圆角、边框、留白。
 *
 * 两套风格的差异：
 * | | 玻璃包（缺省） | 极简线框 |
 * |---|---|---|
 * | 圆角 | 18dp | [LocalNexioMinimalCorner]（缺省 4dp） |
 * | 外框 | 无边框，靠白底 + 阴影与背景分离 | 1dp `outline` 实线 |
 * | 内留白 | 14dp | 10dp |
 *
 * 深色主题下白块会显得突兀，所以玻璃包外圈补一层**柔和阴影**（`shadow`），
 * 让白块「有边界」而不是「贴上去」；极简包不加阴影，用实线收边。
 */
@Composable
private fun CodeFrame(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val minimal = LocalNexioMinimalStyle.current
    val scheme = NexioTheme.colorScheme
    val radius = if (minimal) LocalNexioMinimalCorner.current else 18.dp
    val pad = if (minimal) 10.dp else 14.dp
    val shape = RoundedCornerShape(radius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (minimal) {
                    // 极简线框：1dp 实线（与库里其它线框控件同口径）
                    Modifier.border(BorderStroke(1.dp, scheme.outline), shape)
                } else {
                    // 玻璃包：库里的 SurfaceDefaults.ShadowElevation = 0dp（不用阴影）。
                    // 白块在深色主题下会突兀，用一圈极淡描边让它「有边界」，不抢玻璃质感。
                    Modifier.border(BorderStroke(1.dp, scheme.onSurface.copy(alpha = 0.08f)), shape)
                },
            )
            .background(Color.White)
            .padding(pad),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * 一维条码（CODE128）。
 *
 * **码面固定纯白底 + 纯黑条**：扫码依赖对比度，跟着主题走（深色主题文字是浅的）
 * 就扫不出来。主题只影响外框（见 [CodeFrame]）。
 *
 * @param modules 模块序列，true = 黑条（由调用方的编码器产出，如 `Code128.encode`）
 * @param barHeight 条码高度；默认取 [BarcodeSize.NORMAL]
 * @param quietZone 条码两侧留白（静区）；静区少于 10 个模块容易扫不出
 */
@Composable
fun Barcode(
    modules: BooleanArray,
    modifier: Modifier = Modifier,
    barHeight: Dp = BarcodeSize.NORMAL.barHeight,
    quietZone: Dp = 10.dp,
) {
    CodeFrame(modifier = modifier) {
        BarcodeCanvas(modules = modules, barHeight = barHeight, quietZone = quietZone)
    }
}

/**
 * 只画条（**含白底**，黑条之外的区域不是透明）。
 *
 * ⚠️ 必须自己铺白底：如果外层不是白色（比如直接放在 Card 上），
 * 静区会变成卡片底色，扫码识别率下降。
 */
@Composable
fun BarcodeCanvas(
    modules: BooleanArray,
    modifier: Modifier = Modifier,
    barHeight: Dp = BarcodeSize.NORMAL.barHeight,
    quietZone: Dp = 10.dp,
) {
    Canvas(modifier = modifier.fillMaxWidth().height(barHeight)) {
        if (modules.isEmpty()) return@Canvas
        // 先铺白底：静区必须是白色
        drawRect(Color.White, Offset.Zero, Size(size.width, size.height))
        val zone = quietZone.toPx()
        val avail = size.width - zone * 2
        if (avail <= 0f) return@Canvas
        // 模块宽度优先取整数像素（避免粗细不均导致扫不出），放不下时退回小数
        val ideal = avail / modules.size
        val w = if (ideal >= 1f) kotlin.math.floor(ideal) else ideal
        if (w <= 0f) return@Canvas
        var x = zone + (avail - w * modules.size) / 2f
        for (isBar in modules) {
            if (isBar) drawRect(Color.Black, Offset(x, 0f), Size(w, size.height))
            x += w
        }
    }
}

/**
 * 二维码显示（与 [Barcode] 同一套外框口径）。
 *
 * @param bitmap 由调用方生成的二维码位图（zxing 等）
 * @param size 二维码边长
 */
@Composable
fun QrCodeImage(
    bitmap: ImageBitmap?,
    modifier: Modifier = Modifier,
    size: Dp = 190.dp,
) {
    CodeFrame(modifier = modifier) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(size),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

/**
 * 身份码整块：标签 → 码面 → 码文本 → 有效期。
 *
 * **码的类型由调用方决定**（条码传 [modules]，二维码传 [qrBitmap]，或两者都不传只显示文本），
 * 这样条码与二维码都走同一个块，不必各写一遍标签/文本/有效期。
 *
 * @param label 平台/用途名（如「顺丰」）
 * @param content 码内容文本（人工核对用）
 * @param expiresInSec 剩余秒数：null 不显示，≤0 显示「已过期」
 */
@Composable
fun IdentityCodeBlock(
    label: String,
    content: String,
    modifier: Modifier = Modifier,
    modules: BooleanArray? = null,
    qrBitmap: ImageBitmap? = null,
    qrSize: Dp = 190.dp,
    barHeight: Dp = BarcodeSize.NORMAL.barHeight,
    expiresInSec: Long? = null,
) {
    val scheme = NexioTheme.colorScheme
    val minimal = LocalNexioMinimalStyle.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (minimal) 4.dp else 6.dp),
    ) {
        NexioText(
            text = label,
            style = NexioTheme.textStyles.footnote2,
            color = scheme.onSurfaceVariant,
        )
        when {
            qrBitmap != null -> QrCodeImage(bitmap = qrBitmap, size = qrSize)
            modules != null -> Barcode(modules = modules, barHeight = barHeight)
        }
        NexioText(
            text = content,
            style = NexioTheme.textStyles.body2,
            color = scheme.onSurface,
        )
        expiresInSec?.let { sec ->
            NexioText(
                text = if (sec > 0) "约 ${sec / 60} 分钟后需刷新" else "已过期，请刷新",
                style = NexioTheme.textStyles.footnote2,
                color = if (sec > 0) scheme.onSurfaceVariant else scheme.error,
            )
        }
    }
}
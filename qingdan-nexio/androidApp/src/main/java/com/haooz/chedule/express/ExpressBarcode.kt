// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.barcode.Barcode
import com.haooz.nexioui.barcode.IdentityCodeBlock
import com.haooz.nexioui.barcode.QrCodeImage

/**
 * 身份码展示（0.8.x）：**全部委托给 nexioui 的 barcode 组件**，本文件只做编码适配。
 *
 * 之前这里是自绘 Canvas，现已抽进库（`nexioui/barcode`）：
 * - 玻璃包 / 极简线框两套外框自动切换（读 `LocalNexioMinimalStyle`）
 * - 码面固定黑白（扫码对比度），主题只影响外框
 * - 圆角、边框、留白都走库里的风格口径，各模块不用各写一套
 */
@Composable
fun ExpressIdentityBlock(
    platformLabel: String,
    code: String,
    expiresInSec: Long?,
    modifier: Modifier = Modifier,
) {
    val modules = remember(code) { Code128.encode(code) }
    IdentityCodeBlock(
        label = platformLabel,
        content = code,
        modifier = modifier,
        modules = modules,
        expiresInSec = expiresInSec,
    )
}

/** 二维码身份码块（淘宝菜鸟用 QR）。渲染交给库组件，这里只负责生成位图。 */
@Composable
fun ExpressQrIdentityBlock(
    platformLabel: String,
    code: String,
    expiresInSec: Long?,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(code) { renderQrBitmap(code)?.asImageBitmap() }
    val scheme = com.haooz.nexioui.theme.NexioTheme.colorScheme
    // 二维码场景：标签 → 二维码 → 码文本 → 有效期，用 Column 顺序排列
    androidx.compose.foundation.layout.Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
    ) {
        com.haooz.nexioui.text.NexioText(
            text = platformLabel,
            style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
            color = scheme.onSurfaceVariant,
        )
        QrCodeImage(bitmap = bitmap, modifier = Modifier.fillMaxWidth(), size = 190.dp)
        com.haooz.nexioui.text.NexioText(
            text = code,
            style = com.haooz.nexioui.theme.NexioTheme.textStyles.body2,
            color = scheme.onSurface,
        )
        expiresInSec?.let { sec ->
            com.haooz.nexioui.text.NexioText(
                text = if (sec > 0) "约 ${sec / 60} 分钟后需刷新" else "已过期，请刷新",
                style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
                color = if (sec > 0) scheme.onSurfaceVariant else scheme.error,
            )
        }
    }
}

/**
 * 用 ZXing 渲染二维码位图（白底黑点、2 模块边距）。
 *
 * 只在**生成**二维码时用 zxing（本项目不做扫码识别）；渲染失败返回 null，由 UI 降级提示。
 */
internal fun renderQrBitmap(content: String, size: Int = 560): android.graphics.Bitmap? = runCatching {
    val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
        content,
        com.google.zxing.BarcodeFormat.QR_CODE,
        size,
        size,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 2),
    )
    android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.RGB_565).also { bmp ->
        val pixels = IntArray(size * size)
        var p = 0
        for (y in 0 until size) for (x in 0 until size) {
            pixels[p++] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    }
}.getOrNull()

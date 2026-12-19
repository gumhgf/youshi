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

/** 二维码身份码块（淘宝菜鸟用 QR）。统一走库里的 IdentityCodeBlock，不再自己拼布局。 */
@Composable
fun ExpressQrIdentityBlock(
    platformLabel: String,
    code: String,
    expiresInSec: Long?,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(code) { renderQrBitmap(code)?.asImageBitmap() }
    IdentityCodeBlock(
        label = platformLabel,
        content = code,
        modifier = modifier,
        modules = null,
        qrBitmap = bitmap,
        qrSize = 190.dp,
        expiresInSec = expiresInSec,
    )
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

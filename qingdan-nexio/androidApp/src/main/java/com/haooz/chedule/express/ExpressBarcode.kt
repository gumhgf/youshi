// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * CODE128 条码（Canvas 自绘，0.8.x）。
 *
 * 为什么不用 zxing：只有这一种码型，自算模块序列 + Canvas 直接画即可；
 * 编码见 [com.haooz.chedule.express.Code128]（纯 Kotlin，已与参考实现逐位对齐）。
 *
 * **适配双风格**：条码的黑必须固定用**纯黑 + 纯白底**——不能用 theme 的 onSurface/surface，
 * 因为主题的深色底在浅色主题下可能不是纯白、深色主题下文字是浅色，扫不出来。
 * 所以这里显式 `Color.Black` / `Color.White`，与趋势图等走 token 的图不同（扫码需要对比度）。
 */
@Composable
fun ExpressBarcode(
    content: String,
    modifier: Modifier = Modifier,
    barWidth: androidx.compose.ui.unit.Dp = 1.5.dp,
) {
    val modules = remember(content) { Code128.encode(content) }
    Canvas(modifier = modifier.fillMaxWidth().height(96.dp)) {
        if (modules.isEmpty()) return@Canvas
        val avail = size.width
        val natural = modules.size * barWidth.toPx()
        val w = if (natural <= avail) barWidth.toPx() else avail / modules.size
        val totalW = w * modules.size
        val startX = (avail - totalW) / 2f
        // 白底（扫码对比度需要，不随主题变）
        drawRect(Color.White, Offset(0f, 0f), Size(size.width, size.height))
        var x = startX
        for (isBar in modules) {
            if (isBar) drawRect(Color.Black, Offset(x, 0f), Size(w, size.height))
            x += w
        }
    }
}

/** 身份码卡片里的条码 + 文案（平台名 / 码内容 / 有效期提示）。 */
@Composable
fun ExpressIdentityBlock(
    platformLabel: String,
    code: String,
    expiresInSec: Long?,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(platformLabel, fontSize = 12.sp, color = scheme.onSurfaceVariant)
        ExpressBarcode(content = code, modifier = Modifier.fillMaxWidth())
        Text(
            text = code,
            fontSize = 12.sp,
            color = scheme.onSurface,
        )
        expiresInSec?.let {
            Text(
                text = if (it > 0) "约 ${it / 60} 分钟后需刷新" else "已过期，请刷新",
                fontSize = 11.sp,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}
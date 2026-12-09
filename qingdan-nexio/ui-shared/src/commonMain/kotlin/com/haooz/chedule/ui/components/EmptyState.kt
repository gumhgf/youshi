// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 统一空态 / 占位块（0.6.33）。
 *
 * 只描述「没有内容」这件事，不承担业务逻辑：调用方给标题（与可选说明），
 * 组件负责与当前风格一致的容器。
 *
 * 双风格走的是 [Card] 自带的形态分支——玻璃档是柔光卡片、极简档是线框面
 * （纯色面 + 1dp 强线 + 线框圆角），**本组件不写任何 `if (isMinimal)`**，
 * 与「风格由组件内部决定、页面不判风格」的约定一致。
 *
 * @param title 主标题，例如「即将推出」或「暂无数据」。
 * @param description 可选说明，例如具体待上线的功能清单。
 */
@Composable
fun EmptyState(
    title: String,
    description: String? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 14.dp,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = title,
                color = scheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            if (!description.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = description,
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
    }
}
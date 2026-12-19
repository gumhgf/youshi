// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 附近水表卡片（用水页与我的页共用）。
 *
 * 显示「真实设备名 + 信号强度 + MAC」，**点整张卡即绑定**。
 * 信号分档沿用上游阈值：≥-70 强 / ≥-85 中 / 其余弱。
 */
@Composable
internal fun ShowerNearbyCard(
    found: NearbyShower,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val signalColor = when {
        found.rssi >= -70 -> scheme.primary
        found.rssi >= -85 -> scheme.error.copy(alpha = 0.75f)
        else -> scheme.error
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled) { onClick() },
        insideMargin = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = MinimalIcons.Water,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(scheme.onSurfaceVariant),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = found.displayName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "信号强度：${found.rssi} dBm",
                    fontSize = 12.sp,
                    color = signalColor,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = found.mac,
                    fontSize = 11.sp,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("绑定", fontSize = 12.sp, color = scheme.primary)
        }
    }
}
// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Ok
import com.haooz.nexioui.icon.extended.Copy
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 取件码卡片（0.8.0）。
 *
 * 信息层级（照调研报告 §1.7，但颜色/圆角/字阶全部走现有 token）：
 * 左图标块 → 中列（驿站/商品名 + 单号·时间）→ 右列**取件码大字**（24sp 等宽粗体，全页最大）。
 *
 * 短信来源的卡多一行原文摘要（2 行省略）；平台来源的卡显示平台名。
 */
@Composable
fun ExpressPickupCard(
    pickup: ExpressPickup,
    onCopy: (String) -> Unit,
    onMarkPicked: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val clipboard = LocalClipboardManager.current

    // 左滑标记已取 / 右滑复制取件码（复用清单任务行的滑动手势组件）
    com.haooz.chedule.ui.components.SwipeActionRow(
        key = pickup.id,
        leftActions = listOf(
            com.haooz.chedule.ui.components.SwipeAction(
                label = if (pickup.picked) "撤销" else "已取",
                icon = com.haooz.nexioui.icon.NexioIcons.Ok,
                color = androidx.compose.ui.graphics.Color(0xFF3E9B4F),
                onClick = onMarkPicked,
            ),
        ),
        rightActions = listOf(
            com.haooz.chedule.ui.components.SwipeAction(
                label = "复制",
                icon = com.haooz.nexioui.icon.NexioIcons.Copy,
                color = null, // 走主题 primary
                onClick = {
                    clipboard.setText(AnnotatedString(pickup.code))
                    onCopy(pickup.code)
                },
            ),
        ),
    ) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左：图标块（首字或包裹图标；极简风格下由 Card 的线框形态自动降级）
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                val initial = pickup.carrier.take(1).ifBlank { "" }
                if (initial.isNotEmpty()) {
                    Text(initial, style = com.haooz.nexioui.theme.NexioTheme.textStyles.body2, fontWeight = FontWeight.Medium, color = scheme.onSurfaceVariant)
                } else {
                    androidx.compose.foundation.Image(
                        imageVector = MinimalIcons.MoveToList,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(scheme.onSurfaceVariant),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))

            // 中：驿站 / 快递公司 + 摘要
            Column(Modifier.weight(1f)) {
                Text(
                    text = pickup.station.ifBlank {
                        if (pickup.source == ExpressSource.SMS) "短信识别" else "手动添加"
                    },
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = buildString {
                    if (pickup.carrier.isNotBlank()) append(pickup.carrier)
                    if (pickup.carrier.isNotBlank() && pickup.note != null) append(" · ")
                    pickup.note?.let { append(it) }
                }
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // 短信来源多一行原文摘要（2 行省略，点击复制全文）
                pickup.smsExcerpt?.let { excerpt ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = excerpt,
                        style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable {
                            clipboard.setText(AnnotatedString(excerpt))
                            onCopy(excerpt)
                        },
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            // 右：取件码大字（全页最大，点击数复制）
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = pickup.code,
                    // title2（24sp）+ 等宽数字：取件码要人工核对，字宽一致才不串行
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.title2.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = scheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(pickup.code))
                            onCopy(pickup.code)
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 用库里的文字按钮：11sp 小字 + 紧凑内边距，与卡片右侧对齐
                    com.haooz.nexioui.button.FlatTextButton(
                        text = "已取",
                        onClick = onMarkPicked,
                        minWidth = 0.dp,
                        minHeight = 0.dp,
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                        textStyle = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        textColor = scheme.primary,
                    )
                    com.haooz.nexioui.button.FlatTextButton(
                        text = "删除",
                        onClick = onDelete,
                        minWidth = 0.dp,
                        minHeight = 0.dp,
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                        textStyle = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        textColor = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    }
}
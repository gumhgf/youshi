// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 「快捷跳转 · 其他平台订单」入口区（0.8.x）。
 *
 * - 四列网格：平台色块 + 首字 + 名称；
 * - 右上角「编辑」切编辑模式：可隐藏入口、调整顺序（本地持久化）；
 * - 深链失败自动降级（见 [QuickJump.open]），全失败提示未安装。
 */
@Composable
fun ExpressQuickJump(
    jumpEdit: Boolean,
    onEdit: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    var toast by remember { mutableStateOf<String?>(null) }
    // 隐藏与顺序状态（本机持久化）
    var hidden by remember { mutableStateOf(loadHidden(context)) }
    var order by remember { mutableStateOf(loadOrder(context)) }

    // 按保存的顺序排；未记录的排后面
    val entries = remember(order, hidden) {
        val all = QuickJump.entries
        val sorted = all.sortedBy { e ->
            order.indexOf(e.id).let { if (it < 0) Int.MAX_VALUE else it }
        }
        if (jumpEdit) sorted else sorted.filterNot { it.id in hidden }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallTitle("快捷跳转 · 其他平台订单")
        Text(
            text = if (jumpEdit) "完成" else "编辑",
            fontSize = 12.sp,
            color = scheme.primary,
            modifier = Modifier
                .clickable { onEdit() }
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.chunked(4).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { entry ->
                    val isHidden = entry.id in hidden
                    val accent = quickJumpColor(entry.id)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (jumpEdit) {
                                    // 编辑模式：点一下切换隐藏
                                    hidden = if (isHidden) hidden - entry.id else hidden + entry.id
                                    saveHidden(context, hidden)
                                } else {
                                    QuickJump.open(context, entry) {
                                        toast = "未安装 ${entry.name}"
                                    }
                                }
                            }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isHidden) scheme.outline.copy(alpha = 0.12f)
                                    else accent.copy(alpha = 0.15f),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = entry.name.take(1),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isHidden) scheme.onSurfaceVariant else accent,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isHidden) "已隐藏" else entry.name,
                            fontSize = 11.sp,
                            color = if (isHidden) scheme.onSurfaceVariant else scheme.onSurface,
                            maxLines = 1,
                        )
                        if (jumpEdit) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "‹",
                                    fontSize = 13.sp,
                                    color = scheme.primary,
                                    modifier = Modifier
                                        .clickable { order = move(context, entry.id, -1) }
                                        .padding(2.dp),
                                )
                                Text(
                                    "›",
                                    fontSize = 13.sp,
                                    color = scheme.primary,
                                    modifier = Modifier
                                        .clickable { order = move(context, entry.id, 1) }
                                        .padding(2.dp),
                                )
                            }
                        }
                    }
                }
                // 补齐每行（保持四列网格对齐）
                repeat(4 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    toast?.let { msg ->
        LaunchedEffect(msg) {
            kotlinx.coroutines.delay(1500)
            toast = null
        }
        Text(msg, fontSize = 11.sp, color = scheme.error)
    }
}

/** 各平台色块色（小面积点缀，不整卡染色）。 */
private fun quickJumpColor(id: String): Color = when (id) {
    "douyin" -> Color(0xFFFE2C55)
    "xhs" -> Color(0xFFFF2442)
    "ks" -> Color(0xFFFF4906)
    "bili" -> Color(0xFF00A1D6)
    "dewu" -> Color(0xFF00C8CF)
    "vip" -> Color(0xFFFF0066)
    else -> Color(0xFF666666)
}

private fun loadHidden(context: android.content.Context): Set<String> =
    context.getSharedPreferences("express_quickjump", android.content.Context.MODE_PRIVATE)
        .getString("hidden", "").orEmpty().split(",").filter { it.isNotBlank() }.toSet()

private fun saveHidden(context: android.content.Context, hidden: Set<String>) {
    context.getSharedPreferences("express_quickjump", android.content.Context.MODE_PRIVATE)
        .edit().putString("hidden", hidden.joinToString(",")).apply()
}

private fun loadOrder(context: android.content.Context): List<String> =
    context.getSharedPreferences("express_quickjump", android.content.Context.MODE_PRIVATE)
        .getString("order", "").orEmpty().split(",").filter { it.isNotBlank() }

private fun move(
    context: android.content.Context,
    id: String,
    delta: Int,
): List<String> {
    val prefs = context.getSharedPreferences("express_quickjump", android.content.Context.MODE_PRIVATE)
    val current = prefs.getString("order", "").orEmpty().split(",").filter { it.isNotBlank() }.toMutableList()
    // 若还没存过顺序，按默认顺序初始化
    if (current.isEmpty()) current.addAll(QuickJump.entries.map { it.id })
    val i = current.indexOf(id)
    if (i < 0) return current
    val j = i + delta
    if (j < 0 || j >= current.size) return current
    val tmp = current[i]
    current[i] = current[j]
    current[j] = tmp
    prefs.edit().putString("order", current.joinToString(",")).apply()
    return current
}
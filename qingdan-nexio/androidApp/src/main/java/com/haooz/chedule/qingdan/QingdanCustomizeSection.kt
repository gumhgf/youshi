package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.nexioui.theme.NexioTheme

/**
 * 注入到「外观设置 → 当前页设置（预览页=今日）」的分区：首页组件显隐/排序。
 *
 * 只在预览「今日」页时出现（课程表页显示课表卡片设置）；改一处即写盘并触发首页重组。
 * 用与全站设置一致的列表行语言（标题 + 说明 + 行高 48 + 分隔线 + 胶囊开关）。
 */
@Composable
fun QingdanCustomizeSection() {
    val scheme = NexioTheme.colorScheme
    var order by remember { mutableStateOf(QdHomeCards.order()) }
    var enabled by remember { mutableStateOf(QdHomeCards.enabled()) }

    fun move(from: Int, to: Int) {
        if (from !in order.indices || to !in order.indices || from == to) return
        val list = order.toMutableList()
        val v = list.removeAt(from)
        list.add(to, v)
        order = list
        QdHomeCards.setOrder(list)
    }

    fun toggle(id: String) {
        val set = enabled.toMutableSet()
        if (id in set) set.remove(id) else set.add(id)
        enabled = set
        QdHomeCards.setEnabled(set)
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("首页组件", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        Text(
            "选择今日首页显示哪些卡片，并调整先后顺序",
            fontSize = 11.5.sp,
            color = scheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
        )
        order.forEachIndexed { index, id ->
            val on = id in enabled
            Row(
                Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    QdHomeCards.label(id),
                    fontSize = 14.sp,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "↑",
                    fontSize = 15.sp,
                    color = if (index > 0) scheme.onSurfaceVariantSummary else scheme.onSurfaceVariantSummary.copy(alpha = 0.3f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = index > 0) { move(index, index - 1) }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                )
                Text(
                    "↓",
                    fontSize = 15.sp,
                    color = if (index < order.size - 1) scheme.onSurfaceVariantSummary else scheme.onSurfaceVariantSummary.copy(alpha = 0.3f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = index < order.size - 1) { move(index, index + 1) }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) scheme.primary else scheme.surface)
                        .clickable { toggle(id) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        if (on) "显示" else "隐藏",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (on) scheme.onPrimary else scheme.onSurfaceVariantSummary,
                    )
                }
            }
            if (index < order.size - 1) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(scheme.outline.copy(alpha = 0.18f)),
                )
            }
        }
    }
}

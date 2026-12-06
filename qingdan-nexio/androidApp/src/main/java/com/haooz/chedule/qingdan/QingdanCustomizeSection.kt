package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
 * 注入到「界面管理（CustomizeScheduleScreen 定制面板）底部」的扩展分区（IA 二改）：
 * 首页组件显隐/排序（内联，写盘即时生效）+ 清单管理入口。
 *
 * 这样「管理首页的设置」就回到「更多 → 课表管理 → 界面管理」这条首页路径里，
 * 不再需要单独的管理页/单独入口。
 */
@Composable
fun QingdanCustomizeSection(onOpenLists: () -> Unit) {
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

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(16.dp),
    ) {
        Text("首页组件", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        Text(
            "选择显示/排序今日首页的卡片；隐藏的仍可从「我的」进入",
            fontSize = 11.5.sp,
            color = scheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.height(8.dp))
        order.forEachIndexed { index, id ->
            val on = id in enabled
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(QdHomeCards.label(id), fontSize = 13.5.sp, color = scheme.onSurface, modifier = Modifier.weight(1f))
                Text(
                    "↑",
                    fontSize = 16.sp,
                    color = if (index > 0) scheme.onSurface else scheme.onSurfaceVariantSummary.copy(alpha = 0.35f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = index > 0) { move(index, index - 1) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
                Text(
                    "↓",
                    fontSize = 16.sp,
                    color = if (index < order.size - 1) scheme.onSurface else scheme.onSurfaceVariantSummary.copy(alpha = 0.35f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = index < order.size - 1) { move(index, index + 1) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) scheme.primary else scheme.surface)
                        .clickable { toggle(id) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        if (on) "显示中" else "已隐藏",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (on) scheme.onPrimary else scheme.onSurface,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenLists)
                .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("清单管理", fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface, modifier = Modifier.weight(1f))
            Text("全部清单 · 分组 · 标签", fontSize = 11.5.sp, color = scheme.onSurfaceVariantSummary)
            Spacer(Modifier.width(6.dp))
            Text("›", fontSize = 16.sp, color = scheme.onSurfaceVariantSummary)
        }
    }
}

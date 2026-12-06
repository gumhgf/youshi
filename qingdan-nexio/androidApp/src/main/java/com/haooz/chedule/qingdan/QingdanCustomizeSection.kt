package com.haooz.chedule.qingdan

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
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.theme.NexioTheme

/**
 * 注入到「外观设置 → 当前页设置（预览页=今日）」的分区：首页组件显隐 + 排序。
 *
 * 写法刻意与全站设置页一致（`SmallTitle` 分组 + `Card` 容器 + `SwitchPreference` 行），
 * 不再手搓一套样式。只在预览「今日」页时出现。
 */
@Composable
fun QingdanCustomizeSection(tab: Int) {
    val scheme = NexioTheme.colorScheme
    if (tab == 0) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            SmallTitle(text = "外观")
            Text(
                "今日页的外观主要来自首页组件卡片；卡片样式随全局主题，暂无可单独调节项。",
                fontSize = 12.5.sp,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        return
    }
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

    fun setOn(id: String, on: Boolean) {
        val set = enabled.toMutableSet()
        if (on) set.add(id) else set.remove(id)
        enabled = set
        QdHomeCards.setEnabled(set)
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            SmallTitle(text = "首页组件")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    order.forEach { id ->
                        SwitchPreference(
                            title = QdHomeCards.label(id),
                            summary = QdHomeCards.desc(id),
                            checked = id in enabled,
                            onCheckedChange = { on -> setOn(id, on) },
                        )
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth()) {
            SmallTitle(text = "排序")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    order.forEachIndexed { index, id ->
                        Row(
                            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                QdHomeCards.label(id),
                                fontSize = 16.sp,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "↑",
                                fontSize = 18.sp,
                                color = if (index > 0) scheme.onSurfaceVariantSummary else scheme.onSurfaceVariantSummary.copy(alpha = 0.3f),
                                modifier = Modifier
                                    .clickable(enabled = index > 0) { move(index, index - 1) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "↓",
                                fontSize = 18.sp,
                                color = if (index < order.size - 1) scheme.onSurfaceVariantSummary else scheme.onSurfaceVariantSummary.copy(alpha = 0.3f),
                                modifier = Modifier
                                    .clickable(enabled = index < order.size - 1) { move(index, index + 1) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        if (index < order.size - 1) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp)
                                    .height(0.5.dp)
                                    .background(scheme.outline.copy(alpha = 0.18f)),
                            )
                        }
                    }
                }
            }
        }
    }
}

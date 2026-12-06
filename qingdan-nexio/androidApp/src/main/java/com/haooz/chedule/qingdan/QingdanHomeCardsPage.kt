package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.nexioui.theme.NexioTheme

/**
 * 「首页组件」管理页（IA Step 2）：选择显示/隐藏 + 上下排序。
 *
 * 改一处即写盘并 bump [QdHomeCards.revision]；首页（今日注入区）据此重组。
 * 被隐藏的组件仍可从「我的」页对应入口进入（兜底）。
 */
@Composable
fun QingdanHomeCardsPage(onBack: () -> Unit) {
    DocumentPageScaffold(title = "首页组件", onBack = onBack) { scrollBehavior, _ ->
        QingdanWidthLimited {
            HomeCardsEditor(scrollBehavior)
        }
    }
}

@Composable
private fun HomeCardsEditor(scrollBehavior: SharedScrollBehavior?) {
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

    LazyColumn(
        Modifier.fillMaxSize().qingdanDocScroll(scrollBehavior),
        contentPadding = qingdanDocPadding(hasSmallTitle = true),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                "选择首页显示哪些卡片、调整先后顺序。隐藏的卡片仍可从「我的」页进入。",
                fontSize = 12.5.sp,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        itemsIndexed(order, key = { _, id -> id }) { index, id ->
            val on = id in enabled
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(QdHomeCards.label(id), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                    Text(QdHomeCards.desc(id), fontSize = 11.5.sp, color = scheme.onSurfaceVariantSummary)
                }
                // 上移 / 下移
                Text(
                    "↑",
                    fontSize = 16.sp,
                    color = if (index > 0) scheme.onSurface else scheme.onSurfaceVariantSummary.copy(alpha = 0.35f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = index > 0) { move(index, index - 1) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Text(
                    "↓",
                    fontSize = 16.sp,
                    color = if (index < order.size - 1) scheme.onSurface else scheme.onSurfaceVariantSummary.copy(alpha = 0.35f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = index < order.size - 1) { move(index, index + 1) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Spacer(Modifier.width(6.dp))
                // 显示/隐藏
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) scheme.primary else scheme.surface)
                        .clickable { toggle(id) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        if (on) "显示中" else "已隐藏",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (on) scheme.onPrimary else scheme.onSurface,
                    )
                }
            }
        }
    }
}

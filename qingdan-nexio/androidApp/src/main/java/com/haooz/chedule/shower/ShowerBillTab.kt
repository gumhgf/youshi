// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import androidx.compose.foundation.clickable
import com.haooz.chedule.ui.components.PowerCache
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocPadding
import com.haooz.chedule.qingdan.qingdanDocTopPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.EmptyState
import com.haooz.chedule.ui.components.charts.TrendChart
import com.haooz.chedule.ui.components.charts.TrendChartKind
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 洗澡 · 账单页（0.8.0，三页签第二页）。
 *
 * 结构：余额卡 → 消费趋势卡（7天/本月 · 折线/柱状）→ 账单列表（近 3 个月）。
 * 颜色全走 `NexioTheme` token；图表复用组件层的 [TrendChart]，不另写一套 Canvas。
 */
@Composable
fun ShowerBillTab(
    ctrl: ShowerController,
    backdrop: GlassBackdrop,
    onLeave: () -> Unit,
    onRefreshBills: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val summary = ctrl.trendSummary()

    DocumentPageScaffold(title = "账单", onBack = onLeave) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                // 顶距走 qingdanDocPadding（状态栏 + 折叠栏高），否则首项被标题栏遮住
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {

            // ── 余额卡 ────────────────────────────────────────────────
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "趣智校园余额",
                            fontSize = 13.sp,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (ctrl.busy) "刷新中" else "刷新",
                            fontSize = 12.sp,
                            color = scheme.primary,
                            modifier = Modifier.padding(start = 8.dp).clickableNoIndication {
                                if (!ctrl.busy) ctrl.refresh()
                            },
                        )
                    }
                    Text(
                        text = ctrl.balance?.let { "¥ ${it.amount}" } ?: "—",
                        fontSize = 36.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = ctrl.balanceUpdatedAt.takeIf { it > 0 }
                            ?.let { "更新于 ${PowerCache.formatTime(it)}" } ?: "尚无余额快照",
                        fontSize = 11.sp,
                        color = scheme.onSurfaceVariant,
                    )
                    ctrl.balanceError?.let {
                        Text("余额更新失败，保留上次结果", fontSize = 12.sp, color = scheme.error)
                    }
                }
            }

            // ── 消费趋势 ──────────────────────────────────────────────
            SmallTitle("消费趋势")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SegmentedControl(
                        options = listOf("近 7 天", "本月"),
                        selectedIndex = if (ctrl.trendRange == TrendRange.LAST_7_DAYS) 0 else 1,
                        onSelect = { ctrl.trendRange = if (it == 0) TrendRange.LAST_7_DAYS else TrendRange.THIS_MONTH },
                        backdrop = backdrop,
                    )
                    if (summary.count == 0) {
                        Text(
                            text = "这段时间还没有消费记录",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariant,
                        )
                    } else {
                        TrendChart(
                            points = summary.points.mapIndexed { i, p -> i.toFloat() to p.amount.toFloat() },
                            kind = TrendChartKind.SMOOTH_LINE,
                            modifier = Modifier.height(140.dp),
                            showValueLabels = false,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("合计 ¥%.2f".format(summary.total), fontSize = 12.sp, color = scheme.onSurface)
                            Text("${summary.count} 笔 · 笔均 ¥%.2f".format(summary.average), fontSize = 12.sp, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // ── 账单列表 ──────────────────────────────────────────────
            SmallTitle("账单记录")
            if (ctrl.billsLoading && ctrl.bills.isEmpty()) {
                Text("加载中…", fontSize = 13.sp, color = scheme.onSurfaceVariant)
            } else if (ctrl.bills.isEmpty()) {
                EmptyState(
                    title = "暂无账单记录",
                    description = "使用热水后，消费记录会出现在这里。",
                )
            } else {
                ctrl.bills.forEach { bill ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = bill.description.ifBlank { bill.consumeDate },
                                fontSize = 13.sp,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = bill.consumeDate,
                                fontSize = 11.sp,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "¥" + (bill.amount?.let { "%.2f".format(it) } ?: bill.consumeMoney),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurface,
                        )
                    }
                }
            }
            ctrl.billsError?.let {
                Text("账单加载失败：$it", fontSize = 12.sp, color = scheme.error)
            }
            com.haooz.chedule.campus.CampusTextAction(
                text = if (ctrl.billsLoading) "加载中…" else "刷新账单",
                enabled = !ctrl.billsLoading,
                onClick = onRefreshBills,
            )
        }
    }
}

/** 无按压反馈的点击（行内小动作，避免整行闪一下）。 */
private fun Modifier.clickableNoIndication(onClick: () -> Unit): Modifier {
    val source = androidx.compose.foundation.interaction.MutableInteractionSource()
    return this.then(
        Modifier.clickable(
            interactionSource = source,
            indication = null,
            onClick = onClick,
        ),
    )
}
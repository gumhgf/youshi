// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.EmptyState
import com.haooz.chedule.ui.components.PowerCache
import com.haooz.chedule.ui.components.charts.TrendChart
import com.haooz.chedule.ui.components.charts.TrendChartKind
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 洗澡 · 账单页（0.8.x 重构，学 LinYu 的 WalletScreen）。
 *
 * 结构（自上而下）：
 * 1. **余额卡**：大数字 + 刷新 + 更新时间；
 * 2. **消费趋势卡**：7 天 / 本月切换 + 趋势图 + 合计/笔数/笔均；
 * 3. **账单列表**：**每条一张可点卡片**（设备名 + 类型 + 时间 + 金额），点开看详情。
 *
 * 与重构前的差别：之前账单是「一行文字」，没有卡片框、不能点击——用户原话
 * 「也没个框架太丑了，而且也不能点击查看详情」。现在照上游的 `BillCard` 来：
 * 卡片里左侧三行（设备名 / 设备类型 / 时间），右侧金额，整卡可点。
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
    var detailBill by remember { mutableStateOf<ShowerBill?>(null) }

    DocumentPageScaffold(title = "账单", onBack = onLeave) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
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

            // ── 账单列表（每条一张卡片，可点看详情）──────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SmallTitle("账单记录")
                Text(
                    text = if (ctrl.billsLoading) "刷新中…" else "刷新",
                    fontSize = 12.sp,
                    color = scheme.primary,
                    modifier = Modifier
                        .clickable(enabled = !ctrl.billsLoading) { onRefreshBills() }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            if (ctrl.billsLoading && ctrl.bills.isEmpty()) {
                Text("加载中…", fontSize = 13.sp, color = scheme.onSurfaceVariant)
            } else if (ctrl.bills.isEmpty()) {
                EmptyState(
                    title = "暂无账单记录",
                    description = "使用热水后，消费记录会出现在这里。",
                )
            } else {
                ctrl.bills.forEach { bill ->
                    ShowerBillCard(bill = bill, onClick = { detailBill = bill })
                }
            }
            ctrl.billsError?.let {
                Text("账单加载失败：$it", fontSize = 12.sp, color = scheme.error)
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    // ── 账单详情弹窗（照 LinYu 的「账单详情」口径：设备名/类型/金额/时间/订单号）──
    detailBill?.let { bill ->
        ShowerBillDetailDialog(bill = bill, onDismiss = { detailBill = null })
    }
}

/**
 * 账单卡片（照 LinYu 的 `BillCard`）。
 *
 * 左列三行：设备名 / 设备类型（着色） / 消费时间；右列金额（强调色）。
 * **整卡可点** → 打开详情弹窗。
 */
@Composable
private fun ShowerBillCard(bill: ShowerBill, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        insideMargin = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = bill.deviceName.ifBlank { bill.consumeDate },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = bill.deviceTypeLabel,
                    fontSize = 12.sp,
                    color = if (bill.isDrinkingWater) scheme.primary else scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = bill.consumeDate.take(16),
                    fontSize = 11.sp,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "¥" + (bill.amount?.let { "%.2f".format(it) } ?: bill.consumeMoney),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.error,
            )
        }
    }
}

/**
 * 账单详情弹窗。
 *
 * 字段口径与上游一致：设备名 / 设备类型 / 消费金额 / 消费时间 / 订单号。
 * 用 `Dialog { Card { … } }`（与电费页弹窗同款样式，不用 material3 AlertDialog）。
 */
@Composable
private fun ShowerBillDetailDialog(bill: ShowerBill, onDismiss: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            insideMargin = PaddingValues(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("账单详情", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("设备名", fontSize = 13.sp, color = scheme.onSurfaceVariant)
                    Text(
                        bill.deviceName.ifBlank { "—" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("设备类型", fontSize = 13.sp, color = scheme.onSurfaceVariant)
                    Text(bill.deviceTypeLabel, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("消费金额", fontSize = 13.sp, color = scheme.onSurfaceVariant)
                    Text(
                        "¥" + (bill.amount?.let { "%.2f".format(it) } ?: bill.consumeMoney),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("消费时间", fontSize = 13.sp, color = scheme.onSurfaceVariant)
                    Text(bill.consumeDate.take(19), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("订单号", fontSize = 13.sp, color = scheme.onSurfaceVariant)
                    Text(bill.orderId, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    com.haooz.nexioui.button.Button(
                        onClick = onDismiss,
                        minHeight = 0.dp,
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                    ) { Text("确定") }
                }
            }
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
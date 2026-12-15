// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.EmptyState
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 快递 · 包裹页（骨架，默认落地页）。
 *
 * 结构（自上而下，与调研报告 §3.3.5 一致）：
 * 运单查询卡 → 三分段（待取 / 运输中 / 已签收）→ 分组列表。
 *
 * 本节点只立骨架：三个分段给真实空态；短信识别、手动添加、平台列表在后续节点填入。
 *
 * @param onExit 模块内返回一律退出模块。
 */
@Composable
fun ExpressParcelPage(
    backdrop: GlassBackdrop,
    onExit: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    val repo = remember { ExpressRepository(context) }

    var segment by remember { mutableIntStateOf(0) }
    val pending = remember { repo.pending() }
    val picked = remember { repo.picked() }

    DocumentPageScaffold(title = "快递", onBack = onExit) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            // 运单号查询（骨架：输入框与按钮在节点 7 接查询链路）
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "查运单",
                        fontSize = 13.sp,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "输入运单号可查取件码。查询链路将在聚合节点接入。",
                        fontSize = 11.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            // 三段：待取 / 运输中 / 已签收
            SegmentedControl(
                options = listOf(
                    "待取 ${pending.size}",
                    "运输中 0",
                    "已签收 ${picked.size}",
                ),
                selectedIndex = segment,
                onSelect = { segment = it },
                backdrop = backdrop,
            )

            when (segment) {
                0 -> {
                    SmallTitle("待取件")
                    if (pending.isEmpty()) {
                        EmptyState(
                            title = "暂无待取件",
                            description = "开启短信识别或手动添加，取件码会出现在这里。",
                        )
                    }
                }
                1 -> {
                    SmallTitle("运输中")
                    EmptyState(
                        title = "暂无在途包裹",
                        description = "接入平台后，在途包裹会显示在这里。",
                    )
                }
                else -> {
                    SmallTitle("已签收")
                    if (picked.isEmpty()) {
                        EmptyState(title = "还没有已取记录")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

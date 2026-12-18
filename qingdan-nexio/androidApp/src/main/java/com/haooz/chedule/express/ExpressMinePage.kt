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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 快递 · 我的页（骨架）。
 *
 * 四平台账号管理 + 设置入口。账号登录表单与设置项在后续节点接入；
 * 本节点先把结构立住（与调研报告 §3.3.5 / §3.3.7 一致）。
 *
 * @param onExit 模块内返回一律退出模块。
 */
@Composable
fun ExpressMinePage(ctrl: ExpressController, onExit: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    DocumentPageScaffold(title = "我的", onBack = onExit) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            SmallTitle("平台账号")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "顺丰 · 淘宝菜鸟 · 京东 · 拼多多",
                        fontSize = 13.sp,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "登录后可在「身份码」页出示取件条码。凭据只加密保存在本机，退出即删。",
                        fontSize = 11.sp,
                        color = scheme.onSurfaceVariant,
                        lineHeight = 18.sp,
                    )
                }
            }

            SmallTitle("设置")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                Column {
                    ArrowPreference(
                        title = "从短信读取取件码",
                        summary = "默认关闭；打开后才申请读取短信权限，只提取取件码，不上传",
                        enabled = false,
                    )
                    ArrowPreference(
                        title = "扫描范围",
                        summary = "3 天",
                        enabled = false,
                    )
                    ArrowPreference(
                        title = "超期自动移出待取",
                        summary = "超过 14 天未取自动移出",
                        enabled = false,
                    )
                    ArrowPreference(
                        title = "取件码提醒",
                        summary = "有新取件码时提醒",
                        enabled = false,
                    )
                }
            }
            Text(
                text = "设置项将在后续节点接入；此处先给结构占位。",
                fontSize = 11.sp,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

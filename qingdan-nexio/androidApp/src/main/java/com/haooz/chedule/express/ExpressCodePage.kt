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
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.EmptyState
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 快递 · 身份码页（骨架）。
 *
 * 四个平台（顺丰 / 淘宝菜鸟 / 京东 / 拼多多）的身份码同屏展示。
 * 本节点只立骨架：平台未接入时给引导文案；CODE128 条码按平台在节点 3 起接入。
 *
 * @param onExit 模块内返回一律退出模块（不逐页签回退）。
 */
@Composable
fun ExpressCodePage(onExit: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    DocumentPageScaffold(title = "身份码", onBack = onExit) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            SmallTitle("平台身份码")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "在你常去的驿站，出示对应平台的取件身份码即可取件。",
                        fontSize = 13.sp,
                        color = scheme.onSurfaceVariant,
                        lineHeight = 20.sp,
                    )
                    Text(
                        text = "尚未接入任何平台。四个平台的身份码将在此同屏显示；登录入口在「我的」页。",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            EmptyState(
                title = "还没有可用的身份码",
                description = "去「我的」登录顺丰 / 淘宝菜鸟 / 京东 / 拼多多后，这里会显示各自的取件条码。",
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
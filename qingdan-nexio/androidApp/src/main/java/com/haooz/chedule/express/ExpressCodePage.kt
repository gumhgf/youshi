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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.express.platform.model.CodeType
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocPadding
import com.haooz.chedule.qingdan.qingdanDocTopPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.EmptyState
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 快递 · 身份码页（0.8.x：接真实平台取码）。
 *
 * 四个平台（顺丰 / 淘宝菜鸟 / 京东 / 拼多多）各一块：已登录的显示条码 + 码文本 + 有效期，
 * 未登录或取码失败的给引导。「我的」页负责登录。
 */
@Composable
fun ExpressCodePage(ctrl: ExpressController, onExit: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    // 进页面取一次码（有 30 秒节流）；切回本页重新进也走这里
    LaunchedEffect(Unit) { ctrl.refreshCodes() }

    DocumentPageScaffold(title = "身份码", onBack = onExit) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                // 顶距必须走 qingdanDocPadding 的口径（状态栏 + 折叠栏高），
                // 否则首项会钻到标题栏下面
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmallTitle("平台身份码")
            Text(
                text = "在你常去的驿站，出示对应平台的取件身份码即可取件。条码约 3 分钟刷新一次。",
                style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariant,
                lineHeight = 18.sp,
            )

            if (ctrl.needCainiaoActivate) {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("淘宝账号在菜鸟侧还没有档案", style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1, color = scheme.onSurface)
                        Text(
                            "去菜鸟驿站完成一次取件或开通档案后，才能生成菜鸟身份码。",
                            style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 按平台顺序渲染：已登录取到码的显条码，其余给状态
            Platform.entries.forEach { p ->
                val code = ctrl.codes[p]
                val err = ctrl.codeErrors[p]
                val loggedIn = ctrl.isLoggedIn(p)
                if (code != null) {
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                        // 淘宝是 QR、其余是 CODE128——两种都要渲染，否则淘宝永远显示"取码中"
                        when (code.type) {
                            CodeType.BARCODE -> ExpressIdentityBlock(
                                platformLabel = p.label,
                                code = code.content,
                                expiresInSec = code.expireAt?.let { (it - System.currentTimeMillis()) / 1000 },
                            )
                            CodeType.QR -> ExpressQrIdentityBlock(
                                platformLabel = p.label,
                                code = code.content,
                                expiresInSec = code.expireAt?.let { (it - System.currentTimeMillis()) / 1000 },
                            )
                            CodeType.IMAGE_URL -> Text(
                                text = "${p.label}：该平台返回的是图片码，暂不支持显示",
                                style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                } else if (loggedIn) {
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                        Text(
                            text = err?.let { "${p.label}：$it" } ?: "${p.label}：取码中…",
                            style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                            color = if (err != null) scheme.error else scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val anyCode = ctrl.codes.isNotEmpty()
            if (!anyCode && !ctrl.codesLoading && !ctrl.isLoggedInAny()) {
                EmptyState(
                    title = "还没有可用的身份码",
                    description = "去「我的」登录顺丰 / 淘宝菜鸟 / 京东 / 拼多多后，这里会显示各自的取件条码。",
                )
            }
        }
    }
}
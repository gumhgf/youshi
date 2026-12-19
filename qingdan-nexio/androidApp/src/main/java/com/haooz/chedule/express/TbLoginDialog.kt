// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.express.platform.taobao.TbAccountOption
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.launch

/**
 * 淘宝菜鸟登录对话框（0.8.x）：手机号 + 短信码。
 *
 * 三种结果都要处理（与上游一致）：
 * - **Done**：直接登录成功；
 * - **NeedSelect**：手机号绑定多个账号 → 弹原生选择列表；
 * - **RiskCheck**：命中身份验证页 → 全屏 WebView 人工过，完成后用 Cookie 收尾。
 */
@Composable
fun TbLoginDialog(ctrl: ExpressController, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var sms by remember { mutableStateOf("") }
    var smsSent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var accounts by remember { mutableStateOf<List<TbAccountOption>?>(null) }
    var riskUrl by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.defaultColors(),
            insideMargin = PaddingValues(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("淘宝菜鸟登录", style = com.haooz.nexioui.theme.NexioTheme.textStyles.headline2, color = scheme.onSurface)
                TextField(
                    value = phone,
                    onValueChange = { phone = it.filter(Char::isDigit).take(11) },
                    modifier = Modifier.fillMaxWidth(),
                    label = "手机号",
                    singleLine = true,
                )
                com.haooz.nexioui.button.Button(
                    onClick = {
                        busy = true; msg = null
                        scope.launch {
                            ctrl.tbSendSms(phone)
                                .onSuccess { smsSent = true; msg = "验证码已发送" }
                                .onFailure { msg = "发送失败：${it.message}" }
                            busy = false
                        }
                    },
                    enabled = !busy && phone.length == 11,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 0.dp,
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = com.haooz.nexioui.button.ButtonDefaults.buttonColors(),
                ) { Text(if (smsSent) "重新发送" else "发送验证码") }

                if (smsSent) {
                    TextField(
                        value = sms,
                        onValueChange = { sms = it.take(6) },
                        modifier = Modifier.fillMaxWidth(),
                        label = "短信验证码",
                        singleLine = true,
                    )
                    com.haooz.nexioui.button.Button(
                        onClick = {
                            busy = true; msg = null
                            scope.launch {
                                ctrl.tbLogin(phone, sms)
                                    .onSuccess { out ->
                                        when (out) {
                                            is ExpressController.TbLoginOutcome.Done -> onSuccess()
                                            is ExpressController.TbLoginOutcome.NeedSelect -> accounts = out.accounts
                                            is ExpressController.TbLoginOutcome.RiskCheck -> riskUrl = out.url
                                        }
                                    }
                                    .onFailure { msg = "登录失败：${it.message}" }
                                busy = false
                            }
                        },
                        enabled = !busy && sms.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 0.dp,
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                    ) { Text("登录") }
                }

                // 多账号选择
                accounts?.let { list ->
                    Text("该手机号绑定了多个淘宝账号，请选择：", style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1, color = scheme.onSurfaceVariant)
                    list.forEach { acc ->
                        Text(
                            text = acc.nick + if (acc.mostFrequent) "（常用）" else "",
                            style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                            color = scheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) {
                                    busy = true
                                    scope.launch {
                                        ctrl.tbSelectAccount(acc.uniqId)
                                            .onSuccess { out ->
                                                when (out) {
                                                    is ExpressController.TbLoginOutcome.Done -> onSuccess()
                                                    is ExpressController.TbLoginOutcome.RiskCheck -> riskUrl = out.url
                                                    else -> {}
                                                }
                                            }
                                            .onFailure { msg = "选账号失败：${it.message}" }
                                        busy = false
                                    }
                                }
                                .padding(vertical = 8.dp),
                        )
                    }
                }

                msg?.let { Text(it, style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2, color = scheme.onSurfaceVariant) }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.haooz.nexioui.button.FlatTextButton(
                        text = "关闭",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    riskUrl?.let { url ->
        ExpressWebSheet(
            initialUrl = url,
            title = "淘宝 · 身份验证",
            onClose = { riskUrl = null },
            onPageUrl = { pageUrl ->
                // 页面跳到淘宝首页即视为登录完成；用当前 WebView Cookie 收尾
                if (pageUrl.contains("taobao.com") && !pageUrl.contains("login")) {
                    val cookies = android.webkit.CookieManager.getInstance()
                        .getCookie("https://www.taobao.com/").orEmpty()
                    if (cookies.isNotBlank()) {
                        riskUrl = null
                        busy = true
                        scope.launch {
                            ctrl.tbCompleteRiskCheck(cookies)
                                .onSuccess { onSuccess() }
                                .onFailure { msg = "验证收尾失败：${it.message}" }
                            busy = false
                        }
                    }
                }
            },
        )
    }
}
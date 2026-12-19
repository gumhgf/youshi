// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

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
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * 顺丰登录对话框（0.8.x）：手机号 → 极验滑块 → 短信码 → 登录。
 *
 * 极验 v4 四件套（lot_number / captcha_output / pass_token / gen_time）由
 * `assets/sf_geetest.html` 经 JS 桥回传；pass_token **一次性**，失败需重新过滑块。
 */
@Composable
fun SfLoginDialog(ctrl: ExpressController, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var sms by remember { mutableStateOf("") }
    var gt by remember { mutableStateOf<Map<String, String>?>(null) }
    var showCaptcha by remember { mutableStateOf(false) }
    var smsSent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.defaultColors(),
            insideMargin = PaddingValues(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("顺丰登录", style = com.haooz.nexioui.theme.NexioTheme.textStyles.headline2, color = scheme.onSurface)
                Text(
                    text = "先完成安全验证，再接收短信验证码。",
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariant,
                )
                TextField(
                    value = phone,
                    onValueChange = { phone = it.filter(Char::isDigit).take(11) },
                    modifier = Modifier.fillMaxWidth(),
                    label = "手机号",
                    singleLine = true,
                )
                com.haooz.nexioui.button.Button(
                    onClick = { showCaptcha = true },
                    enabled = !busy && phone.length == 11,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 0.dp,
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = com.haooz.nexioui.button.ButtonDefaults.buttonColors(),
                ) { Text(if (gt == null) "开始安全验证" else "重新验证") }

                if (gt != null) {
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
                                ctrl.sfSendSms(phone, gt)
                                    .onSuccess { smsSent = true; msg = "验证码已发送" }
                                    .onFailure { msg = "发送失败：${it.message}" }
                                busy = false
                            }
                        },
                        enabled = !busy && !smsSent,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 0.dp,
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = com.haooz.nexioui.button.ButtonDefaults.buttonColors(),
                    ) { Text(if (smsSent) "已发送" else "发送验证码") }
                    com.haooz.nexioui.button.Button(
                        onClick = {
                            busy = true; msg = null
                            scope.launch {
                                ctrl.sfLogin(phone, sms)
                                    .onSuccess { busy = false; onSuccess() }
                                    .onFailure { busy = false; msg = "登录失败：${it.message}" }
                                busy = false
                            }
                        },
                        enabled = !busy && smsSent && sms.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 0.dp,
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                    ) { Text("登录") }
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

    if (showCaptcha) {
        ExpressWebSheet(
            initialUrl = "https://appassets.androidplatform.net/assets/sf_geetest.html?v=${System.currentTimeMillis()}",
            title = "顺丰 · 安全验证",
            serveAssets = true,
            onClose = { showCaptcha = false },
            onJsMessage = { json ->
                val o = runCatching { JSONObject(json) }.getOrNull()
                val err = o?.optString("error").orEmpty()
                if (err.isNotBlank()) {
                    msg = "验证失败：$err"
                    showCaptcha = false
                } else {
                    val lot = o?.optString("lot_number").orEmpty()
                    val out = o?.optString("captcha_output").orEmpty()
                    val pass = o?.optString("pass_token").orEmpty()
                    val gen = o?.optString("gen_time").orEmpty()
                    if (lot.isNotBlank() && pass.isNotBlank()) {
                        gt = mapOf(
                            "lot_number" to lot,
                            "captcha_output" to out,
                            "pass_token" to pass,
                            "gen_time" to gen,
                        )
                        msg = "验证通过，请发送验证码"
                        showCaptcha = false
                    }
                }
            },
        )
    }
}
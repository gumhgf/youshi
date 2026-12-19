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
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * 京东登录对话框（0.8.x）：手机号 → 滑块（WebView 截 vt）→ 发码 → 短信码登录。
 *
 * 也提供「手动粘贴 Cookie」兜底（pt_key + pin，不校验直接落库，与上游口径一致）。
 *
 * 滑块页 `wx-captcha-v1.html` 只在成功时检查 `wx.miniProgram`，注入假对象即可截获 vt；
 * vt 可能出现在 postMessage 的多层嵌套里，按三层兜底取（上游踩过的坑）。
 */
@Composable
fun JdLoginDialog(ctrl: ExpressController, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var sms by remember { mutableStateOf("") }
    var captchaUrl by remember { mutableStateOf<String?>(null) }
    var smsSent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var manualOpen by remember { mutableStateOf(false) }
    var ptKey by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.defaultColors(),
            insideMargin = PaddingValues(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("京东登录", style = com.haooz.nexioui.theme.NexioTheme.textStyles.headline2, color = scheme.onSurface)
                Text(
                    text = "手机号 → 滑块验证 → 短信验证码。",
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
                    onClick = {
                        busy = true; msg = null
                        scope.launch {
                            ctrl.jdPrepareSms(phone)
                                .onSuccess { captchaUrl = it }
                                .onFailure { msg = "准备失败：${it.message}" }
                            busy = false
                        }
                    },
                    enabled = !busy && phone.length == 11,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 0.dp,
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = com.haooz.nexioui.button.ButtonDefaults.buttonColors(),
                ) { Text("开始验证") }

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
                                ctrl.jdVerifySms(sms)
                                    .onSuccess { onSuccess() }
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

                Text(
                    text = if (manualOpen) "收起手动粘贴" else "手动粘贴 Cookie（备用）",
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                    color = scheme.primary,
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .clickable { manualOpen = !manualOpen },
                )
                if (manualOpen) {
                    TextField(
                        value = ptKey,
                        onValueChange = { ptKey = it.trim() },
                        modifier = Modifier.fillMaxWidth(),
                        label = "pt_key",
                        singleLine = true,
                    )
                    TextField(
                        value = pin,
                        onValueChange = { pin = it.trim() },
                        modifier = Modifier.fillMaxWidth(),
                        label = "pt_pin",
                        singleLine = true,
                    )
                    com.haooz.nexioui.button.Button(
                        onClick = {
                            busy = true; msg = null
                            scope.launch {
                                ctrl.jdLoginWithCookie(ptKey, pin)
                                    .onSuccess { onSuccess() }
                                    .onFailure { msg = "登录失败：${it.message}" }
                                busy = false
                            }
                        },
                        enabled = !busy && ptKey.isNotBlank() && pin.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 0.dp,
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = com.haooz.nexioui.button.ButtonDefaults.buttonColors(),
                    ) { Text("用 Cookie 登录") }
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

    captchaUrl?.let { url ->
        ExpressWebSheet(
            initialUrl = url,
            title = "京东 · 安全验证",
            injectOnFinished = JD_WX_INJECT,
            mobileChromeMask = true,
            onClose = { captchaUrl = null },
            onJsMessage = { json ->
                val o = runCatching { JSONObject(json) }.getOrNull()
                // vt 可能在三层里：顶层 / data / data.data
                val vt = o?.optString("vt").orEmpty()
                    .ifEmpty { o?.optJSONObject("data")?.optString("vt").orEmpty() }
                    .ifEmpty { o?.optJSONObject("data")?.optJSONObject("data")?.optString("vt").orEmpty() }
                if (vt.isBlank()) {
                    msg = "验证未通过，请重试"
                    captchaUrl = null
                    return@ExpressWebSheet
                }
                captchaUrl = null
                busy = true
                scope.launch {
                    ctrl.jdSendSmsWithVt(vt)
                        .onSuccess { smsSent = true; msg = "验证码已发送" }
                        .onFailure { msg = "发送失败：${it.message}" }
                    busy = false
                }
            },
        )
    }
}

/** 注入假 wx.miniProgram，滑块成功时把 vt 回传给原生桥。 */
private const val JD_WX_INJECT =
    "try{window.__CAP_VT=null;" +
        "window.wx={miniProgram:{postMessage:function(m){" +
        "try{window.__CAP_MSG=m;" +
        "if(m&&m.data&&m.data.data&&m.data.data.vt)window.__CAP_VT=m.data.data.vt;" +
        "window.AndroidCaptcha&&window.AndroidCaptcha.onCaptcha(JSON.stringify(m&&m.data))" +
        "}catch(e){}}," +
        "navigateBack:function(){}}};}catch(e){}"


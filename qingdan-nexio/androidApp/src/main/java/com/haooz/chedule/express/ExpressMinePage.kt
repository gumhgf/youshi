// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.launch

/**
 * 快递 · 我的页（0.8.x：四平台登录 + 设置）。
 *
 * 每个平台一张卡：登录态 + 登录/退出入口。登录方式按 adapter 的形态分：
 * - 顺丰：手机号 + 极验滑块 → 短信码（`SfAdapter.sendSmsCode(phone, gt)`）
 * - 淘宝菜鸟：手机号 + 短信码（`TaobaoAdapter.smsLogin`，多账号/风控走弹窗）
 * - 京东：手机号 → 滑块（WebView 截 vt）→ 短信码；或手动粘贴 pt_key/pin
 * - 拼多多：扫码登录（二维码由 PddQrClient 生成，需 QR 渲染）
 */
@Composable
fun ExpressMinePage(ctrl: ExpressController, onExit: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var smsEnabled by remember { mutableStateOf(ExpressPrefs.smsEnabled()) }
    val smsPerm = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            ExpressPrefs.setSmsEnabled(true)
            smsEnabled = true
        } else {
            ExpressPrefs.setSmsEnabled(false)
            smsEnabled = false
        }
    }

    LaunchedEffect(Unit) { ctrl.session.verifyAll(force = true) }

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
            Platform.entries.forEach { p ->
                ExpressPlatformCard(ctrl = ctrl, platform = p)
            }

            SmallTitle("设置")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                Column {
                    com.haooz.nexioui.switchpreference.SwitchPreference(
                        title = "从短信读取取件码",
                        summary = "默认关闭；打开后才申请读取短信权限，只提取取件码，不上传",
                        checked = smsEnabled,
                        onCheckedChange = { on ->
                            if (on) smsPerm.launch(Manifest.permission.READ_SMS)
                            else {
                                ExpressPrefs.setSmsEnabled(false)
                                smsEnabled = false
                            }
                        },
                    )
                    ArrowPreference(
                        title = "扫描范围",
                        summary = "${ExpressPrefs.smsDays()} 天",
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
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** 单个平台的账号卡：登录态 + 登录/退出。 */
@Composable
private fun ExpressPlatformCard(ctrl: ExpressController, platform: Platform) {
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loginFormOpen by remember(platform) { mutableStateOf(false) }
    var phone by remember(platform) { mutableStateOf("") }
    var smsCode by remember(platform) { mutableStateOf("") }
    var busy by remember(platform) { mutableStateOf(false) }
    var message by remember(platform) { mutableStateOf<String?>(null) }
    var smsSent by remember(platform) { mutableStateOf(false) }

    val loggedIn = ctrl.isLoggedIn(platform)

    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = platform.label,
                    fontSize = 15.sp,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (loggedIn) "已登录" else "未登录",
                    fontSize = 12.sp,
                    color = if (loggedIn) scheme.primary else scheme.onSurfaceVariant,
                )
            }
            if (loggedIn) {
                Text(
                    text = "退出登录",
                    fontSize = 13.sp,
                    color = scheme.error,
                    modifier = Modifier
                        .clickable(enabled = !busy) {
                            ctrl.logout(platform)
                            message = "已退出"
                        }
                        .padding(vertical = 4.dp),
                )
            } else {
                Text(
                    text = when (platform) {
                        Platform.SF -> "手机号 + 极验滑块 + 短信验证码"
                        Platform.TAOBAO -> "手机号 + 短信验证码"
                        Platform.JD -> "手机号 + 滑块 + 短信验证码"
                        Platform.PDD -> "扫码登录（拼多多 App 扫二维码）"
                    },
                    fontSize = 11.sp,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = if (loginFormOpen) "收起" else "登录",
                    fontSize = 13.sp,
                    color = scheme.primary,
                    modifier = Modifier
                        .clickable { loginFormOpen = !loginFormOpen }
                        .padding(vertical = 4.dp),
                )
                if (loginFormOpen) {
                    if (platform == Platform.PDD) {
                        Text(
                            text = "拼多多扫码登录需要二维码渲染能力，稍后接入。",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariant,
                        )
                    } else {
                        com.haooz.nexioui.textfield.TextField(
                            value = phone,
                            onValueChange = { v -> phone = v.filter(Char::isDigit).take(11) },
                            modifier = Modifier.fillMaxWidth(),
                            label = "手机号",
                            singleLine = true,
                        )
                        com.haooz.nexioui.textfield.TextField(
                            value = smsCode,
                            onValueChange = { smsCode = it.take(6) },
                            modifier = Modifier.fillMaxWidth(),
                            label = "短信验证码",
                            singleLine = true,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.haooz.nexioui.button.Button(
                                onClick = {
                                    busy = true
                                    message = null
                                    scope.launch {
                                        val r = ctrl.sendSmsCode(platform, phone)
                                        busy = false
                                        r.onSuccess {
                                            smsSent = true
                                            message = "验证码已发送"
                                        }.onFailure { message = "发送失败：${it.message}" }
                                    }
                                },
                                enabled = !busy && phone.length == 11,
                                minHeight = 0.dp,
                                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = com.haooz.nexioui.button.ButtonDefaults.buttonColors(),
                            ) { Text("发送验证码", fontSize = 13.sp) }
                            com.haooz.nexioui.button.Button(
                                onClick = {
                                    busy = true
                                    message = null
                                    scope.launch {
                                        val r = ctrl.loginWithSmsCode(platform, phone, smsCode)
                                        busy = false
                                        r.onSuccess {
                                            message = "登录成功"
                                            loginFormOpen = false
                                            smsCode = ""
                                        }.onFailure { message = "登录失败：${it.message}" }
                                    }
                                },
                                enabled = !busy && smsSent && smsCode.isNotBlank(),
                                minHeight = 0.dp,
                                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                            ) { Text("登录", fontSize = 13.sp) }
                        }
                        if (busy) {
                            Text("请稍候…", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
            message?.let {
                Text(it, fontSize = 11.sp, color = scheme.onSurfaceVariant)
            }
        }
    }
}
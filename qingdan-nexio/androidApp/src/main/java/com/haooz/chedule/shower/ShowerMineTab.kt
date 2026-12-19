// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocPadding
import com.haooz.chedule.qingdan.qingdanDocTopPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 洗澡 · 我的页（0.8.0，三页签第三页）。
 *
 * 账号（手机号/登录态/退出）→ 水表管理（列表/绑定/移除/附近扫描）→ 通知与提醒。
 */
@Composable
fun ShowerMineTab(
    ctrl: ShowerController,
    onLeave: () -> Unit,
    onRequestScan: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    var codeInput by remember { mutableStateOf("") }
    var showBind by remember { mutableStateOf(false) }
    var secret by remember { mutableStateOf("") }
    val device = ctrl.device

    DocumentPageScaffold(title = "我的", onBack = onLeave) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                // 顶距走 qingdanDocPadding（状态栏 + 折叠栏高），否则首项被标题栏遮住
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {

            // ── 账号 ──────────────────────────────────────────────────
            SmallTitle("账号")
            if (!ctrl.loggedIn) {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "用趣智校园的手机号登录（学校需先在官方 App 里绑定过）。" +
                                "密码/登录态加密保存在本机，不进备份包。",
                            color = scheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        TextField(
                            value = ctrl.phone,
                            onValueChange = { v -> ctrl.phone = v.filter(Char::isDigit).take(11) },
                            modifier = Modifier.fillMaxWidth(),
                            label = "手机号",
                            singleLine = true,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextField(
                                value = ctrl.secret,
                                onValueChange = { ctrl.secret = it },
                                modifier = Modifier.weight(1f),
                                label = if (ctrl.smsMode) "短信验证码" else "密码",
                                singleLine = true,
                            )
                            if (ctrl.smsMode) {
                                com.haooz.chedule.campus.CampusTextAction(
                                    text = if (ctrl.smsSeconds > 0) "${ctrl.smsSeconds}s 后重发" else "发送验证码",
                                    enabled = !ctrl.busy && ctrl.validPhone && ctrl.smsSeconds == 0,
                                    onClick = { ctrl.sendSms() },
                                )
                            }
                        }
                        Text(
                            text = if (ctrl.smsMode) "使用密码登录" else "使用验证码登录",
                            color = scheme.primary,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .padding(vertical = 4.dp)
                                .clickable(enabled = !ctrl.busy) {
                                    ctrl.smsMode = !ctrl.smsMode
                                    ctrl.secret = ""
                                },
                        )
                        com.haooz.nexioui.button.Button(
                            onClick = { ctrl.login() },
                            enabled = !ctrl.busy && ctrl.validPhone && ctrl.secret.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 0.dp,
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                        ) { Text(if (ctrl.busy) "请稍候…" else "登录", fontSize = 14.sp) }
                    }
                }
            } else {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "已登录",
                                fontSize = 15.sp,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = maskedShowerPhone(ctrl.phone),
                                fontSize = 12.sp,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "退出登录",
                            fontSize = 13.sp,
                            color = scheme.error,
                            modifier = Modifier
                                .padding(vertical = 4.dp)
                                .clickable(enabled = !ctrl.busy) { ctrl.logout() },
                        )
                    }
                }
            }

            // ── 水表管理 ──────────────────────────────────────────────
            SmallTitle("水表")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = device?.let { it.name.ifBlank { it.sn } } ?: "还没有绑定水表",
                        fontSize = 15.sp,
                        color = scheme.onSurface,
                    )
                    if (device != null) {
                        Text(
                            text = "编号 ${device.sn}" + if (device.mac.isBlank()) "" else " · 蓝牙 ${device.mac}",
                            fontSize = 11.sp,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    if (ctrl.devices.size > 1) {
                        ctrl.devices.forEach { d ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = d.name.ifBlank { d.sn },
                                    fontSize = 13.sp,
                                    color = if (d.sn == ctrl.selectedSn) scheme.onSurface else scheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (d.sn == ctrl.selectedSn) {
                                    Text("默认", fontSize = 12.sp, color = scheme.primary)
                                }
                            }
                        }
                    }
                    if (showBind) {
                        TextField(
                            value = codeInput,
                            onValueChange = { codeInput = it.uppercase().take(20) },
                            modifier = Modifier.fillMaxWidth(),
                            label = "12 位设备编号",
                            singleLine = true,
                        )
                    }
                    ctrl.scanError?.let {
                        Text(it, color = scheme.error, fontSize = 12.sp)
                    }
                    // 扫描到的设备：**点一下就绑定**（旧版就是这么做的，重写时漏了）
                    if (ctrl.scanCompleted && ctrl.nearby.isEmpty()) {
                        Text(
                            "附近未发现水表，请靠近后再试",
                            color = scheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                    ctrl.nearby.forEach { found ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                .clickable(enabled = !ctrl.busy) {
                                    ctrl.bind(found.mac)
                                    showBind = false
                                }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(found.name, fontSize = 13.sp, color = scheme.onSurface)
                                Text(found.mac, fontSize = 11.sp, color = scheme.onSurfaceVariant)
                            }
                            Text("绑定", fontSize = 12.sp, color = scheme.primary)
                        }
                    }
                }
            }
            ArrowPreference(
                title = "绑定水表",
                summary = if (showBind) "收起" else "输入设备编号或扫描附近",
                onClick = { showBind = !showBind },
            )
            ArrowPreference(
                title = "扫描附近水表",
                summary = if (ctrl.scanning) "扫描中…" else "蓝牙扫描，按信号强度排序",
                onClick = onRequestScan,
            )

            // ── 通知与提醒 ────────────────────────────────────────────
            SmallTitle("通知与提醒")
            Text(
                text = "自动关停倒计时会在用水时显示；到期前提醒可在下方开关。",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
            )
            var alertOn by remember { mutableStateOf(ShowerNotifyPrefs.countdownAlertEnabled(context)) }
            var monitorOn by remember { mutableStateOf(ShowerNotifyPrefs.monitorEnabled(context)) }
            com.haooz.nexioui.switchpreference.SwitchPreference(
                title = "倒计时结束提醒",
                summary = "计时结束时提醒你水已自动关闭",
                checked = alertOn,
                onCheckedChange = {
                    alertOn = it
                    ShowerNotifyPrefs.setCountdownAlert(context, it)
                },
            )
            com.haooz.nexioui.switchpreference.SwitchPreference(
                title = "后台用水监控",
                summary = "用水期间保持运行（会有一条常驻通知）",
                checked = monitorOn,
                onCheckedChange = {
                    monitorOn = it
                    ShowerNotifyPrefs.setMonitor(context, it)
                },
            )
        }
    }
}
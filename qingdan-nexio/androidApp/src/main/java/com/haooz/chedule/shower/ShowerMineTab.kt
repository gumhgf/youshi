// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 洗澡 · 我的页（0.8.x 重构）。
 *
 * 改动（用户反馈「选项没有背景、完全平铺」+「退出登录失效」）：
 * - **所有设置项都进 Card**（之前 ArrowPreference / SwitchPreference 直接平铺在页面上，
 *   没有卡片背景，看着就是稀疏的一列文字）；
 * - **账号卡的退出登录挪到右边、做成红色按钮**（之前是左边一个可点的文字，又跟
 *   「请先关水并刷新确认」的拦截混在一起，看起来就是「点了没反应」）。
 */
@Composable
fun ShowerMineTab(
    ctrl: ShowerController,
    onLeave: () -> Unit,
    onRequestScan: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    var codeInput by remember { mutableStateOf("") }
    var showBind by remember { mutableStateOf(false) }
    val device = ctrl.device

    DocumentPageScaffold(title = "我的", onBack = onLeave) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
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
                            text = "用趣智校园的手机号登录（学校需先在官方 App 里绑定过）。",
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
                // 已登录：左边账号信息，右边**红色退出按钮**（用户要的样式）
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = maskedShowerPhone(ctrl.phone),
                                fontSize = 15.sp,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = "趣智校园",
                                fontSize = 11.sp,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        // 规格：退出登录降级，不挂大红胶囊 → 普通文字动作（低对比度）
                        Text(
                            text = "退出登录",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier
                                .clickable(enabled = !ctrl.busy) { ctrl.logout() }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // ── 水表管理（全部进卡）───────────────────────────────────
            SmallTitle("水表")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = device?.let { it.name.ifBlank { it.sn } } ?: "还没有绑定水表",
                        fontSize = 15.sp,
                        color = scheme.onSurface,
                    )
                    if (device != null) {
                        // 规格：编号与蓝牙地址默认折叠（点一下展开）
                        var showDetail by remember { mutableStateOf(false) }
                        Text(
                            text = if (showDetail) {
                                "编号 ${device.sn}" + if (device.mac.isBlank()) "" else " · 蓝牙 ${device.mac}"
                            } else {
                                "点击查看编号与蓝牙地址"
                            },
                            fontSize = 11.sp,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier
                                .clickable { showDetail = !showDetail }
                                .padding(vertical = 2.dp),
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
                        com.haooz.nexioui.button.Button(
                            onClick = {
                                ctrl.bind(codeInput)
                                codeInput = ""
                                showBind = false
                            },
                            enabled = !ctrl.busy && codeInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 0.dp,
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                        ) { Text("绑定编号", fontSize = 13.sp) }
                    }
                    ctrl.scanError?.let {
                        Text(it, color = scheme.error, fontSize = 12.sp)
                    }
                    if (ctrl.scanCompleted && ctrl.nearby.isEmpty()) {
                        Text(
                            "附近未发现水表，请靠近后再试",
                            color = scheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            // 两个入口也进卡（之前是平铺的 ArrowPreference，没有背景）
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                Column {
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
                }
            }
            // 扫到的设备：真实名 + 信号 + MAC 的卡片
            ctrl.nearby.forEach { found ->
                ShowerNearbyCard(
                    found = found,
                    enabled = !ctrl.busy,
                    onClick = {
                        ctrl.bindNearby(found)
                        showBind = false
                    },
                )
            }

            // ── 通知与提醒（全部进卡）─────────────────────────────────
            SmallTitle("通知与提醒")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                Column {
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
            Spacer(Modifier.height(16.dp))
        }
    }
}


// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocPadding
import com.haooz.chedule.qingdan.qingdanDocTopPadding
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
                // 顶距必须走 qingdanDocPadding 的口径（状态栏 + 折叠栏高），
                // 否则首项会钻到标题栏下面
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                }
            }
            // ── 提醒与巡检（0.8.x）─────────────────────────────────────
            SmallTitle("提醒与巡检")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                Column {
                    var remindOn by remember { mutableStateOf(ExpressPrefs.remindEnabled()) }
                    com.haooz.nexioui.switchpreference.SwitchPreference(
                        title = "取件码提醒",
                        summary = "后台定时检查（约 ${ExpressPrefs.patrolMinutes()} 分钟一次），有新取件时提醒",
                        checked = remindOn,
                        onCheckedChange = { on ->
                            remindOn = on
                            ExpressPrefs.setRemindEnabled(on)
                            ExpressPatrol.setEnabled(context, on)
                        },
                    )
                    var mode by remember { mutableStateOf(ExpressPrefs.remindMode()) }
                    com.haooz.chedule.ui.basic.OverlayDropdownMenu(
                        title = "提醒条件",
                        summary = when (mode) {
                            ExpressPrefs.REMIND_ANY_CHANGE -> "待取件数量有变化就提醒"
                            ExpressPrefs.REMIND_SMS_CHANGE -> "短信内容有变化就提醒"
                            else -> "只在新取件码出现时提醒"
                        },
                        entry = com.haooz.nexioui.dropdown.DropdownEntry(
                            items = listOf(
                                com.haooz.nexioui.dropdown.DropdownItem(
                                    text = "只在新取件码出现时提醒",
                                    selected = mode == ExpressPrefs.REMIND_NEW_CODE,
                                    onClick = { ExpressPrefs.setRemindMode(ExpressPrefs.REMIND_NEW_CODE); mode = ExpressPrefs.REMIND_NEW_CODE },
                                ),
                                com.haooz.nexioui.dropdown.DropdownItem(
                                    text = "待取件数量有变化就提醒",
                                    selected = mode == ExpressPrefs.REMIND_ANY_CHANGE,
                                    onClick = { ExpressPrefs.setRemindMode(ExpressPrefs.REMIND_ANY_CHANGE); mode = ExpressPrefs.REMIND_ANY_CHANGE },
                                ),
                                com.haooz.nexioui.dropdown.DropdownItem(
                                    text = "短信内容有变化就提醒",
                                    selected = mode == ExpressPrefs.REMIND_SMS_CHANGE,
                                    onClick = { ExpressPrefs.setRemindMode(ExpressPrefs.REMIND_SMS_CHANGE); mode = ExpressPrefs.REMIND_SMS_CHANGE },
                                ),
                            ),
                        ),
                        collapseOnSelection = true,
                    )
                    var patrolMin by remember { mutableStateOf(ExpressPrefs.patrolMinutes()) }
                    com.haooz.chedule.ui.basic.OverlayDropdownMenu(
                        title = "检查间隔",
                        summary = "约 ${patrolMin} 分钟一次（后台限制下可能延后）",
                        entry = com.haooz.nexioui.dropdown.DropdownEntry(
                            items = listOf(30, 60, 120).map { m ->
                                com.haooz.nexioui.dropdown.DropdownItem(
                                    text = "约 $m 分钟",
                                    selected = patrolMin == m,
                                    onClick = {
                                        ExpressPrefs.setPatrolMinutes(m)
                                        patrolMin = m
                                        // 改了间隔立刻按新值重排下一次
                                        if (ExpressPrefs.remindEnabled()) ExpressPatrol.scheduleNext(context)
                                    },
                                )
                            },
                        ),
                        collapseOnSelection = true,
                    )
                }
            }
        }
    }
}

/** 单个平台的账号卡：登录态 + 登录/退出。 */
@Composable
private fun ExpressPlatformCard(ctrl: ExpressController, platform: Platform) {
    val scheme = NexioTheme.colorScheme
    var dialogOpen by remember(platform) { mutableStateOf(false) }
    var message by remember(platform) { mutableStateOf<String?>(null) }
    val loggedIn = ctrl.isLoggedIn(platform)

    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = platform.label,
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.body2,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (loggedIn) "已登录" else "未登录",
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                    color = if (loggedIn) scheme.primary else scheme.onSurfaceVariant,
                )
            }
            if (loggedIn) {
                Text(
                    text = "退出登录",
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                    color = scheme.error,
                    modifier = Modifier
                        .clickable {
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
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = "登录",
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                    color = scheme.primary,
                    modifier = Modifier
                        .clickable { dialogOpen = true }
                        .padding(vertical = 4.dp),
                )
            }
            message?.let { Text(it, style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2, color = scheme.onSurfaceVariant) }
        }
    }

    if (dialogOpen) {
        val onSuccess = {
            dialogOpen = false
            message = "登录成功"
            ctrl.refreshCodes(force = true)
        }
        val dismiss = { dialogOpen = false }
        when (platform) {
            Platform.SF -> SfLoginDialog(ctrl, dismiss, onSuccess)
            Platform.JD -> JdLoginDialog(ctrl, dismiss, onSuccess)
            Platform.TAOBAO -> TbLoginDialog(ctrl, dismiss, onSuccess)
            Platform.PDD -> PddLoginDialog(ctrl, dismiss, onSuccess)
        }
    }
}

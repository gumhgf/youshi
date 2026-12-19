// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 快递 · 我的页（0.8.x 改版，规格见派活清单「快递三页签」）。
 *
 * - 四平台账号 **2×2 瓷砖**：平台色块 + 首字、平台名、登录状态；已登录绿点，
 *   未登录整块压暗；点瓷砖进账号管理（退出登录在管理页里，列表不挂红色退出字样）；
 * - 设置合并一张分组卡（行间发丝线）：短信读取取件码开关 / 扫描范围 / 超期自动移出待取；
 * - **修置灰 bug**：短信开关打开后「扫描范围」「超期移出」必须可点，关闭才置灰；
 * - 提醒与巡检合并一张分组卡：取件码提醒开关 + 检查间隔。
 */
@Composable
fun ExpressMinePage(ctrl: ExpressController, onExit: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    var smsEnabled by remember { mutableStateOf(ExpressPrefs.smsEnabled()) }
    var managePlatform by remember { mutableStateOf<Platform?>(null) }

    val smsPerm = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        ExpressPrefs.setSmsEnabled(granted)
        smsEnabled = granted
    }

    LaunchedEffect(Unit) { ctrl.session.verifyAll(force = true) }

    DocumentPageScaffold(title = "我的", onBack = onExit) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ── 四个平台账号：2×2 瓷砖 ────────────────────────────────
            SmallTitle("平台账号")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Platform.entries.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { p ->
                            ExpressPlatformTile(
                                platform = p,
                                loggedIn = ctrl.isLoggedIn(p),
                                modifier = Modifier.weight(1f),
                                onClick = { managePlatform = p },
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            // ── 设置（一张分组卡，行间发丝线）─────────────────────────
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
                    HorizontalDivider()
                    // 置灰逻辑：短信开关开着才可点（之前写死 enabled=false 是 bug）
                    var days by remember { mutableStateOf(ExpressPrefs.smsDays()) }
                    com.haooz.chedule.ui.basic.OverlayDropdownMenu(
                        title = "扫描范围",
                        summary = "${days} 天",
                        enabled = smsEnabled,
                        entry = com.haooz.nexioui.dropdown.DropdownEntry(
                            items = listOf(1, 3, 7).map { d ->
                                com.haooz.nexioui.dropdown.DropdownItem(
                                    text = "$d 天",
                                    selected = days == d,
                                    onClick = {
                                        ExpressPrefs.setSmsDays(d)
                                        days = d
                                    },
                                )
                            },
                        ),
                        collapseOnSelection = true,
                    )
                    HorizontalDivider()
                    var expireOn by remember { mutableStateOf(ExpressPrefs.expireEnabled()) }
                    com.haooz.nexioui.switchpreference.SwitchPreference(
                        title = "超期自动移出待取",
                        summary = if (expireOn) "超过 14 天未取自动移出" else "关闭（不自动移出）",
                        checked = expireOn,
                        onCheckedChange = { on ->
                            ExpressPrefs.setExpireEnabled(on)
                            expireOn = on
                        },
                    )
                }
            }

            // ── 提醒与巡检（一张分组卡，删掉「提醒条件」重复文字行）──────
            SmallTitle("提醒与巡检")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                Column {
                    var remindOn by remember { mutableStateOf(ExpressPrefs.remindEnabled()) }
                    com.haooz.nexioui.switchpreference.SwitchPreference(
                        title = "取件码提醒",
                        summary = "后台定时检查（约 ${ExpressPrefs.patrolMinutes()} 分钟一次）",
                        checked = remindOn,
                        onCheckedChange = { on ->
                            remindOn = on
                            ExpressPrefs.setRemindEnabled(on)
                            ExpressPatrol.setEnabled(context, on)
                        },
                    )
                    HorizontalDivider()
                    var patrolMin by remember { mutableStateOf(ExpressPrefs.patrolMinutes()) }
                    com.haooz.chedule.ui.basic.OverlayDropdownMenu(
                        title = "检查间隔",
                        summary = "约 $patrolMin 分钟一次",
                        enabled = remindOn,
                        entry = com.haooz.nexioui.dropdown.DropdownEntry(
                            items = listOf(30, 60, 120).map { m ->
                                com.haooz.nexioui.dropdown.DropdownItem(
                                    text = "约 $m 分钟",
                                    selected = patrolMin == m,
                                    onClick = {
                                        ExpressPrefs.setPatrolMinutes(m)
                                        patrolMin = m
                                        if (ExpressPrefs.remindEnabled()) ExpressPatrol.scheduleNext(context)
                                    },
                                )
                            },
                        ),
                        collapseOnSelection = true,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    // 账号管理（登录 / 退出都收在这里）
    managePlatform?.let { p ->
        ExpressPlatformManageDialog(
            ctrl = ctrl,
            platform = p,
            onDismiss = { managePlatform = null },
        )
    }
}

/** 平台瓷砖（2×2）：色块 + 首字 + 平台名 + 登录状态；未登录整块压暗。 */
@Composable
private fun ExpressPlatformTile(
    platform: Platform,
    loggedIn: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val accent = ExpressPlatformStyle.color(platform)
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() },
        insideMargin = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = if (loggedIn) 0.16f else 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ExpressPlatformStyle.initial(platform),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (loggedIn) accent else scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = platform.label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (loggedIn) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (loggedIn) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(Color(0xFF34C759)),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = if (loggedIn) "已登录" else "未登录",
                        fontSize = 11.sp,
                        color = if (loggedIn) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            }
        }
    }
}

/**
 * 平台账号管理（点瓷砖进入）：未登录 → 登录表单；已登录 → 退出登录。
 *
 * 退出登录**不在列表里挂红色字样**，收进这里（规格要求）。
 */
@Composable
private fun ExpressPlatformManageDialog(
    ctrl: ExpressController,
    platform: Platform,
    onDismiss: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    var loginOpen by remember(platform) { mutableStateOf(false) }
    val loggedIn = ctrl.isLoggedIn(platform)

    when {
        !loggedIn && loginOpen -> when (platform) {
            Platform.SF -> SfLoginDialog(ctrl, onDismiss, { onDismiss(); ctrl.refreshCodes(force = true) })
            Platform.JD -> JdLoginDialog(ctrl, onDismiss, { onDismiss(); ctrl.refreshCodes(force = true) })
            Platform.TAOBAO -> TbLoginDialog(ctrl, onDismiss, { onDismiss(); ctrl.refreshCodes(force = true) })
            Platform.PDD -> PddLoginDialog(ctrl, onDismiss, { onDismiss(); ctrl.refreshCodes(force = true) })
        }
        else -> androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                insideMargin = PaddingValues(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = platform.label,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = if (loggedIn) "已登录" else "未登录",
                        fontSize = 13.sp,
                        color = scheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        com.haooz.nexioui.button.FlatTextButton(
                            text = "关闭",
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                        if (loggedIn) {
                            com.haooz.nexioui.button.Button(
                                onClick = {
                                    ctrl.logout(platform)
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f),
                                minHeight = 0.dp,
                                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = com.haooz.nexioui.button.ButtonDefaults.buttonColors(
                                    color = scheme.error,
                                    contentColor = Color.White,
                                ),
                            ) { Text("退出登录", fontSize = 13.sp) }
                        } else {
                            com.haooz.nexioui.button.Button(
                                onClick = { loginOpen = true },
                                modifier = Modifier.weight(1f),
                                minHeight = 0.dp,
                                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                            ) { Text("登录", fontSize = 13.sp) }
                        }
                    }
                }
            }
        }
    }
}
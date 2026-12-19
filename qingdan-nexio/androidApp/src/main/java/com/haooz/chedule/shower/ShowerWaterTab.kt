// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocPadding
import com.haooz.chedule.qingdan.qingdanDocTopPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.EmptyState
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 洗澡 · 用水页（0.8.0，三页签第一页，默认落地）。
 *
 * 结构：设备卡（当前设备 + 状态 + 倒计时）→ 主按钮 → 绑定寝室 → 常用设备 → 附近设备。
 * 主操作置顶（与电费页「主数字英雄卡」同层级思路）。
 */
@Composable
fun ShowerWaterTab(
    ctrl: ShowerController,
    backdrop: GlassBackdrop,
    onExit: () -> Unit,
    onRequestStart: () -> Unit,
    onScan: () -> Unit,
    onBindRoom: () -> Unit,
    onLeave: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val device = ctrl.device

    DocumentPageScaffold(title = "用水", onBack = onLeave) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                // 顶距走 qingdanDocPadding（状态栏 + 折叠栏高），否则首项被标题栏遮住
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {

            // ── 设备卡 ────────────────────────────────────────────────
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.Image(
                            imageVector = MinimalIcons.Water,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            colorFilter = ColorFilter.tint(scheme.onSurfaceVariant),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = device?.let { it.name.ifBlank { it.sn } } ?: "还没有绑定水表",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (device != null) {
                            Text(
                                text = if (ctrl.active) "使用中" else "空闲",
                                fontSize = 12.sp,
                                color = if (ctrl.active) scheme.primary else scheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = when {
                            ctrl.confirming -> if (ctrl.active) "正在确认关水…" else "正在确认开水…"
                            ctrl.unknown -> "用水状态待确认"
                            ctrl.active && ctrl.owner -> "正在用水" + if (ctrl.orderNo.isBlank()) "" else " · 单号 ${ctrl.orderNo}"
                            ctrl.active -> "设备正在被他人使用"
                            ctrl.busy -> "正在更新…"
                            else -> "可以开水"
                        },
                        fontSize = 13.sp,
                        color = scheme.onSurfaceVariant,
                    )
                    if (ctrl.active && ctrl.owner) {
                        Text(
                            text = buildString {
                                if (ctrl.autoDisconSec > 0) {
                                    append("自动关停剩余 ")
                                    append(formatCountdown(ctrl.autoDisconSec))
                                    append(" · ")
                                }
                                append("已用 ")
                                append(formatCountdown(ctrl.elapsedSec))
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (ctrl.autoDisconSec in 1..60) scheme.error else scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // ── 主按钮 ────────────────────────────────────────────────
            if (ctrl.active && ctrl.owner) {
                Button(
                    onClick = { ctrl.stop() },
                    enabled = !ctrl.busy && !ctrl.unknown,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 0.dp,
                    cornerRadius = 12.dp,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(if (ctrl.busy) "请稍候…" else "关水 · 结算", fontSize = 15.sp)
                }
            } else {
                Button(
                    onClick = onRequestStart,
                    enabled = !ctrl.busy && !ctrl.unknown && device != null && ctrl.loggedIn,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 0.dp,
                    cornerRadius = 12.dp,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(
                        when {
                            ctrl.unknown -> "状态待确认"
                            ctrl.busy -> "请稍候…"
                            else -> "开水"
                        },
                        fontSize = 15.sp,
                    )
                }
            }

            // ── 绑定寝室（学 LinYu：只提供「选择附近」，无手输框）────────────
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                ArrowPreference(
                    title = "绑定寝室",
                    summary = ctrl.boundRoom.ifBlank { "未绑定寝室，设备列表将显示全部设备" },
                    onClick = onBindRoom,
                )
            }

            // ── 常用设备 ──────────────────────────────────────────────
            if (ctrl.favorites.isNotEmpty()) {
                SmallTitle("常用设备")
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                    Column {
                        ctrl.favorites.forEachIndexed { i, sn ->
                            val d = ctrl.devices.firstOrNull { it.sn == sn }
                            if (d != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = d.name.ifBlank { d.sn },
                                        fontSize = 13.sp,
                                        color = if (d.sn == ctrl.selectedSn) scheme.onSurface else scheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ── 附近设备 ──────────────────────────────────────────────
            SmallTitle("附近设备")
            com.haooz.chedule.campus.CampusTextAction(
                text = if (ctrl.scanning) "扫描中…" else "扫描附近水表",
                enabled = !ctrl.scanning,
                onClick = onScan,
            )
            if (ctrl.scanCompleted && ctrl.nearby.isEmpty()) {
                EmptyState(
                    title = "附近未发现水表",
                    description = "请靠近水表后再试，或在「我的」页手动输入设备编号。",
                )
            }
            // 扫到的设备卡片（学习上游写法：真实设备名 + 信号强度 + MAC，点卡片即绑定）
            ctrl.nearby.forEach { found ->
                ShowerNearbyCard(found = found, enabled = !ctrl.busy, onClick = { ctrl.bindNearby(found) })
            }

            ctrl.message?.let {
                Text(
                    text = it,
                    fontSize = 12.sp,
                    color = if (ctrl.isError) scheme.error else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 秒 → `mm:ss`（倒计时/时长的统一显示）。 */
internal fun formatCountdown(sec: Int): String {
    if (sec <= 0) return "0:00"
    return "%d:%02d".format(sec / 60, sec % 60)
}

/**
 * 附近设备卡片（学习 LinYu 的 DeviceCard，MIT）。
 *
 * 显示「真实设备名 + 信号强度 + MAC」，**点整张卡即绑定**——之前是只有一行文字、
 * 点不动（用户反馈「绑定按根本没法点击」）。
 *
 * 信号分档沿用上游阈值：≥-70 强 / ≥-85 中 / 其余弱。
 */
@Composable
internal fun ShowerNearbyCard(
    found: NearbyShower,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val signalColor = when {
        found.rssi >= -70 -> scheme.primary
        found.rssi >= -85 -> scheme.error.copy(alpha = 0.75f)
        else -> scheme.error
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .clickable(enabled = enabled) { onClick() },
        insideMargin = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左：设备图标块（类型/首字）
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(scheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Image(
                    imageVector = MinimalIcons.Water,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(scheme.onSurfaceVariant),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = found.displayName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "信号强度：${found.rssi} dBm",
                    fontSize = 12.sp,
                    color = signalColor,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = found.mac,
                    fontSize = 11.sp,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("绑定", fontSize = 12.sp, color = scheme.primary)
        }
    }
}

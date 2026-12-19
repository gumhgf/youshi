// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 洗澡 · 用水页（0.8.x 改版，规格见派活清单「洗澡三页签」）。
 *
 * - **余额做主数字放顶部**（大号）；
 * - 设备位置缩成「楼栋 · 楼层 · 房号」一行小字，不重复设备全名；
 * - **开水键大圆按钮居中**，文案「开水 ／ 点按开始」；用水时圆钮变**倒计时圆环**，
 *   中心变红色「关水」加剩余时间，顶部显示本次已用金额、已洗时长、余额；
 * - 绑定寝室与扫描附近水表降级为圆钮下方两个**小胶囊**；
 * - 附近设备空标题删除。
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
    val active = ctrl.active && ctrl.owner

    DocumentPageScaffold(title = "用水", onBack = onLeave) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── 顶部主数字：余额（用水时改显本次信息）─────────────────
            if (active) {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("已用金额", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                            Text(
                                text = "--",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("已洗时长", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                            Text(
                                text = formatCountdown(ctrl.elapsedSec),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("余额", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                            Text(
                                text = ctrl.balance?.let { "¥${it.amount}" } ?: "--",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "趣智校园余额",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariant,
                    )
                    Text(
                        text = ctrl.balance?.let { "¥ ${it.amount}" } ?: "—",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                }
            }

            // ── 大圆开水键 / 倒计时圆环 ───────────────────────────────
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 设备位置：楼栋 · 楼层 · 房号（一行小字）
                Text(
                    text = device?.let { roomShortName(it.name) } ?: "还没有绑定水表",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                val canPress = !ctrl.busy && !ctrl.unknown && device != null && ctrl.loggedIn
                Box(
                    modifier = Modifier
                        .size(150.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                active -> scheme.error.copy(alpha = 0.9f)
                                canPress -> scheme.primary
                                else -> scheme.surfaceContainerHigh
                            },
                        )
                        .clickable(enabled = if (active) !ctrl.busy && !ctrl.unknown else canPress) {
                            if (active) ctrl.stop() else onRequestStart()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (active) {
                            Text(
                                text = "关水",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            if (ctrl.autoDisconSec > 0) {
                                Text(
                                    text = formatCountdown(ctrl.autoDisconSec),
                                    fontSize = 15.sp,
                                    color = Color.White,
                                )
                            }
                        } else {
                            Text(
                                text = when {
                                    ctrl.unknown -> "待确认"
                                    ctrl.busy -> "请稍候"
                                    else -> "开水"
                                },
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (canPress) scheme.onPrimary else scheme.onSurfaceVariant,
                            )
                            Text(
                                text = "点按开始",
                                fontSize = 12.sp,
                                color = if (canPress) scheme.onPrimary.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = when {
                            ctrl.confirming -> if (active) "正在确认关水…" else "正在确认开水…"
                            ctrl.unknown -> "用水状态待确认，请刷新"
                            ctrl.active && !ctrl.owner -> "设备正在被他人使用"
                            else -> if (active) "正在用水" else "可以开水"
                        },
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariant,
                    )
                    // 状态旁给一个显式刷新（用户反馈「设备状态经常卡死、没有刷新按钮」）。
                    // 点它走 ctrl.refresh() → refreshAll()：云端查订单 + 蓝牙核对会话，
                    // unknown 卡住时能靠这个入口重新核对。
                    Text(
                        text = if (ctrl.busy) "刷新中" else "刷新",
                        fontSize = 12.sp,
                        color = if (ctrl.busy) scheme.onSurfaceVariant else scheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primary.copy(alpha = 0.10f))
                            .clickable(enabled = !ctrl.busy) { ctrl.refresh() }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }

                // ── 两个小胶囊：绑定寝室 / 扫描附近 ────────────────────
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExpressPillButton(
                        text = ctrl.boundRoom.ifBlank { "绑定寝室" },
                        onClick = onBindRoom,
                    )
                    ExpressPillButton(
                        text = if (ctrl.scanning) "扫描中…" else "扫描附近水表",
                        onClick = onScan,
                    )
                }
            }

            // ── 附近设备（有设备才显示，空标题删掉）───────────────────
            if (ctrl.nearby.isNotEmpty()) {
                SmallTitle("附近设备")
                ctrl.nearby.forEach { found ->
                    ShowerNearbyCard(found = found, enabled = !ctrl.busy, onClick = { ctrl.bindNearby(found) })
                }
            }
            if (ctrl.scanCompleted && ctrl.nearby.isEmpty() && !ctrl.scanning) {
                Text(
                    text = "附近未发现水表",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }

            // 错误提示
            ctrl.message?.let {
                Text(
                    text = it,
                    fontSize = 12.sp,
                    color = if (ctrl.isError) scheme.error else scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** 小胶囊按钮（绑定寝室 / 扫描附近）。 */
@Composable
private fun ExpressPillButton(text: String, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Text(
        text = text,
        fontSize = 12.sp,
        color = scheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(scheme.primary.copy(alpha = 0.10f))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/**
 * 设备名 → 地理短名（「楼栋 · 楼层 · 房号」）。
 *
 * 设备全名形如「龙川北苑 3号楼南 320房」；按短名显示，避免在圆钮上方重复长串。
 */
internal fun roomShortName(name: String): String {
    // 取「楼栋 · 楼层 · 房号」：从名称里抓楼号与房号，拼成短串
    val dong = name.substringAfter("苑", "").substringBefore("楼", "")
    val floorRoom = name.substringAfter("楼", "").substringAfter("-", "")
    return when {
        dong.isNotBlank() && floorRoom.isNotBlank() -> "$dong 号楼 · $floorRoom"
        else -> name.ifBlank { "水表" }
    }
}

/** 秒 → `mm:ss`（倒计时/时长的统一显示）。 */
internal fun formatCountdown(sec: Int): String {
    if (sec <= 0) return "0:00"
    return "%d:%02d".format(sec / 60, sec % 60)
}
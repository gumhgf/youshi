// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.qingdan.QingdanAdaptiveSheet
import com.haooz.chedule.qingdan.sheetBottomOverflow
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.delay

/**
 * 水表选择与扫描面板（0.8.x 界面收敛）。
 *
 * 用水页原来在圆钮下方并排放「绑定寝室」「扫描附近水表」两个胶囊，名字一长就撑满一行、
 * 把主页面挤得很碎。现在全部收进这个面板：点用水页上的设备名即可打开，里面一站式完成
 * 「切换已绑定水表 / 扫描附近水表 / 手动输入编号」。
 *
 * 交互口径沿用清单的底部面板：手机底部升起、平板居中浮卡；点一行选中即关闭；扫描期间
 * 结果显示在面板内（按信号排序由 controller 负责），关闭面板时由宿主停掉扫描。
 */
@Composable
internal fun ShowerDeviceSheet(
    show: Boolean,
    ctrl: ShowerController,
    onRequestScan: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 保活退场：show 变 false 后等退出动画播完再卸载，避免面板瞬间消失。
    var mounted by remember { mutableStateOf(show) }
    LaunchedEffect(show) {
        if (show) {
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    if (!mounted) return
    val scheme = NexioTheme.colorScheme
    var manualOpen by remember { mutableStateOf(false) }
    var codeInput by remember { mutableStateOf("") }
    val canSwitch = !ctrl.busy && !ctrl.active && !ctrl.unknown
    val canAdd = ctrl.loggedIn && !ctrl.busy && !ctrl.active

    QingdanAdaptiveSheet(
        show = show,
        title = "水表",
        dimBackground = true,
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
    ) {
        val density = LocalDensity.current
        val availableHeight = with(density) {
            LocalWindowInfo.current.containerSize.height.toDp()
        } - with(density) { WindowInsets.ime.getBottom(density).toDp() }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = (availableHeight * 0.85f).coerceAtLeast(0.dp))
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 18.dp + sheetBottomOverflow()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!ctrl.loggedIn) {
                Text(
                    "请先在「我的」登录趣智校园账号，再来绑定水表。",
                    fontSize = 12.5.sp,
                    color = scheme.onSurfaceVariant,
                )
            }

            // ── 已绑定水表：选中即切换 ──────────────────────────────
            val shownDevices = ctrl.visibleDevices()
            if (ctrl.devices.isEmpty()) {
                Text("还没有绑定水表", fontSize = 13.sp, color = scheme.onSurfaceVariant)
            } else {
                Text(
                    "已绑定水表",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                )
                shownDevices.forEach { d ->
                    val selected = d.sn == ctrl.selectedSn
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) scheme.primary.copy(alpha = 0.12f)
                                else scheme.surfaceContainerHigh,
                            )
                            .clickable(enabled = canSwitch && !selected) {
                                ctrl.select(d.sn)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = d.name.ifBlank { d.sn },
                                fontSize = 15.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "编号 ${d.sn}",
                                fontSize = 11.sp,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (selected) {
                            Text("当前", fontSize = 12.sp, color = scheme.primary)
                        }
                    }
                }
                if (ctrl.active || ctrl.unknown) {
                    Text(
                        "用水中或状态待确认时不能切换水表，请先结束用水或刷新状态。",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            // ── 寝室筛选：多台水表时按寝室收窄列表（原来挤在用水页的「绑定寝室」）──
            val rooms = remember(ctrl.devices) {
                ShowerRoomKey.distinctRoomKeys(ctrl.devices.map { it.name.ifBlank { it.sn } })
            }
            if (rooms.size > 1) {
                Text(
                    "按寝室筛选",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoomFilterRow("全部水表", ctrl.boundRoom.isBlank(), canSwitch) { ctrl.bindRoom("") }
                    rooms.forEach { key ->
                        RoomFilterRow(key, ctrl.boundRoom == key, canSwitch) { ctrl.bindRoom(key) }
                    }
                }
            }

            // ── 添加水表：扫描附近 ────────────────────────────────
            Text(
                "添加水表",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
            )
            Button(
                onClick = onRequestScan,
                enabled = canAdd && !ctrl.scanning,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 0.dp,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(if (ctrl.scanning) "扫描中…" else "扫描附近水表", fontSize = 13.sp)
            }
            if (ctrl.scanning) {
                Text("正在扫描附近水表，请靠近设备…", fontSize = 12.sp, color = scheme.onSurfaceVariant)
            }
            ctrl.scanError?.let {
                Text(it, fontSize = 12.sp, color = scheme.error)
            }
            if (ctrl.scanCompleted && ctrl.nearby.isEmpty() && !ctrl.scanning) {
                Text(
                    "附近未发现水表，请靠近后重试，或手动输入设备编号。",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant,
                )
            }
            ctrl.nearby.forEach { found ->
                ShowerNearbyCard(
                    found = found,
                    enabled = canAdd && !ctrl.busy,
                    onClick = { ctrl.bindNearby(found) },
                )
            }

            // ── 手动输入编号（折叠，扫描不到时兜底）──────────────────
            Text(
                text = if (manualOpen) "收起手动输入" else "手动输入设备编号",
                fontSize = 12.5.sp,
                color = if (canAdd) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = canAdd) { manualOpen = !manualOpen }
                    .padding(vertical = 6.dp),
            )
            if (manualOpen) {
                TextField(
                    value = codeInput,
                    onValueChange = { v -> codeInput = v.uppercase().take(20) },
                    modifier = Modifier.fillMaxWidth(),
                    label = "12 位设备编号",
                    singleLine = true,
                )
                Button(
                    onClick = {
                        ctrl.bind(codeInput)
                        codeInput = ""
                        manualOpen = false
                    },
                    enabled = canAdd && codeInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 0.dp,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) { Text("绑定编号", fontSize = 13.sp) }
            }

            ctrl.message?.let {
                Text(it, fontSize = 12.sp, color = if (ctrl.isError) scheme.error else scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RoomFilterRow(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) scheme.primary.copy(alpha = 0.10f) else scheme.surfaceContainerHigh)
            .clickable(enabled = enabled && !selected) { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = if (selected) scheme.primary else scheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) Text("已筛选", fontSize = 11.sp, color = scheme.primary)
    }
}

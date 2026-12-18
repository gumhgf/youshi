// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.chedule.ui.components.ModuleTab
import com.haooz.chedule.ui.components.ModuleTabScaffold
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 洗澡模块二级界面（0.8.0，重构为三页签）。
 *
 * 结构：与快递同构，底栏切换到模块自己的页签（用水 / 账单 / 我的），
 * 模块内返回直接退出整个模块。
 *
 * 旧的单页实现已移到 `docs/legacy/ShowerPage.kt.legacy.txt`（不进编译，仅作对照）。
 */
@Composable
fun QingdanShowerRoute(router: com.haooz.chedule.ui.navigation.AppRouter) {
    ShowerModuleScreen(onExit = { router.popBack() })
}

@Composable
fun ShowerModuleScreen(
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = NexioTheme.colorScheme
    val ctrl = remember { ShowerController(context, scope) }
    val backdrop = rememberLayerBackdrop()

    var confirmOpen by remember { mutableStateOf(false) }
    var showRoomPicker by remember { mutableStateOf(false) }

    // 蓝牙开水的权限与开关链（与原 ShowerPage 一致）
    val btPermForControl = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) ctrl.start() else ctrl.message("需要「附近的设备」权限才能开关水") }
    val enableBtForControl = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res -> if (res.resultCode == android.app.Activity.RESULT_OK) ctrl.start() }

    fun requestStart() {
        if (Build.VERSION.SDK_INT >= 31 &&
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            btPermForControl.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        when {
            adapter == null -> ctrl.message("本机不支持蓝牙")
            !adapter.isEnabled -> enableBtForControl.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> ctrl.start()
        }
    }

    val scanPerm = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants -> if (grants.values.all { it }) ctrl.scanNearby() else ctrl.message("未允许蓝牙扫描，可手动输入设备编号") }
    fun requestScan() {
        val perms = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (perms.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            ctrl.scanNearby()
        } else scanPerm.launch(perms)
    }

    LaunchedEffect(Unit) {
        ctrl.enter()
        ctrl.loadBills()
    }
    LaunchedEffect(ctrl.active) {
        if (!ctrl.active) {
            ctrl.tick(); return@LaunchedEffect
        }
        while (true) {
            ctrl.tick()
            kotlinx.coroutines.delay(1000)
        }
    }
    DisposableEffect(Unit) {
        onDispose { ctrl.stopScan(); ctrl.disconnectBle() }
    }

    // 开阀确认弹窗（原样保留：开阀一定会花钱，必须确认）
    if (confirmOpen) {
        Dialog(onDismissRequest = { confirmOpen = false }) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(scheme.surfaceContainerHigh).padding(20.dp),
            ) {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    Text("确认开阀？", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                    Text(
                        "临沂热水按 0.05 元/升计费，每单预扣 10 元，结束后自动结算。\n开阀需要手机贴近水表，确认后请稍候。",
                        fontSize = 13.sp, color = scheme.onSurfaceVariant,
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                    ) {
                        com.haooz.nexioui.button.FlatTextButton(
                            text = "取消",
                            onClick = { confirmOpen = false },
                            modifier = Modifier.weight(1f),
                        )
                        com.haooz.nexioui.button.Button(
                            onClick = { confirmOpen = false; requestStart() },
                            modifier = Modifier.weight(1f),
                            minHeight = 0.dp,
                            insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                        ) { Text("开阀", fontSize = 13.sp) }
                    }
                }
            }
        }
    }

    // 绑定寝室：只提供「选择附近」（无手输框——手输的字符串没和设备名核对过，
    // 筛不出来时分不清是输错还是这层真没设备）。
    if (showRoomPicker) {
        val candidates = remember {
            ShowerRoomKey.distinctRoomKeys(ctrl.devices.map { it.name.ifBlank { it.sn } })
        }
        Dialog(onDismissRequest = { showRoomPicker = false }) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(scheme.surfaceContainerHigh).padding(20.dp),
            ) {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    Text("选择寝室", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                    if (candidates.isEmpty()) {
                        Text("附近暂无设备", fontSize = 13.sp, color = scheme.onSurfaceVariant)
                    } else {
                        candidates.forEach { key ->
                            Text(
                                text = key,
                                fontSize = 14.sp,
                                color = scheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        showRoomPicker = false
                                        ctrl.bindRoom(key)
                                        ctrl.message("已绑定寝室：$key")
                                    }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                    Text(
                        text = "选择附近列出的都是扫描到的真实寝室；也可以先扫描附近水表。",
                        fontSize = 11.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    ModuleTabScaffold(
        tabs = listOf(
            ModuleTab("用水", MinimalIcons.Water),
            ModuleTab("账单", MinimalIcons.Campus),
            ModuleTab("我的", MinimalIcons.Mine),
        ),
        initialIndex = 0,
        onExit = onExit,
        backdrop = backdrop,
    ) { index ->
        when (index) {
            0 -> ShowerWaterTab(
                ctrl = ctrl,
                backdrop = backdrop,
                onExit = onExit,
                onRequestStart = { confirmOpen = true },
                onScan = { requestScan() },
                onBindRoom = { showRoomPicker = true },
                onLeave = onExit,
            )
            1 -> ShowerBillTab(
                ctrl = ctrl,
                backdrop = backdrop,
                onLeave = onExit,
                onRefreshBills = { ctrl.loadBills() },
            )
            else -> ShowerMineTab(
                ctrl = ctrl,
                onLeave = onExit,
                onRequestScan = { requestScan() },
            )
        }
    }
}
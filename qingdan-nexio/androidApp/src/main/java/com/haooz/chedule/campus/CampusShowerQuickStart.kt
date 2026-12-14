package com.haooz.chedule.campus

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.haooz.chedule.shower.ShowerController
import com.haooz.chedule.shower.ShowerStore
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.theme.NexioTheme

@Composable
internal fun rememberCampusShowerQuickStart(onManage: () -> Unit, onFinished: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember(context, scope) { ShowerController(context, scope) }
    var opened by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    val enableBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (opened && submitted && result.resultCode == android.app.Activity.RESULT_OK) controller.start()
        else controller.message("蓝牙未开启，未发送开水指令")
    }
    fun startWithBluetooth() {
        if (!opened || !submitted) return
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        when {
            adapter == null -> controller.message("本机不支持蓝牙")
            !adapter.isEnabled -> enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> controller.start()
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startWithBluetooth() else controller.message("需要附近设备权限，未发送开水指令")
    }
    LaunchedEffect(controller.busy, submitted) {
        if (submitted && !controller.busy) onFinished()
    }
    DisposableEffect(controller) {
        onDispose { controller.disconnectBle() }
    }
    if (opened) {
        Dialog(onDismissRequest = { if (!controller.busy) opened = false }) {
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (submitted) "快捷开水" else "确认开启热水", fontSize = 20.sp, color = NexioTheme.colorScheme.onSurface)
                    Text(
                        if (submitted) {
                            if (controller.busy) "正在连接水表，请靠近设备并保持此页打开…"
                            else controller.message ?: "请完成蓝牙授权，或进入用水页面确认状态。"
                        } else {
                            "水表：${controller.device?.name.orEmpty()}\n临沂热水按 0.05 元/升计费，每单预扣 10 元，结束后结算。请确认身边是所选水表，用完需进入用水页面关水。"
                        },
                        fontSize = 13.sp,
                        color = if (controller.isError) NexioTheme.colorScheme.error else NexioTheme.colorScheme.onSurfaceVariant,
                    )
                    CampusTextAction(
                        if (submitted) "查看用水状态" else "确认并开水",
                        enabled = !controller.busy,
                    ) {
                        if (submitted) {
                            opened = false
                            onManage()
                        } else {
                            submitted = true
                            if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                                permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            } else startWithBluetooth()
                        }
                    }
                    CampusTextAction("关闭", enabled = !controller.busy) { opened = false }
                }
            }
        }
    }
    return {
        controller.enter(refreshState = false)
        val store = ShowerStore(context)
        if (!controller.loggedIn || controller.device == null || controller.active || controller.unknown || store.bleSession() != null || store.pending()) {
            onManage()
        } else {
            controller.clearMessage()
            submitted = false
            opened = true
        }
    }
}

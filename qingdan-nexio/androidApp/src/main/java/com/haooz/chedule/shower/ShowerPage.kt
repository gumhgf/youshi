package com.haooz.chedule.shower

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.chedule.ui.components.PowerCache
import com.haooz.chedule.qingdan.QingdanWidthLimited
import com.haooz.chedule.qingdan.qingdanDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.material.Text

/**
 * 校园服务 · 洗澡（0.6.3）
 *
 * 协议：趣智校园（深圳市凯路创新科技），与临沂大学宿舍热水表同一套。
 * 登录 → 绑定水表 → 蓝牙开关阀 → 结算上报，全链路与官方 App 同一协议。
 *
 * 安全约定：开阀一定会花钱（临沂 0.05 元/升，每单预扣 10 元），所以
 * ① 开阀前弹确认；② 任何「结果未知」的状态只允许查询，绝不重发；
 * ③ 未结算的会话落盘，杀进程后仍能补结算。
 */
@Composable
fun ShowerPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = NexioTheme.colorScheme
    val ctrl = remember { ShowerController(context, scope) }

    var codeInput by remember { mutableStateOf("") }
    var showBind by remember { mutableStateOf(false) }
    var confirmOpen by remember { mutableStateOf(false) }
    var accountExpanded by remember { mutableStateOf(false) }

    // 蓝牙开关水：先要 BLUETOOTH_CONNECT，再确认蓝牙已开。
    val enableBtForControl = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res -> if (res.resultCode == android.app.Activity.RESULT_OK) ctrl.start() }
    fun connectForControl() {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        when {
            adapter == null -> ctrl.message("本机不支持蓝牙")
            !adapter.isEnabled -> enableBtForControl.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> ctrl.start()
        }
    }
    val btPermForControl = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) connectForControl() else ctrl.message("需要「附近的设备」权限才能开关水") }
    val enableBtForScan = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res -> if (res.resultCode == android.app.Activity.RESULT_OK) ctrl.scanNearby() }
    val scanPerm = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants -> if (grants.values.all { it }) ctrl.scanNearby() else ctrl.message("未允许蓝牙扫描，可手动输入设备编号") }

    fun requestStart() {
        if (Build.VERSION.SDK_INT >= 31 &&
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            btPermForControl.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            connectForControl()
        }
    }

    fun requestScan() {
        val perms = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (perms.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            if (adapter != null && !adapter.isEnabled) {
                enableBtForScan.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            } else if (adapter == null) {
                ctrl.message("本机不支持蓝牙，可手动输入设备编号")
            } else {
                ctrl.scanNearby()
            }
        } else {
            scanPerm.launch(perms)
        }
    }

    LaunchedEffect(Unit) { ctrl.enter() }

    // 0.8.0：每秒刷新「自动关停倒计时」与「已用时长」（只读本地时间戳，不发请求）。
    // 只在用水时跑，空闲时停掉省电。
    LaunchedEffect(ctrl.active) {
        if (!ctrl.active) {
            ctrl.tick()
            return@LaunchedEffect
        }
        while (true) {
            ctrl.tick()
            kotlinx.coroutines.delay(1000)
        }
    }
    DisposableEffect(Unit) {
        onDispose { ctrl.stopScan(); ctrl.disconnectBle() }
    }

    if (confirmOpen) {
        Dialog(onDismissRequest = { confirmOpen = false }) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(scheme.surfaceContainerHigh).padding(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("确认开阀？", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                    Text(
                        "临沂热水按 0.05 元/升计费，每单预扣 10 元，结束后自动结算。\n" +
                            "开阀需要手机贴近水表，确认后请稍候。",
                        fontSize = 13.sp, color = scheme.onSurfaceVariant,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShowerPill(text = "取消", filled = false, modifier = Modifier.weight(1f)) { confirmOpen = false }
                        ShowerPill(text = "开阀", filled = true, modifier = Modifier.weight(1f)) {
                            confirmOpen = false
                            requestStart()
                        }
                    }
                }
            }
        }
    }

    DocumentPageScaffold(title = "洗澡", onBack = onBack) { scrollBehavior, _ ->
        QingdanWidthLimited {
            LazyColumn(
                Modifier.qingdanDocScroll(scrollBehavior),
                contentPadding = qingdanDocPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!ctrl.loggedIn) {
                    item { SmallTitle("趣智校园 · 登录") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    "用趣智校园的手机号登录（学校需先在官方 App 里绑定过）。" +
                                        "密码/登录态加密保存在本机，不进备份包。",
                                    color = scheme.onSurfaceVariant, fontSize = 12.sp,
                                )
                                ShowerField(
                                    value = ctrl.phone,
                                    onValueChange = { v -> ctrl.phone = v.filter(Char::isDigit).take(11) },
                                    placeholder = "手机号",
                                    keyboardType = KeyboardType.Phone,
                                )
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ShowerField(
                                        value = ctrl.secret,
                                        onValueChange = { ctrl.secret = it },
                                        placeholder = if (ctrl.smsMode) "短信验证码" else "密码",
                                        keyboardType = if (ctrl.smsMode) KeyboardType.Number else KeyboardType.Password,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (ctrl.smsMode) {
                                        ShowerPill(
                                            text = if (ctrl.smsSeconds > 0) "${ctrl.smsSeconds}s 后重发" else "发送验证码",
                                            enabled = !ctrl.busy && ctrl.validPhone && ctrl.smsSeconds == 0,
                                        ) { ctrl.sendSms() }
                                    }
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (ctrl.smsMode) "使用密码登录" else "使用验证码登录",
                                        color = scheme.primary, fontSize = 12.5.sp,
                                        modifier = Modifier.clickable(enabled = !ctrl.busy) {
                                            ctrl.smsMode = !ctrl.smsMode
                                            ctrl.secret = ""
                                        },
                                    )
                                }
                                ShowerButton(
                                    text = if (ctrl.busy) "请稍候…" else "登录",
                                    enabled = !ctrl.busy && ctrl.validPhone && ctrl.secret.isNotBlank(),
                                ) { ctrl.login() }
                            }
                        }
                    }
                } else {
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(18.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("账户余额", fontSize = 14.sp, color = scheme.onSurface, modifier = Modifier.weight(1f))
                                    Text("趣智校园", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                                }
                                Text(ctrl.balance?.let { "¥ ${it.amount}" } ?: "—", fontSize = 36.sp,
                                    fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                                Text(ctrl.balanceUpdatedAt.takeIf { it > 0 }?.let { "更新于 ${PowerCache.formatTime(it)} · 余额缓存 30 分钟" }
                                    ?: "尚无余额快照", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                                ctrl.balanceError?.let { Text("余额更新失败，保留上次结果", fontSize = 12.sp, color = scheme.error) }
                                ShowerPill(text = if (ctrl.busy) "刷新中" else "↻ 刷新余额与状态", filled = false, enabled = !ctrl.busy) { ctrl.refresh() }
                            }
                        }
                    }

                    item { SmallTitle("用水") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    when {
                                        ctrl.confirming -> if (ctrl.active) "正在确认关水…" else "正在确认开水…"
                                        ctrl.unknown -> "用水状态待确认"
                                        ctrl.active && ctrl.owner -> "正在用水" + if (ctrl.orderNo.isBlank()) "" else " · 单号 ${ctrl.orderNo}"
                                        ctrl.active -> "设备正在被他人使用"
                                        ctrl.busy -> "正在更新…"
                                        ctrl.device == null -> "先绑定水表"
                                        else -> "空闲"
                                    },
                                    fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface,
                                )
                                if (ctrl.active && ctrl.owner) {
                                    ShowerButton(text = if (ctrl.busy) "请稍候…" else "蓝牙关水 · 结算", enabled = !ctrl.busy && !ctrl.unknown) {
                                        ctrl.stop()
                                    }
                                } else {
                                    ShowerButton(
                                        text = when {
                                            ctrl.unknown -> "状态待确认"
                                            ctrl.busy -> "请稍候…"
                                            else -> "蓝牙开水"
                                        },
                                        enabled = !ctrl.busy && !ctrl.unknown && ctrl.device != null && ctrl.loggedIn,
                                    ) { confirmOpen = true }
                                }
                                if (ctrl.active && ctrl.owner) {
                                    Text(
                                        buildString {
                                            if (ctrl.autoDisconSec > 0) append("自动关停剩余 ")
                                            if (ctrl.autoDisconSec > 0) append(formatCountdown(ctrl.autoDisconSec))
                                            if (ctrl.autoDisconSec > 0) append(" · ")
                                            append("已用 ")
                                            append(formatCountdown(ctrl.elapsedSec))
                                        },
                                        fontSize = 12.sp,
                                        color = if (ctrl.autoDisconSec in 1..60) scheme.error else scheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                Text(
                                    "开水前请确认手机已开蓝牙，并贴近水表；关水同样要在设备旁。",
                                    fontSize = 11.5.sp, color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }


                    if (ctrl.message != null) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        ctrl.message!!,
                                        fontSize = 12.5.sp,
                                        color = if (ctrl.isError) scheme.error else scheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (ctrl.unknown) {
                                        Spacer(Modifier.width(8.dp))
                                        ShowerPill(text = "刷新确认", enabled = !ctrl.busy) { ctrl.refresh() }
                                    }
                                }
                            }
                        }
                    }

                    item { SmallTitle("账户与水表管理") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            com.haooz.nexioui.arrowpreference.ArrowPreference(
                                title = "登录账户", summary = maskedShowerPhone(ctrl.phone),
                                onClick = { accountExpanded = !accountExpanded },
                            )
                            if (accountExpanded) {
                                ShowerPill(text = "退出登录", filled = false, enabled = !ctrl.busy) { ctrl.logout() }
                            }
                        }
                    }
                    item { SmallTitle("水表") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val device = ctrl.device
                                Text(
                                    device?.let { it.name.ifBlank { it.sn } } ?: "还没有绑定水表",
                                    fontSize = 15.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface,
                                )
                                if (device != null) {
                                    Text(
                                        "编号 ${device.sn}" + if (device.mac.isBlank()) "" else " · 蓝牙 ${device.mac}",
                                        fontSize = 11.5.sp, color = scheme.onSurfaceVariant,
                                    )
                                }
                                if (ctrl.devices.size > 1) {
                                    ctrl.devices.forEach { d ->
                                        val isSel = d.sn == ctrl.selectedSn
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = !ctrl.busy) { ctrl.select(d.sn) }
                                                .padding(horizontal = 6.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                d.name.ifBlank { d.sn },
                                                fontSize = 13.sp,
                                                color = if (isSel) scheme.onSurface else scheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (isSel) Text("默认", fontSize = 12.sp, color = scheme.primary)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ShowerPill(text = if (showBind) "收起绑定" else "绑定水表", filled = false) {
                                        showBind = !showBind
                                    }
                                    if (device != null) {
                                        ShowerPill(text = "移除", filled = false, enabled = !ctrl.busy) {
                                            ctrl.removeDevice(device.sn)
                                        }
                                    }
                                }
                                if (showBind) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ShowerField(
                                            value = codeInput,
                                            onValueChange = { codeInput = it.uppercase().take(20) },
                                            placeholder = "12 位设备编号",
                                            modifier = Modifier.weight(1f),
                                        )
                                        ShowerPill(text = "绑定", enabled = !ctrl.busy && codeInput.isNotBlank()) {
                                            ctrl.bind(codeInput)
                                            codeInput = ""
                                        }
                                    }
                                    ShowerPill(text = if (ctrl.scanning) "扫描中…" else "扫描附近水表", filled = false) {
                                        requestScan()
                                    }
                                    ctrl.scanError?.let { Text(it, color = scheme.error, fontSize = 12.sp) }
                                    if (ctrl.scanCompleted && ctrl.nearby.isEmpty()) {
                                        Text("附近未发现水表，请靠近后再试", color = scheme.onSurfaceVariant, fontSize = 12.sp)
                                    }
                                    ctrl.nearby.forEach { found ->
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                                .clickable { ctrl.bind(found.mac) }
                                                .padding(horizontal = 6.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(found.name, fontSize = 13.sp, color = scheme.onSurface, modifier = Modifier.weight(1f))
                                            Text(found.mac, fontSize = 11.sp, color = scheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "计费由趣智校园服务端完成；本机只负责与热水表通讯，不保存账单金额。",
                            fontSize = 11.sp, color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** 路由包装（0.6.3）：我的 → 洗澡。 */
@Composable
fun QingdanShowerRoute(router: com.haooz.chedule.ui.navigation.AppRouter) {
    ShowerPage(onBack = { router.popBack() })
}

@Composable
private fun ShowerField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val scheme = NexioTheme.colorScheme
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (value.isEmpty()) Text(placeholder, color = scheme.onSurfaceVariant, fontSize = 14.sp)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 14.sp, color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ShowerPill(
    text: String,
    enabled: Boolean = true,
    filled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (!filled) {
        com.haooz.chedule.campus.CampusTextAction(text, enabled, onClick)
        return
    }
    Button(onClick = onClick, modifier = modifier, enabled = enabled, minHeight = 0.dp,
        colors = if (filled) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 7.dp)) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ShowerButton(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(onClick = onClick, modifier = modifier.fillMaxWidth(), enabled = enabled,
        minHeight = 0.dp, cornerRadius = 12.dp,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColorsPrimary()) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/** 秒 → `mm:ss`（倒计时/时长的统一显示）。 */
private fun formatCountdown(sec: Int): String {
    if (sec <= 0) return "0:00"
    val m = sec / 60
    val s = sec % 60
    return "%d:%02d".format(m, s)
}

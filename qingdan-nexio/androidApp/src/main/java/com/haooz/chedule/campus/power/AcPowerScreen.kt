// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus.power

import android.content.Context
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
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
import com.haooz.chedule.campus.CampusTextAction
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.chedule.ui.components.PowerCache
import com.haooz.chedule.ui.components.PowerCardPrefs
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.qingdan.QingdanWidthLimited
import com.haooz.chedule.qingdan.qingdanDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.charts.TrendChart
import com.haooz.chedule.ui.components.charts.TrendChartKind
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.softglass.backdrop.backdrops.rememberCanvasBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale


/** 线型设置：映射到 [TrendChartKind]。 */
internal enum class AcLineKind(val title: String, val chartKind: TrendChartKind) {
    Smooth("平滑", TrendChartKind.SMOOTH_LINE),
    Line("折线", TrendChartKind.LINE),
    Bar("柱状", TrendChartKind.BAR),
}

/** 搭配设置：只用量 / 用量+余额叠加 / 上下两张。 */
internal enum class AcPairing(val title: String) {
    OnlyUsage("只用量"),
    Overlay("用量+余额叠加"),
    TwoCharts("上下两张"),
}

/**
 * 校园服务 · 空调电费（管理源 guanliyuan.vip）。
 *
 * 余额与设备状态优先；趋势默认按日，图表设置收进弹层，账户管理放在页底。
 * 完整快照按账户和设备隔离缓存；用户手动刷新绕过缓存，不轮询。
 *
 * 安全：openid 以 Keystore AES-GCM 加密存于 `ac_power_secure`，明文不落盘。
 * 支付未接入：充值只留「去充值」入口（TODO）。
 */
@Composable
fun AcPowerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = NexioTheme.colorScheme
    val ctrl = remember { AcPowerController(context, scope) }
    var bindOpen by remember { mutableStateOf(false) }
    var deviceOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { ctrl.openOnce() }

    if (bindOpen) {
        BindOpenidDialog(
            onDismiss = { bindOpen = false },
            onConfirm = { raw -> bindOpen = false; ctrl.bindOpenid(raw) },
        )
    }
    if (deviceOpen) {
        DevicePickerDialog(
            devices = ctrl.devices,
            selectedId = ctrl.selectedId,
            onDismiss = { deviceOpen = false },
            onSelect = { id -> deviceOpen = false; ctrl.selectDevice(id) },
        )
    }

    DocumentPageScaffold(title = "空调电费", onBack = onBack) { scrollBehavior, _ ->
        QingdanWidthLimited {
            LazyColumn(
                Modifier.qingdanDocScroll(scrollBehavior),
                contentPadding = qingdanDocPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (ctrl.openidBound) {
                    item {
                        PowerBalanceCard(
                            source = "管理源", title = "剩余电量", value = fmt(ctrl.remainKwh), unit = "kWh",
                            description = ctrl.selectedDevice?.deviceName?.takeIf { it.isNotBlank() }
                                ?: if (ctrl.busy) "正在读取设备…" else "尚未选择设备",
                            status = ctrl.updatedAt.takeIf { it > 0 }?.let { "更新于 ${PowerCache.formatTime(it)}" } ?: "等待首次查询",
                            loading = ctrl.busy, onRefresh = { ctrl.reloadAll() },
                            deviceAction = "切换设备", onDevice = { deviceOpen = true },
                        )
                    }
                    ctrl.message?.let { msg ->
                        item { Card(insideMargin = PaddingValues(16.dp)) {
                            Text(msg, fontSize = 13.sp, color = if (ctrl.isError) scheme.error else scheme.onSurfaceVariant)
                        } }
                    }
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(18.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                MetricCell("今日用电", "${fmt(ctrl.details?.dayConsume)} kWh", Modifier.weight(1f))
                                MetricCell("本月用电", "${fmt(ctrl.details?.monthConsume)} kWh", Modifier.weight(1f))
                            }
                        }
                    }
                    item { ChartCard(ctrl = ctrl) }
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("充值记录", fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                color = scheme.onSurface, modifier = Modifier.weight(1f))
                            if (ctrl.rechargePage.hasUnpaid) UnpaidBadge()
                        }
                    }
                    item { RechargeCard(ctrl.rechargePage, onRecharge = { ctrl.notify("请前往微信「管理源」小程序完成充值") }) }
                } else {
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("连接空调电表", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                                Text("数据来源：管理源。连接后查看剩余电量、用电走势与充值记录。账户信息仅加密保存在本机。",
                                    fontSize = 13.sp, color = scheme.onSurfaceVariant)
                                AcButton("连接账户", enabled = !ctrl.busy) { bindOpen = true }
                                ctrl.message?.let { Text(it, fontSize = 12.sp, color = scheme.error) }
                            }
                        }
                    }
                }
                item { SmallTitle("账户与设备") }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(title = if (ctrl.openidBound) "更换管理源账户" else "账户连接",
                            summary = if (ctrl.openidBound) "验证成功后才替换当前账户" else "未连接",
                            onClick = { if (!ctrl.busy) bindOpen = true })
                        if (ctrl.openidBound) {
                            ArrowPreference(title = "电表设备", summary = ctrl.selectedDevice?.deviceName ?: "未选设备",
                                onClick = { if (!ctrl.busy) deviceOpen = true })
                        }
                    }
                }
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 图表卡
// ────────────────────────────────────────────────────────────────────────────

@Composable
private fun ChartCard(ctrl: AcPowerController) {
    val scheme = NexioTheme.colorScheme
    // 内容内分段控件不得采页面采样层（自引用成环闪退），改纯色 canvas。
    val segmentBackdrop = rememberCanvasBackdrop { drawRect(scheme.surface) }
    var settingsOpen by remember { mutableStateOf(false) }
    if (settingsOpen) {
        Dialog(onDismissRequest = { settingsOpen = false }) {
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("图表设置", fontSize = 20.sp, color = scheme.onSurface)
                    Text("线型", fontSize = 13.sp, color = scheme.onSurfaceVariant)
                    SegmentedControl(options = AcLineKind.entries.map { it.title }, selectedIndex = ctrl.lineKind.ordinal,
                        onSelect = { ctrl.lineKind = AcLineKind.entries[it] }, backdrop = segmentBackdrop)
                    Text("显示内容", fontSize = 13.sp, color = scheme.onSurfaceVariant)
                    AcPairing.entries.forEach { pairing ->
                        ArrowPreference(title = (if (ctrl.pairing == pairing) "✓  " else "") + pairing.title,
                            onClick = { ctrl.pairing = pairing })
                    }
                    CampusTextAction("完成") { settingsOpen = false }
                }
            }
        }
    }
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("用电走势", fontSize = 16.sp, fontWeight = FontWeight.Medium,
                    color = scheme.onSurface, modifier = Modifier.weight(1f))
                CampusTextAction("图表设置") { settingsOpen = true }
            }
            SegmentedControl(
                options = AcGranularity.entries.map { it.title }, selectedIndex = ctrl.granularity.ordinal,
                onSelect = { ctrl.selectGranularity(AcGranularity.entries[it]) }, backdrop = segmentBackdrop,
                modifier = Modifier.fillMaxWidth(), containerHeight = 36.dp,
            )
            Text("${ctrl.lineKind.title} · ${ctrl.pairing.title} · kWh", fontSize = 11.sp, color = scheme.onSurfaceVariant)
            if (ctrl.usage.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (ctrl.busy) "加载中…" else "暂无用量数据",
                        fontSize = 13.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
            } else {
                val points = ctrl.usage.mapIndexed { i, p -> i.toFloat() to p.value.toFloat() }
                when (ctrl.pairing) {
                    AcPairing.OnlyUsage -> TrendChart(
                        points = points,
                        kind = ctrl.lineKind.chartKind,
                        modifier = Modifier.fillMaxWidth().height(224.dp),
                        lineColor = scheme.primary,
                    )
                    AcPairing.Overlay -> TrendChart(
                        points = points,
                        kind = ctrl.lineKind.chartKind,
                        modifier = Modifier.fillMaxWidth().height(224.dp),
                        lineColor = scheme.primary,
                        // 余额与用量同为 kWh，可在同一纵轴叠加一条「当前剩余」虚线；
                        // 传同一主色避免低值点被额外着色，只保留参考线。
                        lowThresholdColor = scheme.primary,
                        lowThreshold = ctrl.remainKwh?.toFloat(),
                    )
                    AcPairing.TwoCharts -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("用量", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                        TrendChart(
                            points = points,
                            kind = ctrl.lineKind.chartKind,
                            modifier = Modifier.fillMaxWidth().height(224.dp),
                            lineColor = scheme.primary,
                        )
                        Text("累计用量", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                        TrendChart(
                            points = cumulative(points),
                            kind = ctrl.lineKind.chartKind,
                            modifier = Modifier.fillMaxWidth().height(224.dp),
                            lineColor = scheme.onSurface,
                        )
                    }
                }
                // 横轴首/中/末文案（TrendChart 为纯图形，不画刻度）
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val u = ctrl.usage
                    Text(u.first().label, fontSize = 10.sp, color = scheme.onSurfaceVariant)
                    Text(u[u.size / 2].label, fontSize = 10.sp, color = scheme.onSurfaceVariant)
                    Text(u.last().label, fontSize = 10.sp, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** 前缀和：由真实用量推导累计，不引入任何假数据。 */
private fun cumulative(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
    var sum = 0f
    return points.map { (x, v) -> sum += v; x to sum }
}

// ────────────────────────────────────────────────────────────────────────────
// 记录卡
// ────────────────────────────────────────────────────────────────────────────

@Composable
private fun MetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    val scheme = NexioTheme.colorScheme
    Column(modifier) {
        Text(label, fontSize = 12.sp, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
    }
}

@Composable
private fun UnpaidBadge() {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(scheme.error.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text("有未支付订单", fontSize = 11.sp, color = scheme.error)
    }
}

@Composable
private fun RechargeCard(page: AcRechargePage, onRecharge: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (page.items.isEmpty()) {
                Text("暂无充值记录", fontSize = 13.sp, color = scheme.onSurfaceVariant)
            } else {
                page.items.take(10).forEachIndexed { index, item ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.dividerLine))
                    }
                    RechargeRow(item)
                }
            }
            AcButton(text = "去充值", enabled = true) { onRecharge() }
            Text(
                "充值请前往微信「管理源」小程序；本页暂不直接唤起微信支付（TODO）。",
                fontSize = 11.sp,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RechargeRow(item: AcRecharge) {
    val scheme = NexioTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val name = item.deviceName.ifBlank { item.deviceNumber }
            Text(
                name.ifBlank { "充值订单" },
                fontSize = 14.sp,
                color = scheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (item.time.isBlank()) rechargeStatusText(item.payStatus) else "${item.time} · ${rechargeStatusText(item.payStatus)}",
                fontSize = 11.sp,
                color = scheme.onSurfaceVariant,
            )
        }
        Text(
            "¥${fmt(item.money)}",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (item.payStatus == 0) scheme.error else scheme.onSurface,
        )
    }
}

private fun rechargeStatusText(payStatus: Int): String = when (payStatus) {
    0 -> "未支付"
    1 -> "成功"
    4 -> "超时"
    else -> "状态$payStatus"
}

// ────────────────────────────────────────────────────────────────────────────
// 弹窗 / 输入
// ────────────────────────────────────────────────────────────────────────────


/**
 * 从粘贴内容里取出 openid（0.7.3）：
 * - 整条微信链接（`...&openid=oTAJ...&...`）→ 取 query 里的 openid；
 * - 裸填 → 原样 trim。
 * 空串表示没找到。
 */
internal fun extractOpenid(raw: String): String {
    val v = raw.trim()
    if (v.isEmpty()) return ""
    val m = Regex("[?&]openid=([^&#\\s]+)").find(v)
    if (m != null) return java.net.URLDecoder.decode(m.groupValues[1], "UTF-8").trim()
    return if (v.contains("://") || v.contains("?") || v.length > 64) "" else v
}

/** 只回显末四位。 */
internal fun maskOpenid(v: String): String =
    if (v.length <= 4) "…" else "…" + v.takeLast(4)

@Composable
private fun BindOpenidDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val scheme = NexioTheme.colorScheme
    var input by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(scheme.surfaceContainerHigh).padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("绑定 openid", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                Text(
                    "粘贴管理源小程序的 openid，仅本机加密保存。",
                    fontSize = 12.sp, color = scheme.onSurfaceVariant,
                )
                AcField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = "粘贴整条链接或 openid",
                )
                val parsed = extractOpenid(input)
                when {
                    input.isBlank() -> Text(
                        "可直接粘贴管理源里复制的整条链接，会自动取出 openid。",
                        fontSize = 11.sp, color = scheme.onSurfaceVariant,
                    )
                    parsed.isBlank() -> Text(
                        "没找到 openid —— 请确认链接里带 openid= 参数，或直接填 openid。",
                        fontSize = 11.sp, color = scheme.error,
                    )
                    else -> Text(
                        "将使用 " + maskOpenid(parsed) + " 登录校验（成功后才保存）",
                        fontSize = 11.sp, color = scheme.onSurfaceVariant,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AcPill(text = "取消", filled = false, modifier = Modifier.weight(1f)) { onDismiss() }
                    AcPill(
                        text = "校验并保存",
                        filled = true,
                        enabled = extractOpenid(input).isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) { onConfirm(input) }
                }
            }
        }
    }
}

@Composable
private fun DevicePickerDialog(
    devices: List<AcDevice>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(scheme.surfaceContainerHigh).padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("选择设备", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                if (devices.isEmpty()) {
                    Text("暂无设备", fontSize = 13.sp, color = scheme.onSurfaceVariant)
                } else {
                    devices.forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable { onSelect(d.deviceId) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(8.dp).clip(CircleShape)
                                    .background(if (d.online) scheme.primary else scheme.onSurfaceVariant),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    d.deviceName.ifBlank { d.deviceNumber },
                                    fontSize = 14.sp,
                                    color = scheme.onSurface,
                                    fontWeight = if (d.deviceId == selectedId) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                if (d.deviceNumber.isNotBlank()) {
                                    Text(d.deviceNumber, fontSize = 11.sp, color = scheme.onSurfaceVariant)
                                }
                            }
                            if (d.deviceId == selectedId) {
                                Text("当前", fontSize = 11.sp, color = scheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AcField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val scheme = NexioTheme.colorScheme
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(scheme.surfaceContainer)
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
private fun AcPill(
    text: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Box(
        modifier.clip(RoundedCornerShape(50))
            .background(
                when {
                    !enabled -> scheme.surfaceContainerHigh
                    filled -> scheme.primary
                    else -> scheme.surface
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = when {
                !enabled -> scheme.onSurfaceVariant
                filled -> scheme.onPrimary
                else -> scheme.onSurface
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun AcButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth(), enabled = enabled) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 状态与操作
// ────────────────────────────────────────────────────────────────────────────

/**
 * 空调电费页的状态与操作。
 *
 * 请求预算：首次进入 `devices + details + state + usage(Hour) + recharges`（+必要时 login）≤ 6 次；
 * 切换设备 3 次、切换粒度 1 次（年 3 次）。不轮询、不自动刷新。
 */
internal data class AcDashboardCache(
    val accountStamp: String,
    val selectedId: String,
    val devices: List<AcDevice>,
    val details: AcDeviceDetails?,
    val state: AcState?,
    val granularity: AcGranularity,
    val usage: List<AcUsagePoint>,
    val recharges: AcRechargePage,
    val updatedAt: Long,
)

internal class AcPowerController(private val context: Context, private val scope: CoroutineScope) {
    private val store = AcPowerStore(context)
    private val api = AcPowerApi(store)
    var openidBound by mutableStateOf(store.hasOpenid()); private set
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    var isError by mutableStateOf(false); private set
    var devices by mutableStateOf<List<AcDevice>>(emptyList()); private set
    var selectedId by mutableStateOf(store.selectedDeviceId()); private set
    var details by mutableStateOf<AcDeviceDetails?>(null); private set
    var state by mutableStateOf<AcState?>(null); private set
    var granularity by mutableStateOf(AcGranularity.Day); private set
    var usage by mutableStateOf<List<AcUsagePoint>>(emptyList()); private set
    var rechargePage by mutableStateOf(AcRechargePage(emptyList())); private set
    var updatedAt by mutableStateOf(0L); private set
    var lineKind by mutableStateOf(AcLineKind.Smooth)
    var pairing by mutableStateOf(AcPairing.OnlyUsage)
    private var opened = false
    val selectedDevice: AcDevice? get() = devices.firstOrNull { it.deviceId == selectedId }
    val remainKwh: Double? get() = state?.remainKwh

    fun openOnce() {
        if (opened) return
        opened = true
        if (!openidBound) return
        val cache = store.cachedDashboard()
        if (cache != null) {
            devices = cache.devices
            details = cache.details
            state = cache.state
            granularity = cache.granularity
            usage = cache.usage
            rechargePage = cache.recharges
            updatedAt = cache.updatedAt
        }
        if (cache == null || !PowerCache.isFresh(cache.updatedAt, PowerCardPrefs.ttlMinutes())) reloadAll()
    }

    fun reloadAll() {
        if (openidBound) action { loadAll() }
    }

    private suspend fun loadAll() {
        val list = io { api.devices() }
        devices = list
        val nextId = selectedId.takeIf { id -> list.any { it.deviceId == id } } ?: list.firstOrNull()?.deviceId.orEmpty()
        if (nextId != selectedId) {
            clearDeviceData()
            PowerCache.clearAc()
        }
        selectedId = nextId
        store.saveSelectedDeviceId(nextId)
        if (nextId.isBlank()) {
            clearDeviceData()
            notify("此账户暂无可用电表，请在管理源确认设备绑定")
        } else {
            loadDevice(nextId)
        }
        try {
            rechargePage = io { api.recharges() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            notifyError("充值记录未能读取，其他数据已保留")
        }
        saveCache()
    }

    private suspend fun loadDevice(id: String) {
        state = io { api.state(id) }
        updatedAt = System.currentTimeMillis()
        PowerCache.writeAc(state?.remainKwh)
        try {
            details = io { api.details(id) }
            usage = io { api.usage(granularity, id) }
            if (granularity == AcGranularity.Day) PowerCache.writeAcSeries(usage.takeLast(14).map { it.value.toFloat() })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            notifyError("电量已更新，部分用量明细读取失败；可手动重试")
        }
    }

    fun selectDevice(id: String) {
        if (busy || !openidBound || id == selectedId || devices.none { it.deviceId == id }) return
        selectedId = id
        store.saveSelectedDeviceId(id)
        PowerCache.clearAc()
        clearDeviceData()
        action { loadDevice(id); saveCache() }
    }

    fun selectGranularity(next: AcGranularity) {
        if (busy || next == granularity || !openidBound || selectedId.isBlank()) return
        action {
            val nextUsage = io { api.usage(next, selectedId) }
            granularity = next
            usage = nextUsage
            if (next == AcGranularity.Day) PowerCache.writeAcSeries(nextUsage.takeLast(14).map { it.value.toFloat() })
            saveCache()
        }
    }

    fun bindOpenid(raw: String) {
        val candidate = extractOpenid(raw)
        if (candidate.isBlank()) { notifyError("请填写 openid 或包含 openid 的链接"); return }
        action {
            val previous = store.openid()
            if (!io { store.saveOpenid(candidate) }) { notifyError("账户保存失败"); return@action }
            store.clearToken()
            try {
                io { api.login() }
            } catch (failure: Exception) {
                if (previous.isBlank()) store.clearOpenid() else store.saveOpenid(previous)
                store.clearToken()
                openidBound = previous.isNotBlank()
                if (failure is CancellationException) throw failure
                notifyError("新账户验证失败，原账户保持不变；请检查网络和绑定信息")
                return@action
            }
            openidBound = true
            PowerCache.clearAc()
            devices = emptyList()
            selectedId = ""
            store.saveSelectedDeviceId("")
            rechargePage = AcRechargePage(emptyList())
            clearDeviceData()
            loadAll()
        }
    }

    private fun clearDeviceData() {
        details = null
        state = null
        usage = emptyList()
        updatedAt = 0L
    }

    private suspend fun saveCache() {
        if (selectedId.isBlank() || state == null || isError) return
        val cache = AcDashboardCache(store.accountStamp(), selectedId, devices, details, state, granularity, usage, rechargePage, updatedAt)
        io { store.saveDashboard(cache) }
    }

    fun notify(text: String) { message = text; isError = false }
    private fun notifyError(text: String) { message = text; isError = true }
    private fun action(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        isError = false
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                when (failure) {
                    is AcPowerLoginRequired, is AcPowerSessionExpired -> notifyError("账户验证失败，请在页面底部重新连接账户")
                    is java.net.UnknownHostException -> notifyError("无法连接管理源，请检查网络；已保留本地数据")
                    is java.net.SocketTimeoutException -> notifyError("连接超时，已保留上次数据")
                    else -> notifyError("读取失败，请稍后重试")
                }
            } finally {
                busy = false
            }
        }
    }
    private suspend fun <Result> io(block: () -> Result): Result = withContext(Dispatchers.IO) { block() }
}

// ────────────────────────────────────────────────────────────────────────────
// 格式化
// ────────────────────────────────────────────────────────────────────────────

private fun fmt(value: Double?): String =
    if (value == null) "--" else String.format(Locale.US, "%.2f", value)

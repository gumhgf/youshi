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
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.chedule.ui.components.PowerCache
import com.haooz.chedule.ui.components.PowerCardPrefs
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.qingdan.QingdanWidthLimited
import com.haooz.chedule.qingdan.qingdanDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.CampusStatusCard
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.charts.TrendChart
import com.haooz.chedule.ui.components.charts.TrendChartKind
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.softglass.backdrop.GlassBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** 空调电费估价单价（元/度）。 */
private const val PRICE_PER_KWH = 0.54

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
 * 结构（层级定死）：设备切换 → 英雄卡（剩余电量 62sp 等宽）→ 图表卡（时/日/月/年 + 线型 + 搭配）
 * → 记录列表（今日/本月概览、充值记录、未支付角标）。
 *
 * 请求克制：进页面一次性拉齐（登录 + 设备 + 详情 + 状态 + 当日走势 + 充值记录 ≤ 6 次），
 * 切换设备 / 粒度才补拉，**不轮询**。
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

    DocumentPageScaffold(title = "空调电费", onBack = onBack) { scrollBehavior, backdrop ->
        QingdanWidthLimited {
            LazyColumn(
                Modifier.qingdanDocScroll(scrollBehavior),
                contentPadding = qingdanDocPadding(hasSmallTitle = true),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ctrl.message?.let { msg ->
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Text(
                                msg,
                                fontSize = 13.sp,
                                color = if (ctrl.isError) scheme.error else scheme.onSurface,
                            )
                        }
                    }
                }

                if (!ctrl.openidBound) {
                    item { SmallTitle("绑定账号") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    "空调电费使用「管理源」平台的 openid 登录（在管理源小程序里可找到）。" +
                                        "openid 会加密保存在本机、不进备份包。",
                                    fontSize = 12.sp,
                                    color = scheme.onSurfaceVariant,
                                )
                                AcButton(text = "输入 openid 绑定", enabled = true) { bindOpen = true }
                            }
                        }
                    }
                } else {
                    // ── 顶部设备切换 ─────────────────────────────────────
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            ArrowPreference(
                                title = "当前设备",
                                summary = ctrl.selectedDevice?.deviceName
                                    ?.takeIf { it.isNotBlank() }
                                    ?: if (ctrl.busy) "加载中…" else "点击选择设备",
                                onClick = { deviceOpen = true },
                            )
                            Box(
                                Modifier.fillMaxWidth().height(1.dp)
                                    .background(scheme.dividerLine),
                            )
                            ArrowPreference(
                                title = "更换账号",
                                summary = "重新输入 openid",
                                onClick = { ctrl.unbind() },
                            )
                        }
                    }

                    // ── 英雄卡：剩余电量 ─────────────────────────────────
                    item {
                        CampusStatusCard(
                            icon = MinimalIcons.Campus,
                            title = "剩余电量",
                            heroValue = fmt(ctrl.remainKwh),
                            heroUnit = "kWh",
                            heroSize = 62.sp,
                            status = "≈¥${fmt(ctrl.remainCost)}（估算，按 0.54 元/度）",
                            detail = ctrl.selectedDevice?.let { d ->
                                buildString {
                                    append(d.deviceName)
                                    if (d.deviceNumber.isNotBlank()) append(" · ").append(d.deviceNumber)
                                    append(if (d.online) " · 在线" else " · 离线")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // ── 图表卡 ───────────────────────────────────────────
                    item { SmallTitle("用量走势") }
                    item {
                        ChartCard(ctrl = ctrl, backdrop = backdrop)
                    }

                    // ── 记录：今日 / 本月概览 ────────────────────────────
                    item { SmallTitle("今日 · 本月") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                MetricCell("今日用电", "${fmt(ctrl.details?.dayConsume)} kWh", Modifier.weight(1f))
                                MetricCell("本月用电", "${fmt(ctrl.details?.monthConsume)} kWh", Modifier.weight(1f))
                            }
                        }
                    }

                    // ── 记录：充值记录 ───────────────────────────────────
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "充值记录",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (ctrl.rechargePage.hasUnpaid) UnpaidBadge()
                        }
                    }
                    item { RechargeCard(ctrl.rechargePage, onRecharge = { ctrl.notify("请前往微信「管理源」小程序完成充值（跳转待接入）") }) }
                }
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 图表卡
// ────────────────────────────────────────────────────────────────────────────

@Composable
private fun ChartCard(ctrl: AcPowerController, backdrop: GlassBackdrop) {
    val scheme = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // 四粒度
            SegmentedControl(
                options = AcGranularity.values().map { it.title },
                selectedIndex = ctrl.granularity.ordinal,
                onSelect = { ctrl.selectGranularity(AcGranularity.values()[it]) },
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
                containerHeight = 32.dp,
            )
            // 线型
            SettingRow {
                Text("线型", fontSize = 12.sp, color = scheme.onSurfaceVariant, modifier = Modifier.width(48.dp))
                SegmentedControl(
                    options = AcLineKind.values().map { it.title },
                    selectedIndex = ctrl.lineKind.ordinal,
                    onSelect = { ctrl.lineKind = AcLineKind.values()[it] },
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                    containerHeight = 30.dp,
                )
            }
            // 搭配
            SettingRow {
                Text("搭配", fontSize = 12.sp, color = scheme.onSurfaceVariant, modifier = Modifier.width(48.dp))
                SegmentedControl(
                    options = AcPairing.values().map { it.title },
                    selectedIndex = ctrl.pairing.ordinal,
                    onSelect = { ctrl.pairing = AcPairing.values()[it] },
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                    containerHeight = 30.dp,
                )
            }

            Spacer(Modifier.height(2.dp))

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
                        modifier = Modifier.fillMaxWidth(),
                        lineColor = scheme.primary,
                    )
                    AcPairing.Overlay -> TrendChart(
                        points = points,
                        kind = ctrl.lineKind.chartKind,
                        modifier = Modifier.fillMaxWidth(),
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
                            modifier = Modifier.fillMaxWidth(),
                            lineColor = scheme.primary,
                        )
                        Text("累计用量", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                        TrendChart(
                            points = cumulative(points),
                            kind = ctrl.lineKind.chartKind,
                            modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun SettingRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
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
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (enabled) scheme.primary else scheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (enabled) scheme.onPrimary else scheme.onSurfaceVariant,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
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
    var granularity by mutableStateOf(AcGranularity.Hour); private set
    var usage by mutableStateOf<List<AcUsagePoint>>(emptyList()); private set
    var rechargePage by mutableStateOf(AcRechargePage(emptyList())); private set

    var lineKind by mutableStateOf(AcLineKind.Smooth)
    var pairing by mutableStateOf(AcPairing.OnlyUsage)

    private var opened = false

    val selectedDevice: AcDevice?
        get() = devices.firstOrNull { it.deviceId == selectedId } ?: devices.firstOrNull()
    /** 缓存命中的剩余电量（state 未拉取时先用它显示，避免空白）。 */
    var remainCached by mutableStateOf<Double?>(null); private set
    val remainKwh: Double? get() = state?.remainKwh ?: remainCached
    val remainCost: Double? get() = remainKwh?.let { it * PRICE_PER_KWH }

    fun openOnce() {
        if (opened) return
        opened = true
        if (!openidBound) return
        // 缓存新鲜（四档时长，默认 5 分钟）就不再打接口；手动「刷新」绕缓存。
        val cached = runCatching { PowerCache.readAc() }.getOrNull()
        val ttl = runCatching { PowerCardPrefs.ttlMinutes() }.getOrDefault(5)
        if (cached != null && PowerCache.isFresh(cached.atMillis, ttl)) {
            remainCached = cached.value
            return
        }
        reloadAll()
    }

    fun reloadAll() {
        if (!openidBound) return
        action {
            val list = io { api.devices() }
            devices = list
            if (list.none { it.deviceId == selectedId }) {
                selectedId = list.firstOrNull()?.deviceId.orEmpty().also { store.saveSelectedDeviceId(it) }
            }
            val id = selectedId
            if (id.isNotBlank()) {
                details = io { api.details(id) }
                state = io { api.state(id) }
                // 0.7.3：写剩余电量缓存（失败不置空，保留上一次）
                PowerCache.writeAc(state?.remainKwh)
                usage = io { api.usage(granularity, id) }
                // 0.7.3：日粒度序列落缓存，校园页英雄卡直接画折线（数据来自真实接口，不需本地积累）
                if (granularity == AcGranularity.Day) {
                    PowerCache.writeAcSeries(usage.takeLast(14).map { it.value.toFloat() })
                } else {
                    // 首屏默认「时」粒度时，也要为校园页卡片准备日用量序列（多 1 次请求）
                    runCatching {
                        val daily = io { api.usage(AcGranularity.Day, id) }
                        PowerCache.writeAcSeries(daily.takeLast(14).map { it.value.toFloat() })
                    }
                }
            } else {
                details = null; state = null; usage = emptyList()
            }
            rechargePage = io { api.recharges() }
        }
    }

    fun selectDevice(id: String) {
        if (!openidBound || id == selectedId) return
        selectedId = id
        store.saveSelectedDeviceId(id)
        details = null; state = null; usage = emptyList()
        action {
            details = io { api.details(id) }
            state = io { api.state(id) }
            usage = io { api.usage(granularity, id) }
        }
    }

    fun selectGranularity(g: AcGranularity) {
        if (g == granularity) return
        granularity = g
        val id = selectedId
        if (!openidBound || id.isBlank()) return
        action { usage = io { api.usage(g, id) } }
    }

    /**
     * 绑定 openid（0.7.3）：**先试登录，成功才写 Keystore**。
     * 失败时给明确原因，且不留下任何凭据（避免「存了个错的 openid 一直报无效」）。
     */
    fun bindOpenid(raw: String) {
        val v = extractOpenid(raw)
        if (v.isBlank()) { notifyError("没找到 openid，请粘贴带 openid= 的链接或直接填写"); return }
        action {
            // 临时写入用于校验；失败立即清除
            if (!store.saveOpenid(v)) { notifyError("openid 保存失败（Keystore 不可用）"); return@action }
            store.clearToken()
            try {
                api.login()
            } catch (e: Exception) {
                store.clearOpenid()
                store.clearToken()
                openidBound = false
                notifyError(
                    when (e) {
                        is AcPowerLoginRequired -> "openid 无效或该账号不可用，请重新复制链接"
                        is java.net.UnknownHostException -> "无法连接空调电费服务，请检查网络后重试"
                        is java.net.SocketTimeoutException -> "连接超时，请稍后重试"
                        else -> e.message?.takeIf { it.isNotBlank() } ?: "校验失败，请重试"
                    },
                )
                return@action
            }
            openidBound = true
            notify("openid 已绑定 " + maskOpenid(v))
            reloadAll()
        }
    }

    fun unbind() {
        store.clearOpenid()
        openidBound = false
        devices = emptyList(); details = null; state = null; usage = emptyList()
        rechargePage = AcRechargePage(emptyList())
        clearMessage()
    }

    fun notify(text: String) {
        message = text
        isError = false
    }

    fun clearMessage() {
        message = null
        isError = false
    }

    private fun notifyError(text: String) {
        message = text
        isError = true
    }

    private fun action(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        clearMessage()
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handle(e)
            } finally {
                busy = false
            }
        }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private fun handle(e: Exception) {
        when (e) {
            is AcPowerLoginRequired -> {
                openidBound = false
                notifyError("openid 无效或已过期，请重新绑定")
            }
            is AcPowerSessionExpired -> {
                openidBound = false
                notifyError("登录已失效，请重新绑定")
            }
            is java.net.UnknownHostException -> notifyError("无法连接空调电费服务，请检查网络")
            is java.net.SocketTimeoutException -> notifyError("连接超时，请稍后重试")
            else -> notifyError(e.message ?: "操作失败，请重试")
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 格式化
// ────────────────────────────────────────────────────────────────────────────

private fun fmt(value: Double?): String =
    if (value == null) "--" else String.format(Locale.US, "%.2f", value)

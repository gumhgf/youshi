// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus.power

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.haooz.chedule.ui.components.charts.TrendChart
import com.haooz.chedule.ui.components.charts.TrendChartKind
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.chedule.ui.components.PowerCache
import com.haooz.nexioui.theme.NexioTheme
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.util.Locale

/**
 * 宿舍电费（电精灵）页面。
 *
 * 结构（层级固定）：英雄卡（余额主数字 62sp 等宽 tnum，单位「元」14sp，副行 12sp）
 * → 图表卡（当月每日 kWh 圆角柱）→ 明细列表（当月账单 / 累计电量 / 电价 / 抄表时间）
 * → 余额趋势卡（按天采样 ≥2 天才显示）→ 设置（阈值、房间/电表）。
 *
 * 数据全部来自 [DormPowerRepository] 真实接口；取不到就显示降级文案，不造数据。
 * 入口只留 [onBack]，路由后续由外部接。
 */
@Composable
fun DormPowerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = NexioTheme.colorScheme
    val repo = remember { DormPowerRepository(context) }

    var config by remember { mutableStateOf<DormRoomConfig?>(repo.store.loadConfig()) }
    var dashboard by remember { mutableStateOf<DormDashboard?>(null) }
    var samples by remember { mutableStateOf(repo.store.samples()) }
    var threshold by remember { mutableFloatStateOf(repo.store.lowThresholdYuan) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showThreshold by remember { mutableStateOf(false) }
    var showSetup by remember { mutableStateOf(false) }

    val month = remember { YearMonth.now().toString() }

    fun refresh() {
        if (config?.meters.isNullOrEmpty()) return
        if (loading) return
        scope.launch {
            loading = true
            error = null
            runCatching { repo.refresh(month) }
                .onSuccess {
                    dashboard = it
                    samples = repo.store.samples()
                    // 0.7.3：写余额缓存（校园页卡片先显缓存，过期才拉新；失败不置空）
                    PowerCache.writeDorm(it.reading.balanceYuan)
                    // 日明细（每日用电量）落序列，供英雄卡「每日用电量」数据源使用
                    runCatching {
                        PowerCache.writeDormSeries(
                            it.daily.mapNotNull { d -> d.usedKwh?.toFloat() }.reversed().takeLast(14)
                        )
                    }
                }
                .onFailure { error = it.message ?: "刷新失败" }
            loading = false
        }
    }

    LaunchedEffect(config) {
        if (config?.meters?.isNotEmpty() == true) refresh()
    }

    Column(Modifier.fillMaxSize().background(scheme.background)) {
        // 标题栏（临时入口，后续由路由统一接管）
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "‹",
                fontSize = 26.sp,
                color = scheme.onSurface,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onBack() }
                    .padding(horizontal = 10.dp, vertical = 2.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("宿舍电费", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            Spacer(Modifier.weight(1f))
            if (loading) {
                Text("刷新中…", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
            } else {
                Text(
                    text = "刷新",
                    fontSize = 14.sp,
                    color = scheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { refresh() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            if (config == null || config?.meters.isNullOrEmpty()) {
                SetupPromptCard(onSetup = { showSetup = true })
            } else {
                PowerHeroCard(
                    reading = dashboard?.reading,
                    threshold = threshold,
                )

                Spacer(Modifier.height(16.dp))
                DailyChartCard(daily = dashboard?.daily.orEmpty())

                Spacer(Modifier.height(16.dp))
                DetailsCard(dashboard = dashboard)

                if (samples.size >= 2) {
                    Spacer(Modifier.height(16.dp))
                    BalanceTrendCard(samples = samples, threshold = threshold)
                }
            }

            error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, fontSize = 12.sp, color = scheme.error, modifier = Modifier.padding(horizontal = 4.dp))
            }

            Spacer(Modifier.height(20.dp))
            SmallTitle("设置")
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
            ) {
                ArrowPreference(
                    title = "房间 / 表号",
                    summary = config?.roomLabel?.takeIf { it.isNotBlank() } ?: "未绑定",
                    onClick = { showSetup = true },
                )
                ArrowPreference(
                    title = "低余额提醒阈值",
                    summary = "余额低于 " + oneDecimal(threshold) + " 元时标红",
                    onClick = { showThreshold = true },
                )
                val cfg = config
                if (cfg != null && cfg.meters.size > 1) {
                    ArrowPreference(
                        title = "切换电表",
                        summary = "第 ${cfg.selectedIndex + 1} / ${cfg.meters.size} 个表号（${cfg.meters.getOrNull(cfg.selectedIndex).orEmpty()}）",
                        onClick = {
                            val next = (cfg.selectedIndex + 1) % cfg.meters.size
                            repo.store.selectMeter(next)
                            config = repo.store.loadConfig()
                        },
                    )
                }
            }
        }
    }

    if (showThreshold) {
        ThresholdDialog(
            current = threshold,
            onDismiss = { showThreshold = false },
            onChange = {
                threshold = it
                repo.store.lowThresholdYuan = it
            },
        )
    }

    if (showSetup) {
        DormSetupDialog(
            repo = repo,
            onDismiss = { showSetup = false },
            onConfigured = { newConfig ->
                config = newConfig
                showSetup = false
                dashboard = null
                refresh()
            },
        )
    }
}

// ── 卡片 ──────────────────────────────────────────────────────────────

@Composable
private fun SetupPromptCard(onSetup: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            Text(
                text = "尚未绑定宿舍房间",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "绑定后自动读取电表号并查询余额",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(8.dp))
            ArrowPreference(title = "绑定宿舍房间", onClick = onSetup)
        }
    }
}

/** 英雄卡：余额主数字 62sp 等宽 tnum + 单位「元」14sp + 副行 12sp。 */
@Composable
private fun PowerHeroCard(reading: DormMeterReading?, threshold: Float) {
    val scheme = NexioTheme.colorScheme
    val numberStyle = remember { TextStyle(fontFeatureSettings = "tnum") }
    val balance = reading?.balanceYuan
    val low = balance != null && balance < threshold
    val mainText = balance?.let { String.format(Locale.US, "%.2f", it) } ?: "—"

    val subLine = buildString {
        reading?.subsidyYuan?.let { append("补助 ").append(money(it)).append(" 元") }
        val status = reading?.meterStatus.orEmpty()
        if (status.isNotBlank()) {
            if (length > 0) append(" · ")
            append(status)
        }
        val readAt = reading?.readAt.orEmpty()
        if (readAt.isNotBlank()) {
            if (length > 0) append(" · ")
            append("抄表 ").append(readAt)
        }
        if (length == 0) append("下拉刷新获取余额")
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp)) {
            Text("电费余额", fontSize = 13.sp, color = scheme.onSurfaceVariantSummary)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = mainText,
                    fontSize = 62.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (low) scheme.error else scheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    style = numberStyle,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "元",
                    fontSize = 14.sp,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(subLine, fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
        }
    }
}

/** 图表卡：当月每日 kWh 圆角柱。 */
@Composable
private fun DailyChartCard(daily: List<DormDailyUsage>) {
    val scheme = NexioTheme.colorScheme
    val points = daily.mapNotNull { it.usedKwh }.mapIndexed { i, v -> i.toFloat() to v.toFloat() }
    val total = daily.mapNotNull { it.usedKwh }.sum()

    Column(Modifier.fillMaxWidth()) {
        SmallTitle("当月每日用电")
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                if (points.isEmpty()) {
                    Text("本月暂无每日用电记录", fontSize = 13.sp, color = scheme.onSurfaceVariantSummary)
                } else {
                    TrendChart(points = points, kind = TrendChartKind.BAR, lineColor = scheme.primary)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "共 ${points.size} 天 · 合计 " + twoDecimal(total) + " kWh",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

/** 明细 / 记录列表：当月账单行、累计电量、电价、抄表时间。 */
@Composable
private fun DetailsCard(dashboard: DormDashboard?) {
    val scheme = NexioTheme.colorScheme
    val reading = dashboard?.reading
    val bill = dashboard?.bill

    Column(Modifier.fillMaxWidth()) {
        SmallTitle("用电明细")
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
        ) {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                DetailRow(
                    label = "当月用电",
                    value = bill?.usedKwh?.let { twoDecimal(it) + " kWh" } ?: "未结算",
                    emphasize = true,
                )
                DetailRow(
                    label = "当月电费",
                    value = bill?.usedYuan?.let { money(it) + " 元" } ?: "未结算",
                    emphasize = true,
                )
                DetailRow(
                    label = "累计电量",
                    value = reading?.cumulativeKwh?.let { twoDecimal(it) + " kWh" } ?: "—",
                )
                DetailRow(
                    label = "电价",
                    value = reading?.pricePerKwh?.let { twoDecimal(it) + " 元/度" } ?: "—",
                )
                DetailRow(
                    label = "抄表时间",
                    value = reading?.readAt?.takeIf { it.isNotBlank() } ?: "—",
                )
                DetailRow(
                    label = "表号",
                    value = reading?.comAddress?.takeIf { it.isNotBlank() } ?: "—",
                )
            }
        }
    }
}

/** 余额趋势卡：仅按天采样 ≥2 天时显示。 */
@Composable
private fun BalanceTrendCard(samples: List<DormSample>, threshold: Float) {
    val scheme = NexioTheme.colorScheme
    val points = samples.mapIndexed { i, s -> i.toFloat() to s.balanceYuan.toFloat() }
    val latest = samples.lastOrNull()?.balanceYuan

    Column(Modifier.fillMaxWidth()) {
        SmallTitle("余额趋势")
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                TrendChart(
                    points = points,
                    kind = TrendChartKind.SMOOTH_LINE,
                    lineColor = scheme.primary,
                    lowThresholdColor = scheme.error,
                    lowThreshold = threshold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "近 ${samples.size} 天 · 最新 " + (latest?.let { money(it) } ?: "—") + " 元（虚线为低余额阈值）",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, emphasize: Boolean = false) {
    val scheme = NexioTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = scheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            fontSize = 13.sp,
            color = if (emphasize) scheme.primary else scheme.onSurface,
            fontWeight = if (emphasize) FontWeight.Medium else FontWeight.Normal,
            textAlign = TextAlign.End,
        )
    }
}

// ── 阈值对话框 ────────────────────────────────────────────────────────

@Composable
private fun ThresholdDialog(current: Float, onDismiss: () -> Unit, onChange: (Float) -> Unit) {
    val scheme = NexioTheme.colorScheme
    var draft by remember { mutableFloatStateOf(current) }
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("低余额提醒阈值", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Text(
                    "余额低于 " + oneDecimal(draft) + " 元时主数字标红",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(10.dp))
                Slider(
                    value = draft,
                    onValueChange = {
                        draft = it
                        onChange(it)
                    },
                    valueRange = 0f..50f,
                    steps = 49,
                )
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "完成",
                        fontSize = 15.sp,
                        color = scheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onChange(draft); onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

// ── 绑定房间对话框 ────────────────────────────────────────────────────

@Composable
private fun DormSetupDialog(
    repo: DormPowerRepository,
    onDismiss: () -> Unit,
    onConfigured: (DormRoomConfig) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val scope = rememberCoroutineScope()

    var buildings by remember { mutableStateOf<List<DormNode>?>(null) }
    var building by remember { mutableStateOf<DormNode?>(null) }
    var floors by remember { mutableStateOf<List<DormNode>>(emptyList()) }
    var floor by remember { mutableStateOf<DormNode?>(null) }
    var rooms by remember { mutableStateOf<List<DormNode>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var manual by remember { mutableStateOf("") }

    fun loadBuildings() {
        scope.launch {
            busy = true
            error = null
            runCatching { repo.buildings() }
                .onSuccess { buildings = it }
                .onFailure {
                    error = it.message ?: "加载楼栋失败"
                    buildings = emptyList()
                }
            busy = false
        }
    }

    LaunchedEffect(Unit) { loadBuildings() }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Text("绑定宿舍房间", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text(
                    "楼栋 → 楼层 → 房间；绑定后自动读取电表号（并自动解绑）",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(12.dp))

                val bs = buildings
                if (bs == null) {
                    Text("正在加载楼栋…", fontSize = 13.sp, color = scheme.onSurfaceVariantSummary)
                } else if (bs.isEmpty()) {
                    Text(error ?: "暂无楼栋数据", fontSize = 13.sp, color = scheme.error)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "重试",
                        fontSize = 14.sp,
                        color = scheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { loadBuildings() }
                            .padding(vertical = 4.dp),
                    )
                } else {
                    NodePicker("楼栋", bs, building) { b ->
                            building = b
                            floor = null
                            rooms = emptyList()
                            floors = emptyList()
                            scope.launch {
                                busy = true
                                error = null
                                runCatching { repo.floors(b.id) }
                                    .onSuccess { floors = it }
                                    .onFailure { error = it.message ?: "加载楼层失败" }
                                busy = false
                            }
                        }
                        if (floors.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            NodePicker("楼层", floors, floor) { f ->
                                floor = f
                                rooms = emptyList()
                                scope.launch {
                                    busy = true
                                    error = null
                                    runCatching { repo.rooms(f.id) }
                                        .onSuccess { rooms = it }
                                        .onFailure { error = it.message ?: "加载房间失败" }
                                    busy = false
                                }
                            }
                        }
                        if (rooms.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            NodePicker("房间", rooms, null) { r ->
                                val b = building
                                val f = floor
                                if (b != null && f != null) {
                                    val info = "$DORM_AREA_NAME|${b.name}|${f.name}|${r.name}"
                                    scope.launch {
                                        busy = true
                                        error = null
                                        runCatching { repo.bindRoom(info, r.id) }
                                            .onSuccess { meters ->
                                                if (meters.isEmpty()) {
                                                    error = "未获取到电表号"
                                                } else {
                                                    val cfg = DormRoomConfig(
                                                        roomLabel = "${b.name} ${f.name} ${r.name}",
                                                        meters = meters,
                                                        selectedIndex = 0,
                                                    )
                                                    repo.store.saveConfig(cfg)
                                                    onConfigured(cfg)
                                                }
                                            }
                                            .onFailure { error = it.message ?: "绑定失败" }
                                        busy = false
                                    }
                                }
                            }
                        }
                }

                Spacer(Modifier.height(18.dp))
                Text("或手动输入电表号", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                Spacer(Modifier.height(6.dp))
                BasicTextField(
                    value = manual,
                    onValueChange = { manual = it.filter(Char::isDigit) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 14.sp, color = scheme.onSurface),
                    cursorBrush = SolidColor(scheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(scheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    decorationBox = { inner ->
                        if (manual.isEmpty()) {
                            Text("8 位以上数字表号", fontSize = 13.sp, color = scheme.onSurfaceVariantSummary)
                        }
                        inner()
                    },
                )

                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (manual.length >= 8) {
                        Text(
                            "使用该表号",
                            fontSize = 14.sp,
                            color = scheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val cfg = DormRoomConfig("手动录入", listOf(manual), 0)
                                    repo.store.saveConfig(cfg)
                                    onConfigured(cfg)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        "取消",
                        fontSize = 14.sp,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { if (!busy) onDismiss() }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }

                if (busy) {
                    Spacer(Modifier.height(6.dp))
                    Text("处理中…", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                }
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, fontSize = 12.sp, color = scheme.error)
                }
            }
        }
    }
}

@Composable
private fun NodePicker(
    label: String,
    nodes: List<DormNode>,
    selected: DormNode?,
    enabled: Boolean = true,
    onPick: (DormNode) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
        Spacer(Modifier.height(4.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 140.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            nodes.forEach { node ->
                val isSelected = node.id == selected?.id && selected != null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable(enabled = enabled) { onPick(node) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = node.name.ifBlank { node.id },
                        fontSize = 13.sp,
                        color = if (isSelected) scheme.primary else scheme.onSurface,
                    )
                }
            }
        }
    }
}

// ── 数字格式 ──────────────────────────────────────────────────────────

private fun money(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun twoDecimal(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun oneDecimal(value: Float): String = String.format(Locale.US, "%.1f", value)

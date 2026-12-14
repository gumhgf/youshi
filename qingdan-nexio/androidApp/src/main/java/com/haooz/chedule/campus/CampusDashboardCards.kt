package com.haooz.chedule.campus

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.ui.components.CampusModule
import com.haooz.chedule.ui.components.PowerCache
import com.haooz.chedule.ui.components.PowerFormat
import com.haooz.chedule.ui.components.charts.TrendChart
import com.haooz.chedule.ui.components.charts.TrendChartKind
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.theme.NexioTheme

@Composable
internal fun CampusSectionHeading(title: String, subtitle: String) {
    val scheme = NexioTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        if (subtitle.isNotBlank()) Text(subtitle, fontSize = 13.sp, color = scheme.onSurfaceVariant)
    }
}

@Composable
internal fun CampusPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
internal fun CampusAcademicCard(snapshot: CampusDashboardSnapshot, loading: Boolean, open: (AppRoute) -> Unit) {
    val scheme = NexioTheme.colorScheme
    val hasData = snapshot.gpa != null || (snapshot.gradeCount ?: 0) > 0 || snapshot.passed != null
    CampusPanel {
        CampusCardHeading(MinimalIcons.Grades, "学业概览", "本机快照")
        if (hasData) {
            CampusAdaptiveGrid(listOf("gpa", "grades", "credits"), minCellWidth = 100.dp) { metric ->
                when (metric) {
                    "gpa" -> CampusMetric(snapshot.gpa?.toString() ?: "—", "教务 GPA")
                    "grades" -> CampusMetric(snapshot.gradeCount?.toString() ?: "—", "已同步成绩", compact = true)
                    else -> CampusMetric(snapshot.credits?.let { PowerFormat.one(it.toFloat()) } ?: "—", "成绩学分", compact = true)
                }
            }
            if (snapshot.passed != null || snapshot.inProgress != null) {
                Text(
                    listOfNotNull(snapshot.passed?.let { "已通过 $it 门" }, snapshot.inProgress?.let { "在读 $it 门" }).joinToString("  ·  "),
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
            CampusCardFooter(
                status = snapshot.eduUpdatedAt.takeIf { it > 0 }?.let { "同步于 ${PowerCache.formatTime(it)}" } ?: "已有本地学业数据",
                action = "查看学业分析",
                onClick = { open(AppRoute.QingdanEduAcademic) },
            )
        } else {
            Text(if (loading) "正在整理学业概览" else "尚未同步学业数据", color = scheme.onSurface, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            Text("同步后可在这里查看绩点与成绩概况。未同步的数据不会用示例数字代替。", fontSize = 13.sp, color = scheme.onSurfaceVariant, lineHeight = 21.sp)
            CampusTextAction(if (snapshot.hasSavedEduAccount) "进入教务同步" else "打开教务登录") {
                open(if (snapshot.hasSavedEduAccount) AppRoute.QingdanEdu else AppRoute.QingdanEduLogin)
            }
        }
    }
}

@Composable
internal fun CampusShowerCard(state: CampusDashboardState, onOpen: () -> Unit, onStart: () -> Unit) {
    val snapshot = state.snapshot
    val service = CampusService.Shower
    val scheme = NexioTheme.colorScheme
    CampusPanel {
        CampusCardHeading(MinimalIcons.Water, "洗澡账户", "趣智校园")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CampusMetric(state.showerAmount?.let { "¥ $it" } ?: "—", "账户余额", Modifier.weight(1f))
            CampusTextAction("账户详情 ›", onClick = onOpen)
        }
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(scheme.onSurfaceVariant.copy(alpha = 0.12f)))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        snapshot.showerUsing -> "正在用水"
                        !snapshot.showerConnected -> "未登录"
                        snapshot.showerDevices == 0 -> "待绑定水表"
                        else -> "已绑定 ${snapshot.showerDevices} 台水表"
                    },
                    fontSize = 12.sp, color = scheme.onSurfaceVariant,
                )
                CampusTextAction(
                    campusRefreshLabel(service in state.refreshing, service in state.failed, state.showerAmount != null, state.showerUpdatedAt) + "  ↻",
                    enabled = snapshot.showerConnected && service !in state.refreshing,
                ) { state.refresh(service) }
            }
            CampusPrimaryAction(
                text = when {
                    snapshot.showerUsing -> "用水状态"
                    !snapshot.showerConnected -> "登录账户"
                    snapshot.showerDevices == 0 -> "绑定水表"
                    else -> "快捷开水"
                },
                onClick = if (snapshot.showerConnected && snapshot.showerDevices > 0) onStart else onOpen,
            )
        }
    }
}

@Composable
internal fun CampusPowerCard(state: CampusDashboardState, service: CampusService, onOpen: () -> Unit) {
    val snapshot = state.snapshot
    val dorm = service == CampusService.Dorm
    val bound = if (dorm) snapshot.dormBound else snapshot.acBound
    val cached = if (dorm) snapshot.dorm else snapshot.ac
    val series = if (dorm) snapshot.dormSeries else snapshot.acSeries
    val scheme = NexioTheme.colorScheme
    CampusPanel {
        CampusCardHeading(MinimalIcons.Campus, if (dorm) "宿舍电费" else "空调电费", if (dorm) "电精灵" else "管理源")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CampusMetric(
                if (bound) cached?.value?.let { if (dorm) "¥ ${PowerFormat.money(it)}" else PowerFormat.one(it.toFloat()) } ?: "—" else "未绑定",
                if (dorm) "剩余余额" else "剩余电量 · kWh",
                modifier = Modifier.weight(1f), compact = true,
            )
            if (bound && snapshot.chartKind != "none" && series.size >= 2) {
                TrendChart(
                    points = series.mapIndexed { index, value -> index.toFloat() to value },
                    kind = when (snapshot.chartKind) {
                        "bar" -> TrendChartKind.BAR
                        "line" -> TrendChartKind.LINE
                        else -> TrendChartKind.SMOOTH_LINE
                    },
                    modifier = Modifier.weight(1f).height(54.dp), showValueLabels = false,
                )
            }
        }
        Text(
            if (bound) campusRefreshLabel(service in state.refreshing, service in state.failed, cached?.value != null, cached?.atMillis ?: 0L)
            else if (dorm) "绑定宿舍后查看电表余额" else "连接管理源账户后查看用电",
            fontSize = 11.sp, color = scheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CampusTextAction(if (service in state.refreshing) "刷新中" else "刷新", enabled = bound && service !in state.refreshing) { state.refresh(service) }
            CampusTextAction(if (bound) "查看详情 ›" else "连接服务 ›", onClick = onOpen)
        }
    }
}

private fun campusRefreshLabel(refreshing: Boolean, failed: Boolean, hasValue: Boolean, updatedAt: Long): String = when {
    refreshing -> "正在更新…"
    failed && hasValue -> "更新失败 · 保留上次数据"
    failed -> "更新失败，请重试"
    updatedAt > 0 -> "更新于 ${PowerCache.formatTime(updatedAt)}"
    else -> "尚未查询余额"
}

@Composable
private fun CampusCardHeading(icon: ImageVector, title: String, badge: String? = null) {
    val scheme = NexioTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(icon, contentDescription = null, colorFilter = ColorFilter.tint(scheme.primary), modifier = Modifier.size(19.dp))
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface, modifier = Modifier.weight(1f))
        if (badge != null) Text(badge, fontSize = 11.sp, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun CampusMetric(value: String, label: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    val scheme = NexioTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, fontSize = if (compact) 27.sp else 44.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, style = TextStyle(fontFeatureSettings = "tnum"))
        Text(label, fontSize = 11.sp, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun CampusCardFooter(status: String, action: String, enabled: Boolean = true, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Column {
        Text(status, fontSize = 11.sp, lineHeight = 18.sp, color = scheme.onSurfaceVariant)
        CampusTextAction(action, enabled = enabled, onClick = onClick)
    }
}

@Composable
internal fun CampusTextAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Box(
        modifier = Modifier.heightIn(min = 48.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            color = if (enabled) scheme.primary else scheme.onSurfaceVariant)
    }
}

@Composable
internal fun CampusPrimaryAction(text: String, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Box(
        modifier = Modifier.heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.background(scheme.primary, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 9.dp)) {
            Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
        }
    }
}

@Composable
internal fun CampusNotice(message: String, action: String, onClick: () -> Unit) {
    CampusPanel {
        Text(message, color = NexioTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        CampusTextAction(action, onClick = onClick)
    }
}

@Composable
internal fun CampusServiceTile(module: CampusModule, open: (AppRoute) -> Unit) {
    val scheme = NexioTheme.colorScheme
    Card(onClick = { module.route?.let(open) }, modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(module.icon, contentDescription = null, colorFilter = ColorFilter.tint(scheme.primary), modifier = Modifier.size(24.dp))
            Text(module.title, color = scheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(module.subtitle, color = scheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
internal fun <Item> CampusAdaptiveGrid(items: List<Item>, minCellWidth: Dp, content: @Composable (Item) -> Unit) {
    if (items.isEmpty()) return
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = ((maxWidth + 12.dp) / (minCellWidth * fontScale.coerceAtLeast(1f) + 12.dp))
            .toInt().coerceIn(1, items.size.coerceAtMost(3))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { item -> Box(Modifier.weight(1f)) { content(item) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

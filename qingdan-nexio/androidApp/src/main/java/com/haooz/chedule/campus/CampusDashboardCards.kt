package com.haooz.chedule.campus

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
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
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.theme.LocalNexioMinimalCorner
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.NexioTheme

@Composable
internal fun CampusSectionHeading(title: String, subtitle: String) {
    val scheme = NexioTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        Text(subtitle, fontSize = 13.sp, color = scheme.onSurfaceVariant)
    }
}

@Composable
internal fun CampusPanel(
    modifier: Modifier = Modifier,
    featured: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val minimal = LocalNexioMinimalStyle.current
    val shape = RoundedCornerShape(if (minimal) LocalNexioMinimalCorner.current else 22.dp)
    val colors = if (featured && !minimal) {
        listOf(scheme.primary.copy(alpha = 0.14f), scheme.surfaceContainerHigh)
    } else listOf(scheme.surfaceContainerHigh, scheme.surfaceContainerHigh)
    Column(
        modifier = modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(colors))
            .then(if (minimal) Modifier.border(1.dp, scheme.outline, shape) else Modifier)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
internal fun CampusAcademicCard(snapshot: CampusDashboardSnapshot, loading: Boolean, open: (AppRoute) -> Unit) {
    val scheme = NexioTheme.colorScheme
    val hasData = snapshot.gpa != null || (snapshot.gradeCount ?: 0) > 0 || snapshot.passed != null
    CampusPanel(featured = true) {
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
            Text(if (loading) "正在整理学业概览" else "把学业进度，放在心里有数的地方", color = scheme.onSurface, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            Text("同步后可在这里查看绩点与成绩概况。未同步的数据不会用示例数字代替。", fontSize = 13.sp, color = scheme.onSurfaceVariant, lineHeight = 21.sp)
            CampusTextAction(if (snapshot.hasSavedEduAccount) "进入教务同步" else "打开教务登录") {
                open(if (snapshot.hasSavedEduAccount) AppRoute.QingdanEdu else AppRoute.QingdanEduLogin)
            }
        }
    }
}

@Composable
internal fun CampusShowerCard(state: CampusDashboardState, onOpen: () -> Unit) {
    val snapshot = state.snapshot
    val service = CampusService.Shower
    val scheme = NexioTheme.colorScheme
    CampusPanel(featured = true) {
        CampusCardHeading(MinimalIcons.Water, "洗澡账户", if (snapshot.showerUsing) "用水进行中" else "趣智校园")
        if (snapshot.showerConnected) {
            CampusMetric(state.showerAmount?.let { "¥ $it" } ?: "—", "账户余额")
            Text(
                when {
                    snapshot.showerUsing -> "当前有用水记录，请在洗澡页查看与结算"
                    snapshot.showerDevices > 0 -> "已绑定 ${snapshot.showerDevices} 台水表 · 当前空闲"
                    else -> "还没有绑定水表，进入服务完成配置"
                },
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
            CampusRefreshStatus(
                refreshing = service in state.refreshing,
                failed = service in state.failed,
                hasValue = state.showerAmount != null,
                updatedAt = state.showerUpdatedAt,
                onRefresh = { state.refresh(service) },
            )
        } else {
            Text("洗个热水澡，给今天一个好收尾", fontSize = 19.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            Text("登录后查看账户余额与水表状态，开关水仍需进入服务操作。", fontSize = 13.sp, lineHeight = 21.sp, color = scheme.onSurfaceVariant)
        }
        CampusTextAction(if (snapshot.showerConnected) "进入洗澡服务" else "登录洗澡账户", onClick = onOpen)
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
        CampusCardHeading(MinimalIcons.Customize, if (dorm) "宿舍电费" else "空调电费")
        if (bound) {
            CampusMetric(cached?.value?.let { (if (dorm) "¥ " else "") + PowerFormat.money(it) } ?: "—", if (dorm) "电表余额 · 元" else "剩余电量 · kWh", compact = true)
            if (snapshot.chartKind != "none" && series.size >= 2) {
                TrendChart(
                    points = series.mapIndexed { index, value -> index.toFloat() to value },
                    kind = when (snapshot.chartKind) {
                        "bar" -> TrendChartKind.BAR
                        "line" -> TrendChartKind.LINE
                        else -> TrendChartKind.SMOOTH_LINE
                    },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    showValueLabels = false,
                )
                Text(if (dorm && snapshot.chartSource == "balance") "近期余额采样" else "近期每日用电", color = scheme.onSurfaceVariant, fontSize = 11.sp)
            }
            CampusRefreshStatus(
                refreshing = service in state.refreshing,
                failed = service in state.failed,
                hasValue = cached?.value != null,
                updatedAt = cached?.atMillis ?: 0L,
                stale = cached?.let { !PowerCache.isFresh(it.atMillis, snapshot.ttlMinutes) } ?: false,
                onRefresh = { state.refresh(service) },
            )
        } else {
            Text("尚未绑定", fontSize = 21.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            Text(if (dorm) "绑定宿舍电表后查看余额" else "配置账户后查看剩余电量", fontSize = 12.sp, lineHeight = 20.sp, color = scheme.onSurfaceVariant)
        }
        CampusTextAction(if (bound) "查看详情" else "去绑定", onClick = onOpen)
    }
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
private fun CampusRefreshStatus(refreshing: Boolean, failed: Boolean, hasValue: Boolean, updatedAt: Long, stale: Boolean = false, onRefresh: () -> Unit) {
    CampusCardFooter(
        status = when {
            refreshing -> "正在更新…"
            failed && hasValue -> "更新失败 · 保留上次数据"
            failed -> "更新失败，请重试"
            stale -> "缓存待更新 · ${PowerCache.formatTime(updatedAt)}"
            updatedAt > 0 -> "更新于 ${PowerCache.formatTime(updatedAt)}"
            else -> "尚未查询余额"
        },
        action = if (refreshing) "更新中" else if (failed) "重试" else "刷新",
        enabled = !refreshing,
        onClick = onRefresh,
    )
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
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.clip(shape).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text + if (enabled) "  ›" else "", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (enabled) scheme.primary else scheme.onSurfaceVariant)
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
    val minimal = LocalNexioMinimalStyle.current
    val shape = RoundedCornerShape(if (minimal) LocalNexioMinimalCorner.current else 18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainerHigh)
            .then(if (minimal) Modifier.border(1.dp, scheme.outline, shape) else Modifier)
            .clickable(role = Role.Button) { module.route?.let(open) }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(module.icon, contentDescription = null, colorFilter = ColorFilter.tint(scheme.primary), modifier = Modifier.size(24.dp))
        Text(module.title, color = scheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(module.subtitle, color = scheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 17.sp)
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

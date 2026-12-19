// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.material.Text
import java.time.LocalDate

/**
 * 首页 2×2 数据瓷砖（0.8.x 派活清单 §四 首页）。
 *
 * 规格：洗澡、学业、快递、最近考试四块进 2 乘 2 网格（原来三张灰卡改成瓷砖）：
 * - 洗澡：主数字是**余额**；
 * - 学业：主数字是 **GPA**；
 * - 快递：**件数与驿站**；
 * - 最近考试：**倒计时天数与课程日期**；
 * - 习惯打卡：**无习惯时不显示**，有习惯时以今日进度环瓷砖加入网格；
 * - 点瓷砖直达对应功能。
 */
@Composable
fun HomeTileGrid(
    /** 要渲染的瓷砖 id，按首页组件配置的顺序与显隐排好（见 [QdHomeCards]）。 */
    tileIds: List<String>,
    showerBalance: String?,
    gpa: String?,
    pickupCount: Int,
    pickupStation: String,
    examDays: Int?,
    examCourse: String,
    examDate: String,
    habitTotal: Int,
    habitDone: Int,
    onShower: () -> Unit,
    onAcademic: () -> Unit,
    onExpress: () -> Unit,
    onExam: () -> Unit,
    onHabits: (() -> Unit)?,
) {
    val tiles = buildList {
        tileIds.forEach { id ->
            when (id) {
                // 洗澡（余额）
                "shower" -> add(TileData(
                    title = "洗澡",
                    value = showerBalance ?: "—",
                    caption = if (showerBalance != null) "余额" else "未登录",
                    onClick = onShower,
                ))
                // 学业（GPA）
                "academic" -> add(TileData(
                    title = "学业",
                    value = gpa ?: "—",
                    caption = if (gpa != null) "GPA" else "未同步",
                    onClick = onAcademic,
                ))
                // 快递（件数 + 驿站）
                "express" -> add(TileData(
                    title = "待取快递",
                    value = pickupCount.toString(),
                    caption = if (pickupCount > 0) pickupStation.ifBlank { "件待取" } else "没有待取",
                    onClick = onExpress,
                ))
                // 最近考试（倒计时 + 课程日期）
                "exams" -> add(TileData(
                    title = "最近考试",
                    value = when (examDays) {
                        null -> "—"
                        0 -> "今天"
                        else -> "${examDays}天"
                    },
                    caption = if (examCourse.isNotBlank()) "$examCourse · $examDate" else examDate,
                    onClick = onExam,
                ))
                // 习惯打卡：**无习惯时不显示**，有习惯时以「今日进度环」瓷砖加入网格（规格）
                "habits" -> if (habitTotal > 0 && onHabits != null) {
                    add(TileData(
                        title = "习惯打卡",
                        value = "$habitDone/$habitTotal",
                        caption = "今日完成",
                        onClick = onHabits,
                        progress = if (habitTotal > 0) habitDone.toFloat() / habitTotal else 0f,
                    ))
                }
            }
        }
    }
    // 一个都没启用（或习惯无数据被跳过）时不占位
    if (tiles.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile ->
                    HomeTile(tile, Modifier.weight(1f))
                }
                // 奇数个补一个占位，保证两列等宽
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private data class TileData(
    val title: String,
    val value: String,
    val caption: String,
    val onClick: () -> Unit,
    /** 0..1 的进度（只有习惯打卡瓷砖用，画今日进度环）；null = 不画环。 */
    val progress: Float? = null,
)

@Composable
private fun HomeTile(tile: TileData, modifier: Modifier = Modifier) {
    val scheme = NexioTheme.colorScheme
    // 瓷砖本体：等高（2 乘 2）、圆角、底色、可点
    val tileBase = modifier
        .aspectRatio(1.55f)
        .clip(RoundedCornerShape(16.dp))
        .background(scheme.surfaceContainerHigh)
        .clickable { tile.onClick() }
    // 有 progress 的瓷砖画一圈进度环（习惯打卡的今日完成度）
    if (tile.progress != null) {
        Box(tileBase) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val stroke = 6.dp.toPx()
                val inset = stroke / 2f
                val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                val arcSize = androidx.compose.ui.geometry.Size(
                    size.width - stroke, size.height - stroke,
                )
                drawArc(
                    color = scheme.outline.copy(alpha = 0.25f),
                    startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                )
                drawArc(
                    color = scheme.primary,
                    startAngle = -90f,
                    sweepAngle = 360f * (tile.progress ?: 0f),
                    useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    ),
                )
            }
            HomeTileContent(tile, Modifier.fillMaxSize())
        }
        return
    }
    Box(tileBase) {
        HomeTileContent(tile, Modifier.fillMaxSize())
    }
}

/** 瓷砖内容（标题 / 主数字 / 副文案）——普通瓷砖与进度环瓷砖共用。 */
@Composable
private fun HomeTileContent(tile: TileData, modifier: Modifier = Modifier) {
    val scheme = NexioTheme.colorScheme
    Column(
        modifier.padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            tile.title,
            fontSize = 11.5.sp,
            color = scheme.onSurfaceVariantSummary,
            maxLines = 1,
        )
        Column {
            Text(
                tile.value,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                tile.caption,
                fontSize = 11.sp,
                color = scheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 首页瓷砖的数据读取（读本机缓存，不发网络）。
 *
 * 0.8.x 修 stale：原来 `remember(exams, today)` 只在考试/日期变化时重算，
 * 从洗澡页回来（余额变了、开了水）首页还挂着旧状态。
 * 现在挂 `ON_RESUME` 与 `shower_account` 的 prefs 监听，回到首页立即重算。
 */
@Composable
fun rememberHomeTileData(exams: List<QdExam>, today: LocalDate): HomeTileData {
    val context = LocalContext.current
    // 刷新信号：回前台 + 洗澡存储变化都 +1
    var revision by remember { mutableIntStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) revision++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    androidx.compose.runtime.DisposableEffect(context) {
        val prefs = context.getSharedPreferences("shower_account", android.content.Context.MODE_PRIVATE)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            revision++
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return remember(exams, today, revision) {
        val shower = runCatching {
            com.haooz.chedule.shower.ShowerStore(context).cachedBalance()?.amount
        }.getOrNull()
        val gpa = runCatching {
            EduGradeRepo.snapshots(context).sortedByDescending { it.fetchedAt }
                .firstOrNull()?.weightedGpa?.let { "%.2f".format(it) }
        }.getOrNull()
        val (pickupCount, station) = runCatching {
            val repo = com.haooz.chedule.express.ExpressRepository(context)
            val pending = repo.pending().size
            val platformWaiting = repo.parcels(
                com.haooz.chedule.express.ExpressParcelStatus.WAIT_PICKUP,
            ).size
            val total = pending + platformWaiting
            val st = repo.pending().firstOrNull()?.station.orEmpty()
            total to st
        }.getOrDefault(0 to "")
        val next = exams.filter { it.daysLeft(today) >= 0 }.minByOrNull { it.date }
        HomeTileData(
            showerBalance = shower,
            gpa = gpa,
            pickupCount = pickupCount,
            pickupStation = station,
            examDays = next?.daysLeft(today),
            examCourse = next?.course.orEmpty(),
            examDate = next?.date?.toString().orEmpty(),
        )
    }
}

/** 首页瓷砖的数据快照。 */
data class HomeTileData(
    val showerBalance: String?,
    val gpa: String?,
    val pickupCount: Int,
    val pickupStation: String,
    val examDays: Int?,
    val examCourse: String,
    val examDate: String,
)
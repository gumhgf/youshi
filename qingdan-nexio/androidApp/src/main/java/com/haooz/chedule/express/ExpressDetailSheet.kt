// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.express.platform.model.ExpressDetail
import com.haooz.chedule.express.platform.model.TrackPoint
import com.haooz.chedule.qingdan.QingdanAdaptiveSheet
import com.haooz.chedule.qingdan.sheetAvailableHeight
import com.haooz.chedule.qingdan.sheetBottomOverflow
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.launch

/**
 * 快递包裹详情面板（详情接线）：点包裹卡懒加载平台 fetchDetail，
 * 轨迹时间线最新在上。取件码大字可复制；三态（骨架/失败重试/空轨迹）
 * 与降级（顺丰无运单号、京东无接口、未登录）都在面板内明示，不点了没反应。
 */
@Composable
fun ExpressDetailSheet(
    parcel: ExpressParcel?,
    ctrl: ExpressController,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // 初值先用缓存（有就直接出轨迹，不闪骨架）；parcel 为 null 时重置为 null。
    var state by remember(parcel?.dedupeKey) {
        mutableStateOf(parcel?.let { ctrl.cachedDetail(it) })
    }
    var retryTick by remember(parcel?.dedupeKey) { mutableIntStateOf(0) }
    // 重试/重新拉取进行中：显示骨架且按钮禁用，防连点重复打接口。
    var busy by remember(parcel?.dedupeKey) { mutableStateOf(false) }

    LaunchedEffect(parcel?.dedupeKey, retryTick) {
        val p = parcel
        if (p == null) {
            state = null
            busy = false
            return@LaunchedEffect
        }
        val tick = retryTick
        try {
            // 首次不先清 state：缓存初值顶着，避免骨架闪烁；无缓存时初值本就是 null。
            // 手动重试时点击处已清 state 出骨架。
            state = ctrl.fetchParcelDetail(p, force = tick > 0)
        } finally {
            // 被新一轮重试取消的旧 effect 不许把新一轮的 busy 清掉
            if (retryTick == tick) busy = false
        }
    }

    QingdanAdaptiveSheet(
        show = parcel != null,
        title = "包裹详情",
        onDismissRequest = onDismiss,
    ) {
        val p = parcel ?: return@QingdanAdaptiveSheet
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = (sheetAvailableHeight() * 0.85f).coerceAtLeast(0.dp))
                .verticalScroll(rememberScrollState())
                // top 72 防标题栏遮盖；bottom 补容器下移量防最后一行被裁。
                .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 18.dp + sheetBottomOverflow()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DetailHeader(parcel = p, detail = (state as? ExpressController.DetailOutcome.Ok)?.detail, onCopy = onCopy)
            when (val s = state) {
                null -> DetailSkeleton()
                is ExpressController.DetailOutcome.Ok -> {
                    val tracks = s.detail.tracks
                    if (tracks.isEmpty()) {
                        DetailHint("暂无轨迹")
                    } else {
                        TrackTimeline(tracks)
                    }
                }
                is ExpressController.DetailOutcome.Degraded -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailHint(s.reason)
                        if (s.canRefresh) {
                            DetailActionButton(
                                text = if (busy) "重新拉取中…" else "重新拉取",
                                enabled = !busy,
                            ) {
                                if (busy) return@DetailActionButton
                                busy = true
                                state = null
                                scope.launch {
                                    try {
                                        // 先强制刷新列表补回 raw，再自动重试详情一次（不循环重试）
                                        ctrl.refreshParcels(force = true).join()
                                        state = ctrl.fetchParcelDetail(p, force = true)
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        }
                    }
                }
                is ExpressController.DetailOutcome.Failed -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailHint(s.reason)
                        DetailActionButton(
                            text = if (busy) "重试中…" else "重试",
                            enabled = !busy,
                        ) {
                            if (busy) return@DetailActionButton
                            busy = true
                            state = null
                            retryTick++
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailHeader(parcel: ExpressParcel, detail: ExpressDetail?, onCopy: (String) -> Unit) {
    val scheme = NexioTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(14.dp),
        colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = parcel.station.ifBlank { parcel.platform },
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Text(
                    text = detail?.statusDesc?.takeIf { it.isNotBlank() } ?: statusLabel(parcel.status),
                    style = NexioTheme.textStyles.footnote1,
                    color = scheme.primary,
                )
            }
            val goods = detail?.goodsName?.takeIf { it.isNotBlank() }
                ?: parcel.goodsName?.takeIf { it.isNotBlank() }
            if (goods != null) {
                Text(goods, style = NexioTheme.textStyles.footnote1, color = scheme.onSurfaceVariant, maxLines = 2)
            }
            val meta = buildString {
                append(detail?.courier?.takeIf { it.isNotBlank() } ?: parcel.carrier)
                (detail?.trackingNo ?: parcel.trackingNo)?.takeIf { it.isNotBlank() }
                    ?.let { append(" · "); append(it) }
                detail?.fromTo?.takeIf { it.isNotBlank() }?.let { append(" · "); append(it) }
            }
            Text(meta, style = NexioTheme.textStyles.footnote2, color = scheme.onSurfaceVariant, maxLines = 1)
            parcel.pickupCode?.takeIf { it.isNotBlank() }?.let { code ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(code))
                            onCopy(code)
                        }
                        .padding(vertical = 10.dp),
                ) {
                    Text(
                        text = code,
                        style = NexioTheme.textStyles.title2,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("点击复制", style = NexioTheme.textStyles.footnote2, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** 轨迹时间线：最新在上高亮，圆点与竖线同列对齐。 */
@Composable
private fun TrackTimeline(tracks: List<TrackPoint>) {
    val scheme = NexioTheme.colorScheme
    Column {
        tracks.forEachIndexed { index, point ->
            val latest = index == 0
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(20.dp).fillMaxHeight(),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(if (latest) 10.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (latest) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.4f)),
                    )
                    if (index < tracks.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(1.5.dp)
                                .weight(1f)
                                .background(scheme.onSurfaceVariant.copy(alpha = 0.25f)),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(
                    modifier = Modifier.weight(1f).padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val title = point.opName?.takeIf { it.isNotBlank() }
                    val desc = point.description?.takeIf { it.isNotBlank() && it != title }
                    if (title != null) {
                        Text(
                            text = title,
                            style = NexioTheme.textStyles.body2,
                            fontWeight = if (latest) FontWeight.Medium else FontWeight.Normal,
                            color = if (latest) scheme.onSurface else scheme.onSurfaceVariant,
                        )
                    }
                    if (desc != null) {
                        Text(
                            text = desc,
                            style = NexioTheme.textStyles.footnote1,
                            color = if (latest) scheme.onSurface else scheme.onSurfaceVariant,
                            lineHeight = 18.sp,
                        )
                    }
                    point.opTime?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = NexioTheme.textStyles.footnote2, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSkeleton() {
    val scheme = NexioTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(4) { i ->
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(8.dp).clip(CircleShape)
                        .background(scheme.onSurfaceVariant.copy(alpha = 0.25f)),
                )
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier.width(if (i == 0) 160.dp else 120.dp).height(13.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(scheme.onSurfaceVariant.copy(alpha = 0.18f)),
                    )
                    Box(
                        Modifier.width(90.dp).height(11.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(scheme.onSurfaceVariant.copy(alpha = 0.12f)),
                    )
                }
            }
        }
    }
}

/** 面板内动作按钮（重试/重新拉取）：进行中禁用并置灰，防连点。 */
@Composable
private fun DetailActionButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Text(
        text = text,
        style = NexioTheme.textStyles.body2,
        fontWeight = FontWeight.Medium,
        color = if (enabled) scheme.primary else scheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun DetailHint(text: String) {
    val scheme = NexioTheme.colorScheme
    Text(
        text = text,
        style = NexioTheme.textStyles.footnote1,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 12.dp),
    )
}

private fun statusLabel(status: ExpressParcelStatus): String = when (status) {
    ExpressParcelStatus.WAIT_PICKUP -> "待取件"
    ExpressParcelStatus.IN_TRANSIT -> "运输中"
    ExpressParcelStatus.PICKED -> "已签收"
    ExpressParcelStatus.TIMEOUT -> "已过期"
    ExpressParcelStatus.UNKNOWN -> "未知"
}

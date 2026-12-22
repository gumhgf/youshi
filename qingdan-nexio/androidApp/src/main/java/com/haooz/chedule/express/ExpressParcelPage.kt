// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Ok
import com.haooz.nexioui.icon.extended.Copy
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.chedule.ui.components.EmptyState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 快递 · 包裹页（0.8.x 改版，规格见派活清单「快递三页签」）。
 *
 * - 计数与列表**一一对应**（之前「待取 0」却显示 1 条包裹，因为计数只算短信/手动的
 *   `pending`，漏了平台包裹）；
 * - 平台包裹**按驿站分组**，取件码超大等宽字体放右侧；
 * - 左滑标记已取、右滑复制取件码；
 * - 待取列表下方「快捷跳转 · 其他平台订单」四列入口网格。
 */
@Composable
fun ExpressParcelPage(
    ctrl: ExpressController,
    backdrop: GlassBackdrop,
    onExit: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { ExpressRepository(context) }

    var segment by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf(repo.pending()) }
    var picked by remember { mutableStateOf(repo.picked()) }
    var showAdd by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ExpressPickup?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var detailParcel by remember { mutableStateOf<ExpressParcel?>(null) }
    var smsEnabled by remember { mutableStateOf(ExpressPrefs.smsEnabled()) }
    var smsDenied by remember { mutableStateOf(false) }
    var jumpEdit by remember { mutableStateOf(false) }

    fun reload() {
        pending = repo.pending()
        picked = repo.picked()
    }

    // ── 三段列表（计数必须与之同源，不能各算各的）──────────────────────
    val platformWaiting = ctrl.parcels.filter { it.status == ExpressParcelStatus.WAIT_PICKUP }
    val platformInTransit = ctrl.parcels.filter { it.status == ExpressParcelStatus.IN_TRANSIT }
    val platformPicked = ctrl.parcels.filter { it.status == ExpressParcelStatus.PICKED }

    fun scanSms() {
        if (!smsEnabled) return
        scope.launch {
            val added = withContext(Dispatchers.IO) {
                val results = SmsReader.scan(context, ExpressPrefs.smsDays())
                SmsReader.mergeInto(repo, results)
            }
            reload()
            if (added > 0) toast = "识别到 $added 条新取件码"
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            ExpressPrefs.setSmsEnabled(true)
            smsEnabled = true
            smsDenied = false
            scanSms()
        } else {
            ExpressPrefs.setSmsEnabled(false)
            smsEnabled = false
            smsDenied = true
        }
    }

    LaunchedEffect(Unit) {
        ctrl.refreshParcels()
        if (smsEnabled && SmsReader.hasPermission(context)) scanSms()
        if (ExpressPrefs.expireEnabled()) {
            withContext(Dispatchers.IO) { repo.expireStale() }
            reload()
        }
    }

    DocumentPageScaffold(
        title = "快递",
        onBack = onExit,
        endAction = { _, _, _ ->
            Text(
                text = "添加",
                fontSize = 14.sp,
                color = scheme.primary,
                modifier = Modifier
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .clickable { showAdd = true }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        },
    ) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 短信引导（未开启时）——保留
            if (!smsEnabled) {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (smsDenied) "短信权限被拒绝，可改用手动添加" else "从本机短信自动识别取件码",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "只读取短信正文提取取件码，不上传、不读取发件人和联系人；数据只存本机、不进备份。",
                            fontSize = 11.sp,
                            color = scheme.onSurfaceVariant,
                            lineHeight = 17.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            com.haooz.nexioui.button.Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.READ_SMS) },
                                minHeight = 0.dp,
                                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                            ) { Text("开启", fontSize = 13.sp) }
                            com.haooz.nexioui.button.FlatTextButton(
                                text = "手动添加",
                                onClick = { showAdd = true },
                            )
                        }
                    }
                }
            }

            // ── 三段：计数与列表同源 ──────────────────────────────────
            SegmentedControl(
                options = listOf(
                    "待取 ${pending.size + platformWaiting.size}",
                    "运输中 ${platformInTransit.size}",
                    "已签收 ${picked.size + platformPicked.size}",
                ),
                selectedIndex = segment,
                onSelect = { segment = it },
                backdrop = backdrop,
            )

            when (segment) {
                0 -> ExpressParcelWaiting(
                    ctrl = ctrl,
                    pending = pending,
                    platformWaiting = platformWaiting,
                    jumpEdit = jumpEdit,
                    onJumpEdit = { jumpEdit = !jumpEdit },
                    onCopy = { toast = "已复制 $it" },
                    onMarkPicked = { p ->
                        scope.launch {
                            withContext(Dispatchers.IO) { repo.markPicked(p.id) }
                            reload()
                        }
                    },
                    onDelete = { pendingDelete = it },
                    onOpenDetail = { detailParcel = it },
                )
                1 -> {
                    if (platformInTransit.isEmpty()) {
                        EmptyState(
                            title = "暂无在途包裹",
                            description = "登录平台后，在途包裹会显示在这里。",
                        )
                    } else {
                        PlatformParcelGroup(
                            platformInTransit,
                            onMarkPicked = { ctrl.markParcelPicked(it) },
                            onCopy = { toast = "已复制 $it" },
                            onOpenDetail = { detailParcel = it },
                        )
                    }
                }
                else -> {
                    if (picked.isEmpty() && platformPicked.isEmpty()) {
                        EmptyState(title = "还没有已取记录")
                    } else {
                        if (platformPicked.isNotEmpty()) {
                            PlatformParcelGroup(
                                platformPicked,
                                onMarkPicked = { ctrl.markParcelPicked(it) },
                                onCopy = { toast = "已复制 $it" },
                                onOpenDetail = { detailParcel = it },
                            )
                        }
                        picked.forEach { p ->
                            ExpressPickupCard(
                                pickup = p,
                                onCopy = { toast = "已复制 $it" },
                                onMarkPicked = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { repo.markUnpicked(p.id) }
                                        reload()
                                    }
                                },
                                onDelete = { pendingDelete = p },
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            // 包裹详情面板留在 scaffold 内容槽内（同考试页 f2af2e9）：
            // 拿到弹层宿主，不退回就地绘制；只切 parcel，关闭走退场动画。
            ExpressDetailSheet(
                parcel = detailParcel,
                ctrl = ctrl,
                onDismiss = { detailParcel = null },
                onCopy = { toast = "已复制 $it" },
            )
        }
    }
    if (showAdd) {
        ExpressAddDialog(
            onDismiss = { showAdd = false },
            onConfirm = { code, carrier, station, note ->
                showAdd = false
                scope.launch {
                    withContext(Dispatchers.IO) {
                        repo.addManual(code, carrier, station, note.ifBlank { null })
                    }
                    reload()
                    toast = "已添加"
                }
            },
        )
    }
    pendingDelete?.let { p ->
        ExpressDeleteDialog(
            code = p.code,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                scope.launch {
                    withContext(Dispatchers.IO) { repo.softDelete(p.id) }
                    reload()
                    toast = "已删除"
                }
            },
        )
    }
    toast?.let {
        LaunchedEffect(it) {
            kotlinx.coroutines.delay(1800)
            toast = null
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Card(
                modifier = Modifier.padding(bottom = 120.dp),
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(it, fontSize = 12.sp, color = scheme.onSurface)
            }
        }
    }
}

/**
 * 待取段：平台包裹按驿站分组 + 平台包裹快捷跳转区 + 短信/手动取件码。
 */
@Composable
private fun ExpressParcelWaiting(
    ctrl: ExpressController,
    pending: List<ExpressPickup>,
    platformWaiting: List<ExpressParcel>,
    jumpEdit: Boolean,
    onJumpEdit: () -> Unit,
    onCopy: (String) -> Unit,
    onMarkPicked: (ExpressPickup) -> Unit,
    onDelete: (ExpressPickup) -> Unit,
    onOpenDetail: (ExpressParcel) -> Unit = {},
) {
    if (platformWaiting.isNotEmpty()) {
        PlatformParcelGroup(
            platformWaiting,
            onMarkPicked = { ctrl.markParcelPicked(it) },
            onCopy = onCopy,
            onOpenDetail = onOpenDetail,
        )
    }
    // 平台报错（一行小字，不占整卡）
    ctrl.parcelsErrors.takeIf { it.isNotEmpty() }?.let { errs ->
        Text(
            text = errs.entries.joinToString("；") { "${it.key.label}：${it.value}" },
            fontSize = 11.sp,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (pending.isNotEmpty()) {
        com.haooz.nexioui.smalltitle.SmallTitle("待取件")
        pending.forEach { p ->
            ExpressPickupCard(
                pickup = p,
                onCopy = onCopy,
                onMarkPicked = { onMarkPicked(p) },
                onDelete = { onDelete(p) },
            )
            Spacer(Modifier.height(8.dp))
        }
    }
    // 快捷跳转（待取列表下方；编辑模式可隐藏/排序）
    ExpressQuickJump(jumpEdit = jumpEdit, onEdit = onJumpEdit)
    if (pending.isEmpty() && platformWaiting.isEmpty()) {
        EmptyState(
            title = "暂无待取件",
            description = "登录平台后，待取包裹会显示在这里。",
        )
    }
}

/**
 * 平台包裹按**驿站分组**显示：驿站名小字在左，取件码超大等宽字体在右。
 */
@Composable
private fun PlatformParcelGroup(
    parcels: List<ExpressParcel>,
    onMarkPicked: ((ExpressParcel) -> Unit)? = null,
    onCopy: (String) -> Unit = {},
    onOpenDetail: (ExpressParcel) -> Unit = {},
) {
    val scheme = NexioTheme.colorScheme
    parcels.groupBy { it.station.ifBlank { it.platform } }.forEach { (station, items) ->
        com.haooz.nexioui.smalltitle.SmallTitle(station)
        items.forEach { p ->
            // 左滑标记已取 / 右滑复制取件码（与短信取件码卡同一套手势）
            com.haooz.chedule.ui.components.SwipeActionRow(
                key = p.dedupeKey,
                leftActions = listOf(
                    com.haooz.chedule.ui.components.SwipeAction(
                        label = if (p.status == ExpressParcelStatus.PICKED) "撤销" else "已取",
                        icon = com.haooz.nexioui.icon.NexioIcons.Ok,
                        color = androidx.compose.ui.graphics.Color(0xFF3E9B4F),
                        onClick = { onMarkPicked?.invoke(p) },
                    ),
                ),
                rightActions = listOf(
                    com.haooz.chedule.ui.components.SwipeAction(
                        label = "复制",
                        icon = com.haooz.nexioui.icon.NexioIcons.Copy,
                        onClick = { p.pickupCode?.let(onCopy) },
                    ),
                ),
            ) {
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpenDetail(p) },
                insideMargin = PaddingValues(0.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = p.carrier,
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariant,
                        )
                        p.trackingNo?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                text = it,
                                fontSize = 10.sp,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    if (!p.pickupCode.isNullOrBlank()) {
                        Text(
                            text = p.pickupCode,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = scheme.onSurface,
                            maxLines = 1,
                        )
                    } else {
                        Text(
                            text = when (p.status) {
                                ExpressParcelStatus.WAIT_PICKUP -> "待取"
                                ExpressParcelStatus.IN_TRANSIT -> "运输中"
                                ExpressParcelStatus.PICKED -> "已签收"
                                ExpressParcelStatus.TIMEOUT -> "已过期"
                                ExpressParcelStatus.UNKNOWN -> "未知"
                            },
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
            } // SwipeActionRow
            Spacer(Modifier.height(8.dp))
        }
    }
}
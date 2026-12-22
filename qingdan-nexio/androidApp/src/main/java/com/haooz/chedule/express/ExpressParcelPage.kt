// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocPadding
import com.haooz.chedule.qingdan.qingdanDocTopPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.EmptyState
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 快递 · 包裹页（节点 2：短信取件码 + 手动添加）。
 *
 * 结构（自上而下）：运单查询卡（占位待节点 7）→ 三分段 → 分组列表。
 * 待取段混排两条来源：平台包裹（后续节点）与本机短信识别（本节点）。
 *
 * 短信口径：开关默认关，打开才申请 READ_SMS；拒绝则降级为手动粘贴，不重复弹窗。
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

    fun reload() {
        pending = repo.pending()
        picked = repo.picked()
    }

    /** 扫一次短信并合并（已取状态不会被回退，tombstone 不复活）。 */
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
            // 拒绝：开关回弹关闭 + 说明，不重复弹窗骚扰
            ExpressPrefs.setSmsEnabled(false)
            smsEnabled = false
            smsDenied = true
        }
    }

    // 进页面：开关已开则扫一次（频率克制，仅页面进入时）
    LaunchedEffect(Unit) {
        // 平台包裹：有登录态才拉（无凭据直接读本地缓存）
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
                style = com.haooz.nexioui.theme.NexioTheme.textStyles.body2,
                color = scheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showAdd = true }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        },
    ) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                // 顶距必须走 qingdanDocPadding 的口径（状态栏 + 折叠栏高），
                // 否则首项会钻到标题栏下面
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 短信开关引导（未开启时置顶可见，是主路径的引导）
            if (!smsEnabled) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(14.dp),
                    colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (smsDenied) "短信权限被拒绝，可改用手动添加" else "从本机短信自动识别取件码",
                            style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "只读取短信正文提取取件码，不上传、不读取发件人和联系人；数据只存本机、不进备份。",
                            style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
                            color = scheme.onSurfaceVariant,
                            lineHeight = 17.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            com.haooz.nexioui.button.Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.READ_SMS) },
                                minHeight = 0.dp,
                                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                            ) { Text("开启") }
                            com.haooz.nexioui.button.FlatTextButton(
                                text = "手动添加",
                                onClick = { showAdd = true },
                            )
                        }
                    }
                }
            }

            // 三段
            SegmentedControl(
                options = listOf(
                    "待取 ${pending.size}",
                    "运输中 ${ctrl.parcels.count { it.status == ExpressParcelStatus.IN_TRANSIT }}",
                    "已签收 ${picked.size}",
                ),
                selectedIndex = segment,
                onSelect = { segment = it },
                backdrop = backdrop,
            )

            when (segment) {
                0 -> {
                    // 平台包裹（顺丰/淘宝/拼多多有列表，京东只有身份码）
                    val platformParcels = ctrl.parcels.filter { it.status == ExpressParcelStatus.WAIT_PICKUP }
                    if (platformParcels.isNotEmpty()) {
                        SmallTitle("驿站待取")
                        platformParcels.forEach { parcel ->
                            ExpressParcelCard(parcel, onClick = { detailParcel = parcel })
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    ctrl.parcelsErrors.takeIf { it.isNotEmpty() }?.let { errs ->
                        Text(
                            text = errs.entries.joinToString("；") { "${it.key.label}：${it.value}" },
                            style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    if (pending.isEmpty() && platformParcels.isEmpty()) {
                        EmptyState(
                            title = "暂无待取件",
                            description = if (smsEnabled) {
                                "短信里没有识别到新的取件码。"
                            } else {
                                "开启短信识别，或手动添加取件码。"
                            },
                        )
                    } else if (pending.isNotEmpty()) {
                        SmallTitle("待取件")
                        pending.forEach { p ->
                            ExpressPickupCard(
                                pickup = p,
                                onCopy = { toast = "已复制 $it" },
                                onMarkPicked = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { repo.markPicked(p.id) }
                                        reload()
                                    }
                                },
                                onDelete = { pendingDelete = p },
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
                1 -> {
                    val inTransit = ctrl.parcels.filter { it.status == ExpressParcelStatus.IN_TRANSIT }
                    if (inTransit.isNotEmpty()) {
                        SmallTitle("运输中")
                        inTransit.forEach { parcel ->
                            ExpressParcelCard(parcel, onClick = { detailParcel = parcel })
                            Spacer(Modifier.height(8.dp))
                        }
                    } else {
                        SmallTitle("运输中")
                        EmptyState(
                            title = "暂无在途包裹",
                            description = "登录平台后，在途包裹会显示在这里。",
                        )
                    }
                }
                else -> {
                    if (picked.isEmpty()) {
                        EmptyState(title = "还没有已取记录")
                    } else {
                        SmallTitle("已签收")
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
        }
    }

    ExpressDetailSheet(
        parcel = detailParcel,
        ctrl = ctrl,
        onDismiss = { detailParcel = null },
        onCopy = { toast = "已复制 $it" },
    )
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
                colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
            ) {
                Text(it, style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1, color = scheme.onSurface)
            }
        }
    }
}

/**
 * 平台包裹卡片（0.8.x）：驿站 + 运单号/取件码 + 状态。
 *
 * 与短信取件码卡刻意区分：平台包裹**不一定有取件码**（在途件没有），
 * 所以右列有码时显示大字码、无码时显示状态文案。
 */
@Composable
private fun ExpressParcelCard(parcel: ExpressParcel, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = parcel.station.ifBlank { parcel.platform },
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                val sub = buildString {
                    append(parcel.carrier)
                    parcel.trackingNo?.takeIf { it.isNotBlank() }?.let { append(" · "); append(it) }
                    parcel.goodsName?.takeIf { it.isNotBlank() }?.let { append(" · "); append(it) }
                }
                Text(
                    text = sub,
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (!parcel.pickupCode.isNullOrBlank()) {
                Text(
                    text = parcel.pickupCode,
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.title3,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
            } else {
                Text(
                    text = when (parcel.status) {
                        ExpressParcelStatus.WAIT_PICKUP -> "待取"
                        ExpressParcelStatus.IN_TRANSIT -> "运输中"
                        ExpressParcelStatus.PICKED -> "已签收"
                        ExpressParcelStatus.TIMEOUT -> "已过期"
                        ExpressParcelStatus.UNKNOWN -> "未知"
                    },
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

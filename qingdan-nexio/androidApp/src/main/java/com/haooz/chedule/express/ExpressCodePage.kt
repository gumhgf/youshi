// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.barcode.BarcodeCanvas
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.express.platform.model.CodeType
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.qingdan.moduleDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 快递 · 身份码页（0.8.x 改版，规格见派活清单「快递三页签」）。
 *
 * - 只显示**已登录**平台，未登录平台不出现；
 * - 平台紧凑卡片：平台名 + 绿点 + 刷新倒计时 + 条形码 + 底部**进度条**（临近到期变黄）；
 * - 点条码进**全屏出示**（白底、放大、亮度拉满、常亮、左右滑切换、码号只露头尾）。
 */
@Composable
fun ExpressCodePage(ctrl: ExpressController, onExit: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    // 进页面取一次码（有 30 秒节流）
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(380)
        ctrl.refreshCodes()
    }

    // 到期自动重取（带 20s 兜底节流，防每秒打接口）
    LaunchedEffect(Unit) {
        var lastAutoRefresh = 0L
        while (true) {
            kotlinx.coroutines.delay(1000)
            val now = System.currentTimeMillis()
            val anyExpired = ctrl.codes.values.any { c -> (c.expireAt ?: return@any false) <= now }
            if (anyExpired && now - lastAutoRefresh > 20_000) {
                lastAutoRefresh = now
                ctrl.refreshCodes(force = true)
            }
        }
    }

    // 全屏出示的目标平台
    var fullscreenPlatform by remember { mutableStateOf<Platform?>(null) }
    // 每秒重算倒计时（刷新倒计时文字与进度条）；tick 只是触发重组
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            tick++
        }
    }

    DocumentPageScaffold(title = "身份码", onBack = onExit) { scrollBehavior, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .qingdanDocScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(moduleDocPadding(hasSmallTitle = true)),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 只渲染已登录平台；一个都没登录时给空态，不留提示小字
            val loggedInPlatforms = Platform.entries.filter { ctrl.isLoggedIn(it) }
            if (loggedInPlatforms.isEmpty()) {
                SmallTitle("平台身份码")
                Text(
                    text = "还没有登录任何平台，去「我的」登录后这里会出现身份码。",
                    style = NexioTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                loggedInPlatforms.forEach { p ->
                    val code = ctrl.codes[p]
                    val err = ctrl.codeErrors[p]
                    if (code != null) {
                        ExpressCodeCard(
                            platform = p,
                            code = code,
                            nowMs = System.currentTimeMillis() + tick * 0, // 读 tick 以触发每秒重组
                            onClick = { fullscreenPlatform = p },
                        )
                    } else {
                        // 已登录但还没取到码（首次加载 / 失败）——给一行状态，不占整卡
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = p.label,
                                fontSize = 13.sp,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = err?.let { "取码失败：$it" } ?: "取码中…",
                                fontSize = 11.sp,
                                color = if (err != null) scheme.error else scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    // 全屏出示：把当前所有已登录且取到码的平台传进去（左右滑动切换）
    fullscreenPlatform?.let {
        val entries = Platform.entries
            .filter { ctrl.isLoggedIn(it) }
            .mapNotNull { p -> ctrl.codes[p]?.let { c -> p to c } }
        if (entries.isNotEmpty()) {
            ExpressCodeFullscreen(entries = entries, onDismiss = { fullscreenPlatform = null })
        } else {
            fullscreenPlatform = null
        }
    }
}

/**
 * 平台身份码卡片（紧凑）：
 * 平台名 + 绿点 + 刷新倒计时 / 条形码（点击进全屏）/ 底部进度条（临近到期变黄）。
 */
@Composable
private fun ExpressCodeCard(
    platform: Platform,
    code: com.haooz.chedule.express.platform.model.IdentityCode,
    nowMs: Long,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val remainMs = code.expireAt?.let { (it - nowMs).coerceAtLeast(0) }
    val remainSec = remainMs?.let { it / 1000 }
    val totalMs = 180_000L // 3 分钟周期（各平台口径不同，这里只做粗略进度）
    val progress = remainMs?.let { (it.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) } ?: 1f
    val nearExpire = remainSec != null && remainSec <= 30
    val accent = ExpressPlatformStyle.color(platform)

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // 头行：平台色块 + 平台名 + 绿点 + 倒计时
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = ExpressPlatformStyle.initial(platform),
                        fontSize = 11.sp,
                        color = androidx.compose.ui.graphics.Color.White,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = platform.label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                // 绿点 = 已登录
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(androidx.compose.ui.graphics.Color(0xFF34C759)),
                )
            }
            // 条码（点击进全屏）
            val modules = remember(code.content) { Code128.encode(code.content) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onClick() },
            ) {
                BarcodeCanvas(
                    modules = modules,
                    barHeight = 72.dp,
                    quietZone = 8.dp,
                )
            }
            // 底部：倒计时 + 进度条
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        remainSec == null -> ""
                        remainSec <= 0 -> "已过期，即将刷新"
                        else -> "约 ${remainSec} 秒后刷新"
                    },
                    fontSize = 11.sp,
                    color = if (nearExpire) scheme.error else scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
            // 进度条（临近到期变黄）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(scheme.outline.copy(alpha = 0.15f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            if (nearExpire) androidx.compose.ui.graphics.Color(0xFFFFB020) else accent,
                        ),
                )
            }
        }
    }
}
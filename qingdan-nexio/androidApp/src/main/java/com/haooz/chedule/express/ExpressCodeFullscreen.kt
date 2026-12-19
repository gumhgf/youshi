// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.haooz.nexioui.barcode.BarcodeCanvas
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.express.platform.model.IdentityCode
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.delay

/**
 * 身份码全屏出示（0.8.x）。
 *
 * 规格（用户定案）：
 * - 纯白底、条码横贯屏幕放大、**亮度自动拉满**、常亮不息屏；
 * - 码号只露头尾（中间打码），防止被旁人记住；
 * - 左右滑动切换已登录平台，标题 / 码号 / 倒计时随切换更新，底部圆点指示；
 * - 只有一个平台时圆点隐藏且不可滑；
 * - 点空白处或关闭按钮退出，**亮度恢复进入前的值**。
 */
@Composable
fun ExpressCodeFullscreen(
    entries: List<Pair<Platform, IdentityCode>>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    // 记住进入前的亮度：退出时必须恢复（只恢复自己的窗口亮度，不改系统设置）
    var originalBrightness by remember { mutableFloatStateOf(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) }

    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
            ?: (view.rootView.context as? android.app.Activity)?.window
        if (window != null) {
            originalBrightness = window.attributes.screenBrightness
            // 亮度拉满 + 常亮
            window.attributes = window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (window != null) {
                window.attributes = window.attributes.apply {
                    screenBrightness = originalBrightness
                }
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    val pagerState = rememberPagerState(initialPage = 0) { entries.size }

    // 每秒刷新倒计时（码的剩余秒数）
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            tick++
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .clickableNoRipple { onDismiss() },
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = entries.size > 1,
            ) { page ->
                val (platform, code) = entries[page]
                val scheme = NexioTheme.colorScheme
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 标题（平台名）
                    Text(
                        text = platform.label,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Black,
                    )
                    Spacer(Modifier.height(24.dp))
                    // 条码横贯屏幕放大
                    val modules = remember(code.content) { Code128.encode(code.content) }
                    BarcodeCanvas(
                        modules = modules,
                        barHeight = 180.dp,
                        quietZone = 16.dp,
                    )
                    Spacer(Modifier.height(20.dp))
                    // 码号只露头尾
                    Text(
                        text = maskCode(code.content),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        color = Color.Black,
                    )
                    Spacer(Modifier.height(12.dp))
                    // 倒计时
                    val remain = code.expireAt?.let { (it - System.currentTimeMillis()) / 1000 }
                    Text(
                        text = when {
                            remain == null -> ""
                            remain <= 0 -> "已过期，请关闭后刷新"
                            else -> "约 ${remain / 60} 分钟后需刷新"
                        },
                        fontSize = 13.sp,
                        color = if (remain != null && remain <= 0) scheme.error else Color(0xFF666666),
                    )
                }
            }

            // 关闭按钮（右上角）
            Text(
                text = "关闭",
                fontSize = 15.sp,
                color = Color.Black,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .clickableNoRipple(onDismiss)
                    .padding(8.dp),
            )

            // 底部圆点指示（只有一个平台时隐藏）
            if (entries.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(entries.size) { i ->
                        Box(
                            modifier = Modifier
                                .size(if (i == pagerState.currentPage) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i == pagerState.currentPage) Color.Black
                                    else Color.Black.copy(alpha = 0.25f),
                                ),
                        )
                    }
                }
            }
        }
    }
}

/** 码号只露头尾：保留前 4 位与后 4 位，中间打码。 */
private fun maskCode(code: String): String {
    if (code.length <= 8) return code
    return code.take(4) + "·".repeat(code.length - 8) + code.takeLast(4)
}

/** 无涟漪点击（全屏层用）。 */
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(onClick = onClick))
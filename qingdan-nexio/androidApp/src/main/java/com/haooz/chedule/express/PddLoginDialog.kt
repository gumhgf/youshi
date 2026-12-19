// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.webkit.CookieManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.express.platform.api.CapturedRequest
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.delay

/**
 * 拼多多登录（0.8.x，WebView 路线）。
 *
 * 为什么不用「App 内渲染二维码 + 手机端拼多多扫」：那需要二维码编码器
 * （本工程零依赖，CODE128 是自写的，QR 没写）。WebView 里同样可以扫码/登录，
 * 且凭据（`PDDAccessToken`）能直接读到——与上游的 WebView 兜底同一条路。
 *
 * ⚠️ 已知风险（上游也写明）：拼多多的**短信登录会踢掉官方 App 的登录态**。
 * 页面里如果只有短信入口，用户需自行权衡；本弹窗只做页面承载与 Cookie 判定，不做引导。
 */
@Composable
fun PddLoginDialog(ctrl: ExpressController, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    var status by remember { mutableStateOf("在下方页面完成登录（扫码或短信），成功后会自动识别") }

    // 轮询 Cookie：出现 PDDAccessToken 即成功
    LaunchedEffect(Unit) {
        while (true) {
            delay(1200)
            val raw = CookieManager.getInstance()
                .getCookie("https://mobile.yangkeduo.com/").orEmpty()
            if (raw.isBlank()) continue
            val cookies = raw.split("; ").mapNotNull { pair ->
                val i = pair.indexOf('=')
                if (i > 0) pair.substring(0, i) to pair.substring(i + 1) else null
            }.toMap()
            val adapter = ctrl.session.adapter(Platform.PDD) ?: continue
            val cred = runCatching {
                adapter.detectLoginSuccess(CapturedRequest("", "GET", emptyMap()), cookies)
            }.getOrNull()
            if (cred != null) {
                ctrl.session.upsert(cred)
                onSuccess()
                return@LaunchedEffect
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.defaultColors(),
            insideMargin = PaddingValues(16.dp),
        ) {
            Text("拼多多登录", fontSize = 16.sp, color = scheme.onSurface)
            Text(status, fontSize = 11.sp, color = scheme.onSurfaceVariant)
        }
    }

    ExpressWebSheet(
        initialUrl = "https://mobile.yangkeduo.com/login.html",
        title = "拼多多 · 登录",
        onClose = onDismiss,
    )
}
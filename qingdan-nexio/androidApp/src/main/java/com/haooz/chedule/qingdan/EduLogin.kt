package com.haooz.chedule.qingdan

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.material.Text

/**
 * 教务登录（0.6.2 改版）：**只提供网页内手动登录**。
 *
 * v0.6.0 那套 WebView 自动填充 / 自动提交（EduLoginSheet + EDU_PROBE_JS +
 * eduFillJs 两段状态机）已整体移除。原因有三：
 * 1. 登录页 DOM 从未真机联调，选择器全是猜测，实际跑不通；
 * 2. 学校走 sdp.lyu.edu.cn 的 WebVPN，网关要求页面上下文与 UA 绑定，
 *    脚本化提交极易触发风控甚至锁号；
 * 3. 用户已明确定调——登录只由本人手动完成，套用原版导入课表的登录页与
 *    会话机制，App 不接触也不保存密码。
 *
 * 现在的做法：主入口直接进「自带导入」的网页外壳（[EduWebCenterPage] /
 * WebViewScreen），用户在教务网页里自己登录；本文件只保留一个轻量的
 * 全屏 WebView 弹层，供成绩页等处在会话失效时就地重新登录。
 */

@SuppressLint("SetJavaScriptEnabled")
private fun WebView.applyEduSettings() {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.cacheMode = WebSettings.LOAD_DEFAULT
    settings.loadWithOverviewMode = true
    settings.useWideViewPort = true
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
}

/**
 * 全屏网页弹层（手动登录用）。与课表导入共用同一个 WebView Cookie 容器，
 * 登录一次后主入口的教务网页也是登录态。
 */
@Composable
fun EduWebSheet(
    initialUrl: String,
    title: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = NexioTheme.colorScheme
    val webView = remember {
        WebView(context).apply {
            applyEduSettings()
            webViewClient = WebViewClient()
        }
    }
    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }
    LaunchedEffect(webView) { webView.loadUrl(initialUrl) }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(Modifier.fillMaxSize().background(scheme.background)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "关闭",
                    color = scheme.primary,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .clickable { onClose() }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    title,
                    color = scheme.onBackground,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
        }
    }
}

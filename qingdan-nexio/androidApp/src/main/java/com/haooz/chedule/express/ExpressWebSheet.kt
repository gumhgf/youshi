// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
 * 通用全屏 WebView 弹层（0.8.x）：淘宝风控页 / 京东滑块 / 拼多多扫码二次验证都用它。
 *
 * 与教务的 `EduWebSheet` 同款写法（同一套 WebView 设置与销毁策略），
 * 额外提供两种回调：
 * - [onJsMessage]：JS 桥 `AndroidCaptcha.onCaptcha(json)` 回传（京东滑块截 vt、顺丰极验四件套）；
 * - [onPageUrl]：页面跳转回调（拼多多扫码/淘宝风控靠 URL 判断完成）。
 *
 * ⚠️ Cookie 容器与主 WebView 共用（`CookieManager`），所以淘宝/拼多多登录态
 * 在登录完成后能直接被 `CookieManager.getCookie` 读出——这与 mashangqu 的口径一致。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ExpressWebSheet(
    initialUrl: String,
    title: String,
    onClose: () -> Unit,
    onJsMessage: ((String) -> Unit)? = null,
    onPageUrl: ((String) -> Unit)? = null,
    /** 把 assets/ 映射到 https://appassets.androidplatform.net/（极验 gt4 要求 https origin）。 */
    serveAssets: Boolean = false,
    /** 每次页面加载完成后注入的 JS（京东滑块截 vt 用）。 */
    injectOnFinished: String? = null,
    /**
     * 去掉 UA 里的 `; wv` 标记并启用软件渲染。
     *
     * 京东 jcap 滑块 / 拼多多验证页会**识别 WebView 后不渲染**（白屏）；
     * 上游实测的两个 workaround 就是这两条，缺一个都可能白屏。
     */
    mobileChromeMask: Boolean = false,
) {
    val context = LocalContext.current
    val scheme = NexioTheme.colorScheme
    // assets 映射（懒构造，仅 serveAssets 时用）
    val assetLoader: androidx.webkit.WebViewAssetLoader? = remember(serveAssets) {
        if (!serveAssets) null
        else androidx.webkit.WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", androidx.webkit.WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            if (mobileChromeMask) {
                // 去 "; wv" 标记，伪装成移动端 Chrome（风控页据此决定是否渲染）
                settings.userAgentString = settings.userAgentString.replace("; wv", "")
                settings.mediaPlaybackRequiresUserGesture = false
                // 软件渲染：嵌在 Compose Dialog 里的 WebView 硬件合成可能不出帧
                setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
                android.webkit.WebView.setWebContentsDebuggingEnabled(true)
            }
            if (onJsMessage != null) {
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onCaptcha(dataJson: String) {
                            android.os.Handler(context.mainLooper).post { onJsMessage(dataJson) }
                        }
                    },
                    "AndroidCaptcha",
                )
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    url?.let { onPageUrl?.invoke(it) }
                    injectOnFinished?.let { view?.evaluateJavascript(it, null) }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    val req = request ?: return null
                    // assets 映射（serveAssets=true 时）：极验 gt4.js 要求正常 https origin
                    if (serveAssets) {
                        assetLoader?.shouldInterceptRequest(req.url)?.let { return it }
                    }
                    // 极验/滑块页（京东、顺丰）的 JSONP 请求在本 WebView 被 ORB 拦时
                    // 原生代发兜底：与 mashangqu 的做法一致（只代理 gcaptcha4/gstatic 域）。
                    val host = req.url.host ?: return null
                    if (req.method == "GET" &&
                        (host.endsWith("gcaptcha4.geetest.com") || host.endsWith("gstatic.geetest.com"))
                    ) {
                        return try {
                            val conn = java.net.URL(req.url.toString()).openConnection() as java.net.HttpURLConnection
                            conn.connectTimeout = 8000
                            conn.readTimeout = 8000
                            conn.requestMethod = req.method
                            val code = conn.responseCode
                            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.readBytes()
                            if (body == null) null
                            else WebResourceResponse(
                                conn.contentType?.substringBefore(';') ?: "text/javascript",
                                "utf-8",
                                java.io.ByteArrayInputStream(body),
                            )
                        } catch (_: Exception) {
                            null
                        }
                    }
                    return null
                }
            }
            loadUrl(initialUrl)
        }
    }
    LaunchedEffect(webView) {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
    }
    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }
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
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.body2,
                    modifier = Modifier
                        .clickable { onClose() }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    title,
                    color = scheme.onBackground,
                    style = com.haooz.nexioui.theme.NexioTheme.textStyles.headline2,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
        }
    }
}
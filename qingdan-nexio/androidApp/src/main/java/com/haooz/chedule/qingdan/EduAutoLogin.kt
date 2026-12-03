package com.haooz.chedule.qingdan

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * 教务自动登录（v0.6.8）——**隐藏 WebView 走真实网页流程**，不猜接口。
 *
 * 为什么不是 OkHttp 直连：v0.6.0 试过，真实 WebVPN 上有 JS 挑战 + 302 链，
 * 纯 HTTP 走不通（0.6.2 已整体移除）。这里换了思路：开一个不可见的 WebView，
 * 用和用户手动登录完全相同的页面、表单、Cookie，只是把「填字 + 点按钮」换成
 * 注入 JS。因为 CookieManager 是全局的，登录成功后会话对 App 所有页面立即可用。
 *
 * 登录链（真机实测，临沂大学）：WebVPN 入口 → 「服务协议」勾选 + CAS 登录
 * → CAS 账号密码页 → 正方「统一身份认证登录」→ 教学管理信息服务平台。
 * 每一步都是「探测当前页长什么样 → 做对应动作」，所以中途改版也不会硬崩，
 * 只会退化为「需要手动」。[EduSession.probe] 负责最终验收。
 */
object EduAutoLogin {

    sealed interface Result {
        data class Success(val url: String) : Result
        data class Failed(val reason: String) : Result
    }

    /** WebVPN 对移动 UA 会返回 500，必须和网页壳一样用桌面 UA。 */
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private const val PROBE_JS = """
        (function(){
          try {
            var d = document, t = (d.body && d.body.innerText) || '';
            var u = d.querySelector('input[name=username],input#username,input[name=yhm],input#yhm');
            var p = d.querySelector('input[type=password]');
            var box = d.querySelector('input[type=checkbox]');
            var cas = false, sso = false;
            var all = d.querySelectorAll('button,a,div,span,input[type=button],input[type=submit]');
            for (var i = 0; i < all.length; i++) {
              var s = ((all[i].innerText || all[i].value || '') + '').replace(/\s+/g, '').slice(0, 24);
              if (!cas && /CAS登录/i.test(s)) cas = true;
              if (!sso && /统一身份认证/.test(s)) sso = true;
            }
            return JSON.stringify({
              url: location.href,
              hasUser: !!u, hasPass: !!p, hasAgree: !!box,
              cas: cas, sso: sso,
              jwglxt: location.href.indexOf('/jwglxt/') >= 0 || t.indexOf('教学管理信息服务平台') >= 0,
              tail: t.replace(/\s+/g, ' ').slice(0, 60)
            });
          } catch (e) { return JSON.stringify({ url: '', err: '' + e }); }
        })()
    """

    private fun fillJs(user: String, password: String): String {
        val u = JSONObject.quote(user)
        val p = JSONObject.quote(password)
        return """
        (function(u, p){
          try {
            var d = document;
            var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
            function setv(el, v) {
              if (!el) return false;
              el.focus();
              setter.call(el, v);
              el.dispatchEvent(new Event('input', { bubbles: true }));
              el.dispatchEvent(new Event('change', { bubbles: true }));
              return true;
            }
            var us = d.querySelector('input[name=username],input#username,input[name=yhm],input#yhm');
            var pw = d.querySelector('input[type=password]');
            var ok = setv(us, u) & setv(pw, p);
            // 有些 CAS 页把协议勾选放在同一屏
            var box = d.querySelector('input[type=checkbox]');
            if (box && !box.checked) box.click();
            var f = (us && us.form) || (pw && pw.form);
            var btn = (f && f.querySelector('button[type=submit],input[type=submit]')) ||
                      d.querySelector('button[type=submit],input[type=submit]');
            if (btn) btn.click(); else if (f) f.submit();
            return JSON.stringify({ filled: !!ok, submitted: !!(btn || f) });
          } catch (e) { return JSON.stringify({ filled: false, submitted: false }); }
        })($u, $p)
        """
    }

    private fun clickJs(pattern: String): String = """
        (function(){
          try {
            var re = new RegExp(${JSONObject.quote(pattern)}, 'i');
            var box = document.querySelector('input[type=checkbox]');
            if (box && !box.checked) box.click();
            var all = document.querySelectorAll('button,a,div,span,input[type=button],input[type=submit]');
            for (var i = 0; i < all.length; i++) {
              var s = ((all[i].innerText || all[i].value || '') + '').replace(/\s+/g, '');
              if (re.test(s)) { all[i].click(); return 'clicked'; }
            }
            return 'none';
          } catch (e) { return 'err'; }
        })()
    """

    private suspend fun WebView.eval(js: String): String? = suspendCancellableCoroutine { cont ->
        evaluateJavascript(js) { value -> cont.resume(value) }
    }

    /**
     * 在后台把整套登录链跑一遍。调用方应保证在主线程之外（内部会切主线程建 WebView）。
     *
     * @param timeoutMs 整条链的预算。实测一次完整登录 8–20 秒。
     */
    suspend fun login(context: Context, timeoutMs: Long = 75_000L): Result {
        val studentId = EduCredentials.studentId(context)
            ?: return Result.Failed("还没有保存学号与密码")
        val password = EduCredentials.zhengfangPassword(context)
            ?: return Result.Failed("还没有保存学号与密码")

        return withContext(Dispatchers.Main) {
            val webView = newWebView(context)
            try {
                webView.loadUrl(EduSession.GRADES_PAGE_URL)
                val deadline = System.currentTimeMillis() + timeoutMs
                var lastFilledUrl = ""
                var lastClickAt = 0L
                var lastUrl = ""
                while (System.currentTimeMillis() < deadline) {
                    delay(900)
                    val probe = JSONObject(webView.eval(PROBE_JS) ?: "{}")
                    val url = probe.optString("url")
                    lastUrl = url
                    if (probe.optBoolean("jwglxt")) return@withContext Result.Success(url)

                    // 1) 账号密码页：填 + 提交（同一个 URL 只提交一次，避免连环提交被锁）
                    if (probe.optBoolean("hasUser") && probe.optBoolean("hasPass")) {
                        if (url != lastFilledUrl) {
                            lastFilledUrl = url
                            webView.eval(fillJs(studentId, password))
                            delay(600)
                            continue
                        }
                    }
                    // 2) 协议 + CAS 登录
                    if (probe.optBoolean("cas") && !probe.optBoolean("hasPass")) {
                        if (System.currentTimeMillis() - lastClickAt > 2_500) {
                            lastClickAt = System.currentTimeMillis()
                            webView.eval(clickJs("CAS\\s*登录"))
                        }
                        continue
                    }
                    // 3) 正方「统一身份认证登录」
                    if (probe.optBoolean("sso")) {
                        if (System.currentTimeMillis() - lastClickAt > 2_500) {
                            lastClickAt = System.currentTimeMillis()
                            webView.eval(clickJs("统一身份认证"))
                        }
                    }
                }
                Result.Failed("75 秒内没走完登录链（最后停在 ${lastUrl.take(60)}）")
            } catch (e: Exception) {
                Result.Failed(e.message ?: "自动登录失败")
            } finally {
                runCatching { webView.stopLoading() }
                runCatching { webView.destroy() }
            }
        }
    }

    /** 建一个不可见的 WebView：与网页壳共用 CookieManager，所以登录完会话直接生效。 */
    @SuppressLint("SetJavaScriptEnabled")
    private fun newWebView(context: Context): WebView = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.userAgentString = DESKTOP_UA
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(this, true)
        webViewClient = WebViewClient()
    }
}
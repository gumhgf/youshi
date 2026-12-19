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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.express.platform.pdd.PddQrClient
import com.haooz.chedule.ui.components.text.miuix.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 拼多多登录对话框（0.8.x，**扫码主链路** + 二次验证原生作答）。
 *
 * 为什么不用短信登录：拼多多的短信登录会**踢掉官方 App 的登录态**（上游明确写的）。
 *
 * 流程（与上游一致）：
 * `query_qr_code` 生成二维码 → App 内渲染（ZXing）→ 用户存相册/截图用拼多多扫 →
 * 每 3s `check_qr_code` 轮询（60022 等待 / 60020 过期重刷）→ `authTicket` 换登录态；
 * 若 `54002`（二次验证）→ 按服务端类型分派：**1/2/3 短信码**、**101 知识答题**原生作答，
 * 其余转官方验证页 WebView 兜底。
 */
@Composable
fun PddLoginDialog(ctrl: ExpressController, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    val scope = rememberCoroutineScope()

    var qrContent by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf("正在生成二维码…") }
    var secretKey by remember { mutableStateOf("") }
    var ticket by remember { mutableStateOf("") }
    var vat by remember { mutableStateOf("") }
    var salt by remember { mutableStateOf("") }
    var needSms by remember { mutableStateOf(false) }
    var quiz by remember { mutableStateOf<PddQrClient.QuizQuestion?>(null) }
    /** 多选题已选中的选项 key（单选时只放一个）。 */
    var quizPicked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var quizOrder by remember { mutableStateOf(1) }
    var smsCode by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var verifyUrl by remember { mutableStateOf<String?>(null) }

    fun done(cred: com.haooz.chedule.express.platform.model.Credential) {
        ctrl.session.upsert(cred)
        onSuccess()
    }

    // 扫码 + 轮询主循环
    LaunchedEffect(Unit) {
        try {
            genLoop@ while (true) {
                val qr = ctrl.pddQr.genQr()
                secretKey = qr.secretKey
                qrContent = qr.qrContent
                hint = "打开拼多多 App → 扫一扫 → 相册，选择本二维码并确认登录"
                // 轮询当前码（有效期约 2 分钟）
                while (true) {
                    delay(3000)
                    when (val r = ctrl.pddQr.checkQr(secretKey)) {
                        is PddQrClient.CheckResult.Ticket -> {
                            ticket = r.ticket
                            hint = "已确认，正在换取登录态…"
                            when (val auth = ctrl.pddQr.authTicket(r.ticket, secretKey)) {
                                is PddQrClient.AuthResult.Ok -> {
                                    done(auth.credential)
                                    return@LaunchedEffect
                                }
                                is PddQrClient.AuthResult.NeedVerify -> {
                                    // ⚠️ 必须写回状态：handleVerify 的 vat 只是入参，
                                    // 短信/答题提交读的是这个状态变量；不写回就是空串，
                                    // 服务端返回 code=1000（参数非法）。
                                    vat = auth.verifyAuthToken
                                    ticket = r.ticket
                                    secretKey = secretKey
                                    handleVerify(
                                        ctrl = ctrl,
                                        vat = auth.verifyAuthToken,
                                        ticket = r.ticket,
                                        secretKey = secretKey,
                                        scope = scope,
                                        onSms = { needSms = true; hint = "验证码已发送，请输入短信验证码" },
                                        onQuiz = { q -> quiz = q; quizPicked = emptySet(); quizOrder = 1; hint = "请选择正确答案" },
                                        onWeb = { u -> verifyUrl = u },
                                        onOk = { done(it) },
                                        onSalt = { salt = it },
                                    )
                                    return@LaunchedEffect
                                }
                            }
                            break
                        }
                        is PddQrClient.CheckResult.Expired -> {
                            hint = "二维码已过期，正在刷新…"
                            continue@genLoop
                        }
                        is PddQrClient.CheckResult.Waiting -> Unit
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            hint = "扫码登录失败：${e.message}"
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.defaultColors(),
            insideMargin = PaddingValues(20.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("拼多多登录", style = com.haooz.nexioui.theme.NexioTheme.textStyles.headline2, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                    com.haooz.nexioui.button.FlatTextButton(
                        text = "关闭",
                        onClick = onDismiss,
                        minWidth = 0.dp,
                        minHeight = 0.dp,
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        textStyle = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                        textColor = scheme.onSurfaceVariant,
                    )
                }
                Text(hint, style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2, color = scheme.onSurfaceVariant)

                // 二维码（白底，扫码需要对比度）
                if (!needSms && quiz == null && verifyUrl == null) {
                    qrContent?.let { content ->
                        val bmp = remember(content) { renderQrBitmap(content) }
                        if (bmp != null) {
                            Box(
                                modifier = Modifier
                                    .background(Color.White)
                                    .padding(8.dp),
                            ) {
                                androidx.compose.foundation.Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "拼多多登录二维码",
                                    modifier = Modifier.size(220.dp),
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        } else {
                            Text("二维码渲染失败", style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1, color = scheme.error)
                        }
                    }
                }

                // 二次验证：短信码
                if (needSms) {
                    TextField(
                        value = smsCode,
                        onValueChange = { smsCode = it.take(6) },
                        modifier = Modifier.fillMaxWidth(),
                        label = "短信验证码",
                        singleLine = true,
                    )
                    Button(
                        onClick = {
                            busy = true; msg = null
                            scope.launch {
                                if (vat.isBlank() || salt.isBlank()) {
                                    msg = "验证会话已失效，请关闭后重新扫码"
                                    busy = false
                                    return@launch
                                }
                                runCatching {
                                    if (!ctrl.pddQr.userVerify(vat, salt, smsCode)) {
                                        error("验证码校验未通过")
                                    }
                                    ctrl.pddQr.authTicket(ticket, secretKey, vat, 1)
                                }.onSuccess { auth ->
                                    when (auth) {
                                        is PddQrClient.AuthResult.Ok -> done(auth.credential)
                                        is PddQrClient.AuthResult.NeedVerify ->
                                            verifyUrl = pddVerifyPageUrl(vat, secretKey, ticket)
                                    }
                                }.onFailure { msg = "验证失败：${it.message}" }
                                busy = false
                            }
                        },
                        enabled = !busy && smsCode.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 0.dp,
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) { Text("提交验证") }
                }

                // 二次验证：知识答题
                quiz?.let { q ->
                    Text(
                        text = q.desc,
                        style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                        color = scheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val multi = q.correctAnswerCnt > 1
                    if (multi) {
                        Text(
                            text = "多选题（需选 ${q.correctAnswerCnt} 项）",
                            style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    q.options.forEach { (key, label) ->
                        val picked = key in quizPicked
                        Text(
                            text = if (picked) "✓ $label" else label,
                            style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote1,
                            color = if (picked) scheme.primary else scheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                // 点选项只切换选中态；提交走下面的按钮
                                .clickable {
                                    quizPicked = if (multi) {
                                        if (picked) quizPicked - key else quizPicked + key
                                    } else {
                                        setOf(key)
                                    }
                                    msg = null
                                }
                                .padding(vertical = 8.dp),
                        )
                    }
                    com.haooz.nexioui.button.Button(
                        onClick = {
                            val chosen = quizPicked.toList()
                            if (chosen.isEmpty()) {
                                msg = "请先选择答案"
                                return@Button
                            }
                            if (multi && chosen.size != q.correctAnswerCnt) {
                                msg = "这道题需要选 ${q.correctAnswerCnt} 项"
                                return@Button
                            }
                            busy = true; msg = null
                            scope.launch {
                                if (vat.isBlank() || salt.isBlank()) {
                                    msg = "验证会话已失效，请关闭后重新扫码"
                                    busy = false
                                    return@launch
                                }
                                runCatching {
                                    ctrl.pddQr.challengeVerify(
                                        vat = vat,
                                        salt = salt,
                                        questionId = q.questionId,
                                        optionKeys = chosen,
                                        questionOrderNumber = if (q.questionOrder > 0) q.questionOrder else quizOrder,
                                    )
                                }.onSuccess { code ->
                                    when (code) {
                                        0 -> runCatching {
                                            ctrl.pddQr.authTicket(ticket, secretKey, vat, 1)
                                        }.onSuccess { auth ->
                                            when (auth) {
                                                is PddQrClient.AuthResult.Ok -> done(auth.credential)
                                                is PddQrClient.AuthResult.NeedVerify -> {
                                                    vat = auth.verifyAuthToken
                                                    runCatching { ctrl.pddQr.vcPreCk(auth.verifyAuthToken) }
                                                        .onSuccess { pre ->
                                                            salt = pre.salt
                                                            runCatching {
                                                                ctrl.pddQr.challengeCaptcha(auth.verifyAuthToken, pre.salt)
                                                            }.onSuccess { next ->
                                                                if (next != null) {
                                                                    quiz = next
                                                                    quizPicked = emptySet()
                                                                    quizOrder = 1
                                                                    msg = "还需继续验证"
                                                                } else {
                                                                    msg = "验证异常，请关闭后重新扫码"
                                                                }
                                                            }.onFailure { msg = "取题失败：${it.message}" }
                                                        }.onFailure { msg = "验证会话失效，请重新扫码" }
                                                }
                                            }
                                        }.onFailure { msg = "收尾失败：${it.message}" }
                                        3002 -> runCatching {
                                            ctrl.pddQr.challengeCaptcha(vat, salt)
                                        }.onSuccess { next ->
                                            if (next != null) {
                                                quiz = next
                                                quizPicked = emptySet()
                                                quizOrder++
                                                msg = "答案不正确，请再试一次"
                                            } else {
                                                msg = "验证异常，请关闭后重新扫码"
                                            }
                                        }.onFailure { msg = "取题失败：${it.message}" }
                                        else -> msg = "提交失败（code=$code）"
                                    }
                                }.onFailure { msg = "提交失败：${it.message}" }
                                busy = false
                            }
                        },
                        enabled = !busy && quizPicked.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 0.dp,
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = com.haooz.nexioui.button.ButtonDefaults.buttonColorsPrimary(),
                    ) { Text("提交答案") }
                }

                msg?.let { Text(it, style = com.haooz.nexioui.theme.NexioTheme.textStyles.footnote2, color = scheme.error) }
                Spacer(Modifier.height(4.dp))
                FlatTextButton(text = "取消", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    // 官方验证页兜底（非短信/答题类型）
    verifyUrl?.let { url ->
        ExpressWebSheet(
            initialUrl = url,
            title = "拼多多 · 安全验证",
            mobileChromeMask = true,
            onClose = { verifyUrl = null },
            onPageUrl = { pageUrl ->
                if (pageUrl.contains("pinduoduo.com") && !pageUrl.contains("verification")) {
                    val raw = android.webkit.CookieManager.getInstance()
                        .getCookie("https://mobile.yangkeduo.com/").orEmpty()
                    val cookies = raw.split("; ").mapNotNull { pair ->
                        val i = pair.indexOf('=')
                        if (i > 0) pair.substring(0, i) to pair.substring(i + 1) else null
                    }.toMap()
                    val cred = ctrl.session.adapter(Platform.PDD)?.let {
                        runCatching {
                            it.detectLoginSuccess(
                                com.haooz.chedule.express.platform.api.CapturedRequest("", "GET", emptyMap()),
                                cookies,
                            )
                        }.getOrNull()
                    }
                    if (cred != null) {
                        verifyUrl = null
                        done(cred)
                    }
                }
            },
        )
    }
}

/** 二次验证分派：1/2/3 短信、101 知识题、其余转官方页。 */
private suspend fun handleVerify(
    ctrl: ExpressController,
    vat: String,
    ticket: String,
    secretKey: String,
    scope: kotlinx.coroutines.CoroutineScope,
    onSms: () -> Unit,
    onQuiz: (PddQrClient.QuizQuestion) -> Unit,
    onWeb: (String) -> Unit,
    onOk: (com.haooz.chedule.express.platform.model.Credential) -> Unit,
    onSalt: (String) -> Unit,
) {
    var type = -1
    var salt = ""
    try {
        val pre = ctrl.pddQr.vcPreCk(vat)
        salt = pre.salt
        onSalt(salt)
        type = ctrl.pddQr.obtainCaptcha(vat, salt)
    } catch (_: Exception) {
        // 失败一律走 WebView 兜底
    }
    if (type in 1..3) {
        onSms()
        return
    }
    // 知识验证（101）或其他：先试拉题
    val quiz = runCatching { ctrl.pddQr.challengeCaptcha(vat, salt) }.getOrNull()
    if (quiz != null) {
        onQuiz(quiz)
        return
    }
    // 兜底：官方验证页
    onWeb(pddVerifyPageUrl(vat, secretKey, ticket))
}

/** 官方二次验证页 URL（参数必须 URL 编码，ticket 含特殊字符时否则收尾失败）。 */
private fun pddVerifyPageUrl(vat: String, secretKey: String, ticket: String): String {
    fun q(v: String) = java.net.URLEncoder.encode(v, "UTF-8")
    return "https://mobile.yangkeduo.com/psnl_verification.html" +
        "?VerifyAuthToken=${q(vat)}&secret_key=${q(secretKey)}" +
        "&ticket=${q(ticket)}&from=qr_code_login"
}

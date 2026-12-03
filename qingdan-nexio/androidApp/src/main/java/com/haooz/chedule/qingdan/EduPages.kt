package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.data.platform.showToast
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.AppRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 教务服务页面组（v0.6.2 改版）：
 * - [EduHubPage] 教务入口：模块注册表 + 会话管理入口；
 * - [EduAccountPage] 教务会话：退出登录、清理 v0.6.0 遗留的本机凭据；
 * - 成绩查询 / 考试信息 都不再自绘，统一走 [EduWebCenterPage] 的「自带导入网页
 *   外壳 + 页面内同源取数」（见 EduWebCenter.kt）。v0.6.0 那套自绘成绩页、
 *   OkHttp 查询通道与自动登录状态机已整体移除——它们在真实 WebVPN 上跑不通。
 */

// ── 模块注册表（hub 扩展位：新增模块 = 加一行 + 一个路由）──

private data class EduModule(
    val title: String,
    val desc: String,
    val available: Boolean,
)

private val EDU_MODULES = listOf(
    EduModule("成绩查询", "按学期查看成绩、学分与绩点", true),
    EduModule("考试信息", "考试安排与考场", true),
    EduModule("空闲教室", "空闲教室查询（即将推出）", false),
    EduModule("体测成绩", "体质测试成绩（即将推出）", false),
    EduModule("学业分析", "毕业学分进度、缺口预测", true),
    EduModule("教务实验室", "抓取页面结构，用于分析教务全部功能", true),
)

// ──────────────────────────────── Hub ────────────────────────────────

@Composable
fun EduHubPage(
    onBack: () -> Unit,
    onOpenGrades: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenLab: () -> Unit,
    onOpenAcademic: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var autoLogging by remember { mutableStateOf(false) }

    // 进教务 hub 时先探一次会话：过期且开了自动登录就跑一遍隐藏网页登录，
    // 成功后 Cookie 已在全局 CookieManager 里，下面各页面直接可用。
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!EduCredentials.autoLoginEnabled(context)) return@LaunchedEffect
        if (EduCredentials.studentId(context).isNullOrBlank()) return@LaunchedEffect
        val probe = kotlinx.coroutines.withContext(Dispatchers.IO) { EduSession.probe(context) }
        if (probe is EduProbeResult.Valid) return@LaunchedEffect
        autoLogging = true
        val result = EduAutoLogin.login(context)
        autoLogging = false
        showToast(
            when (result) {
                is EduAutoLogin.Result.Success -> "教务会话已自动登录"
                is EduAutoLogin.Result.Failed -> "自动登录没走通，请在网页里手动登录"
            },
        )
    }

    DocumentPageScaffold(title = "教务服务", onBack = onBack) { scrollBehavior, _ ->
        QingdanWidthLimited {
            LazyColumn(
                Modifier.qingdanDocScroll(scrollBehavior),
                contentPadding = qingdanDocPadding(hasSmallTitle = true),
            ) {
                item {
                    SmallTitle("临沂大学 · 正方教务")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                if (autoLogging) "正在自动登录…" else "登录在教务网页里完成",
                                color = scheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (EduCredentials.autoLoginEnabled(context)) {
                                    "已开启自动登录：进教务页时用本机保存的账号自动走一遍网页登录；" +
                                        "失败或遇到验证码会退回让你自己点。"
                                } else {
                                    "登录在教务网页里完成，可选手动或自动（在「会话」里开）；" +
                                        "登录一次后，成绩与考试信息可直接读取。"
                                },
                                color = scheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                        ArrowPreference(
                            title = "手动登录",
                            summary = "打开教务网页，自己走一遍 CAS 登录",
                            onClick = onOpenLogin,
                        )
                        ArrowPreference(
                            title = "会话管理",
                            summary = "退出登录 / 清理旧的已保存账号",
                            onClick = onOpenAccount,
                        )
                    }
                }
                item {
                    SmallTitle("教务功能")
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EDU_MODULES.chunked(2).forEach { rowModules ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                rowModules.forEach { module ->
                                    EduModuleCard(
                                        module = module,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            when (module.title) {
                                                "成绩查询" -> onOpenGrades()
                                                "考试信息" -> onOpenExams()
                                                "学业分析" -> onOpenAcademic()
                                                "教务实验室" -> onOpenLab()
                                            }
                                        },
                                    )
                                }
                                if (rowModules.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EduModuleCard(
    module: EduModule,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceContainerHigh)
            .then(if (module.available) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Column {
            Text(
                module.title,
                color = if (module.available) scheme.onSurface else scheme.onSurfaceVariant,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(4.dp))
            Text(module.desc, color = scheme.onSurfaceVariant, fontSize = 12.sp)
            if (!module.available) {
                Spacer(Modifier.height(6.dp))
                Text("即将推出", color = scheme.primary, fontSize = 11.sp)
            }
        }
    }
}

// ──────────────────────────────── 会话管理页 ────────────────────────────────

@Composable
fun EduAccountPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scheme = NexioTheme.colorScheme
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    val hasLegacy = EduCredentials.hasCredentials(context)
    var studentId by remember { mutableStateOf(EduCredentials.studentId(context).orEmpty()) }
    var password by remember { mutableStateOf(EduCredentials.zhengfangPassword(context).orEmpty()) }
    var autoLogin by remember { mutableStateOf(EduCredentials.autoLoginEnabled(context)) }
    var loggingIn by remember { mutableStateOf(false) }
    var loginStatus by remember { mutableStateOf<String?>(null) }

    DocumentPageScaffold(title = "教务会话", onBack = onBack) { scrollBehavior, _ ->
        QingdanWidthLimited {
            LazyColumn(
                Modifier.qingdanDocScroll(scrollBehavior),
                contentPadding = qingdanDocPadding(hasSmallTitle = true),
            ) {
                item {
                    SmallTitle("登录方式")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "自动登录",
                                        color = scheme.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        if (autoLogin) "打开教务页时自动用保存的账号登录"
                                        else "每次自己手动登录（会话由教务网页维护）",
                                        color = scheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                                com.haooz.nexioui.switch.Switch(
                                    checked = autoLogin,
                                    onCheckedChange = { on ->
                                        if (on && (studentId.isBlank() || password.isBlank())) {
                                            showToast("先填好学号与密码再打开自动登录")
                                        } else {
                                            autoLogin = on
                                            EduCredentials.setAutoLoginEnabled(context, on)
                                            if (on && studentId.isNotBlank() && password.isNotBlank()) {
                                                EduCredentials.save(context, studentId, password, password)
                                            }
                                        }
                                    },
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            EduField(
                                label = "学号",
                                value = studentId,
                                onValueChange = { studentId = it },
                                password = false,
                            )
                            Spacer(Modifier.height(10.dp))
                            EduField(
                                label = "教务密码",
                                value = password,
                                onValueChange = { password = it },
                                password = true,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            if (studentId.isBlank() || password.isBlank()) {
                                                showToast("学号与密码都要填")
                                                return@clickable
                                            }
                                            EduCredentials.save(context, studentId, password, password)
                                            showToast("已保存到本机（Keystore 加密，不进备份）")
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text("保存账号", color = scheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                                Spacer(Modifier.weight(1f))
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(enabled = !loggingIn) {
                                            if (studentId.isBlank() || password.isBlank()) {
                                                showToast("先保存学号与密码")
                                                return@clickable
                                            }
                                            EduCredentials.save(context, studentId, password, password)
                                            scope.launch {
                                                loggingIn = true
                                                loginStatus = "正在自动登录…"
                                                val r = EduAutoLogin.login(context)
                                                loggingIn = false
                                                val text = when (r) {
                                                    is EduAutoLogin.Result.Success -> "自动登录成功"
                                                    is EduAutoLogin.Result.Failed -> "没成功：" + r.reason
                                                }
                                                loginStatus = text
                                                showToast(text)
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        if (loggingIn) "登录中…" else "立即自动登录",
                                        color = if (loggingIn) scheme.onSurfaceVariant else scheme.primary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            if (loginStatus != null) {
                                Spacer(Modifier.height(8.dp))
                                Text(loginStatus ?: "", color = scheme.onSurfaceVariant, fontSize = 11.5.sp)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "密码用 Android Keystore 的 AES-GCM 加密后只存在本机，不进备份包；" +
                                    "自动登录是用隐藏网页走一遍你手动点过的流程，遇到验证码会退回让你自己登。",
                                color = scheme.onSurfaceVariantActions,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
                item {
                    SmallTitle("会话")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp),
                    ) {
                        ArrowPreference(
                            title = "退出教务登录",
                            summary = "清除当前会话（与课表导入共用会话，会一并退出）",
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    EduSession.clearSessionCookies()
                                }
                                showToast("已退出教务登录")
                            },
                        )
                        if (hasLegacy) {
                            ArrowPreference(
                                title = "清理旧的已保存账号",
                                summary = "删除 v0.6.0 留在本机的学号与密码（本版不再需要）",
                                onClick = { confirmClear = true },
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        Dialog(onDismissRequest = { confirmClear = false }) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        "清除旧的已保存账号？",
                        color = scheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "将删除 v0.6.0 加密保存在本机的学号与密码；之后仍可用网页登录，不影响使用。",
                        color = scheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            "取消",
                            color = scheme.primary,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .clickable { confirmClear = false }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                        Text(
                            "清除",
                            color = scheme.error,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clickable {
                                    confirmClear = false
                                    EduCredentials.clearAll(context)
                                    EduGradeCache.clear(context)
                                    showToast("旧的已保存账号已清除")
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

// ──────────────────────────────── 路由 ────────────────────────────────

@Composable
fun QingdanEduRoute(router: AppRouter) {
    EduHubPage(
        onBack = { router.popBack() },
        onOpenGrades = { router.navigate(AppRoute.QingdanEduGrades) },
        onOpenExams = { router.navigate(AppRoute.QingdanEduExams) },
        onOpenAccount = { router.navigate(AppRoute.QingdanEduAccount) },
        onOpenLab = { router.navigate(AppRoute.QingdanEduLab) },
        onOpenAcademic = { router.navigate(AppRoute.QingdanEduAcademic) },
        onOpenLogin = { router.navigate(AppRoute.QingdanEduLogin) },
    )
}

@Composable
fun QingdanEduGradesRoute(router: AppRouter) {
    EduWebCenterPage(module = EduWebModule.GRADES, onBack = { router.popBack() })
}

@Composable
fun QingdanEduExamsRoute(router: AppRouter) {
    EduWebCenterPage(module = EduWebModule.EXAMS, onBack = { router.popBack() })
}

@Composable
fun QingdanEduLoginRoute(router: AppRouter) {
    EduLoginPage(onBack = { router.popBack() })
}

@Composable
fun QingdanEduAcademicRoute(router: AppRouter) {
    EduAcademicPage(onBack = { router.popBack() })
}

@Composable
fun QingdanEduLabRoute(router: AppRouter) {
    EduLabPage(onBack = { router.popBack() })
}

@Composable
fun QingdanEduAccountRoute(router: AppRouter) {
    EduAccountPage(onBack = { router.popBack() })
}

@Composable
private fun EduField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    password: Boolean,
) {
    val scheme = NexioTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(fontSize = 15.sp, color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.surfaceContainerHigh.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
            ) {
                if (value.isEmpty()) {
                    Text(label, color = scheme.onSurfaceVariantSummary, fontSize = 14.sp)
                }
                inner()
            }
        },
    )
}

/**
 * 手动登录页（v0.6.8）：把教务网页原样放进来，用户在网页里自己走一遍
 * 服务协议 → CAS → 统一身份认证 → 教学管理信息服务平台。
 *
 * 与「自动登录」共用同一个 CookieManager，登录完点「我已登录」再探一次会话，
 * 通过就退回教务服务页——成绩、考试、学业分析随即都能读。
 */
@Composable
fun EduLoginPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    val backdrop = com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop()

    com.haooz.chedule.ui.activities.eduimport.WebViewScreen(
        schoolName = "教务登录",
        resourceFolder = "",
        adapterId = "",
        importUrl = EduSession.GRADES_PAGE_URL,
        assetJsPath = null,
        initialDesktopMode = true,
        webContentBackdrop = backdrop,
        onBack = onBack,
        onImportComplete = {},
        dockTitle = if (checking) "正在检查会话…" else "教务登录",
        dockSubtitle = "在这页里用学号密码登录；登录成功后点「我已登录」回教务服务",
        primaryActionText = if (checking) "检查中…" else "我已登录",
        primaryActionEnabled = !checking,
        onPrimaryAction = {
            if (!checking) {
                checking = true
                scope.launch {
                    val probe = kotlinx.coroutines.withContext(Dispatchers.IO) { EduSession.probe(context) }
                    checking = false
                    when (probe) {
                        is EduProbeResult.Valid -> {
                            showToast("会话可用，回教务服务看看")
                            onBack()
                        }
                        is EduProbeResult.Expired -> showToast("还没登录成功，按网页里的按钮再走一遍", true)
                        is EduProbeResult.NetworkFailure -> showToast("网络不通：" + probe.message, true)
                    }
                }
            }
        },
        webHostFactory = { config, events ->
            com.haooz.chedule.ui.web.rememberAndroidWebHost(config, events)
        },
    )
}

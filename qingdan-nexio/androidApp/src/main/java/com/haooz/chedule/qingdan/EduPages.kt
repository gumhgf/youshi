package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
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
) {
    val scheme = NexioTheme.colorScheme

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
                                "网页内手动登录",
                                color = scheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "登录在教务网页里完成，账号密码不经过本 App、也不保存在本机；" +
                                    "登录一次后，成绩与考试信息可直接读取。",
                                color = scheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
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
                            Text(
                                "在教务网页里用学号密码自己登录",
                                color = scheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "本版取消了自动登录：登录页、会话与 Cookie 都由教务系统自己的网页维护，" +
                                    "App 不接触也不保存你的密码。",
                                color = scheme.onSurfaceVariant,
                                fontSize = 12.sp,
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
fun QingdanEduLabRoute(router: AppRouter) {
    EduLabPage(onBack = { router.popBack() })
}

@Composable
fun QingdanEduAccountRoute(router: AppRouter) {
    EduAccountPage(onBack = { router.popBack() })
}

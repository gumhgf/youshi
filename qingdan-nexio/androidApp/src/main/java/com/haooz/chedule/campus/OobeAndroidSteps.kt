// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.qingdan.EduProbeResult
import com.haooz.chedule.qingdan.EduSession
import com.haooz.chedule.shower.ShowerStore
import com.haooz.chedule.ui.activities.oobe.LocalOobeHostSlots
import com.haooz.chedule.ui.activities.oobe.OobeBookmark
import com.haooz.chedule.ui.activities.oobe.OobeHostSlots
import com.haooz.chedule.ui.activities.oobe.OnboardingFlow
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.LocalAppRouter
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android 侧向初始化向导注入的两个平台步骤（教务登录 / 生活服务）。
 *
 * 向导骨架在 `:ui-shared`，无法引用 `:androidApp` 的 `EduSession` / `ShowerStore`，
 * 因此通过 [OobeHostSlots] 注入：教务步内嵌既有教务网页登录（复用 [AppRoute.QingdanEduLogin]
 * 的 WebView 外壳与 `EduSession.probe` 会话探测），生活步复用 `ShowerStore` 做状态回显。
 * 两步都按「同步中 / 成功 / 失败」三态呈现，失败给「重试」与「稍后」。
 */
val AndroidOobeHostSlots: OobeHostSlots = OobeHostSlots(
    eduLoginStep = { onLoggedIn, onSkip -> OobeEduLoginStepContent(onLoggedIn, onSkip) },
    lifeStep = { onBoundCount, _ -> OobeLifeStepContent(onBoundCount) },
)

/**
 * 设置页「重新运行初始化向导」入口：清断点（回到第 1 步）后渲染同一份 OOBE 复跑。
 *
 * 与冷启动共用同一套向导骨架；平台步骤由 [AndroidOobeHostSlots] 注入。
 */
@Composable
fun AndroidOobeWizard(onDone: () -> Unit) {
    // 必须在 OnboardingFlow 读取断点之前重置：remember 的初始化先于子组合执行
    remember { OobeBookmark.reset() }
    CompositionLocalProvider(LocalOobeHostSlots provides AndroidOobeHostSlots) {
        OnboardingFlow(onFinish = onDone)
    }
}

/** 步骤内容内的同步三态。 */
private enum class OobeSyncState { Checking, Success, Failure }

/**
 * 教务登录步：三态卡 + 内嵌网页登录入口。
 *
 * 打开登录走既有 [AppRoute.QingdanEduLogin]（`EduLoginPage` + WebView 外壳），
 * 返回后点「重新检测」用 `EduSession.probe` 复核会话；通过即放行「继续」。
 */
@Composable
private fun OobeEduLoginStepContent(
    onLoggedIn: () -> Unit,
    onSkip: () -> Unit,
) {
    val context = LocalContext.current
    val router = LocalAppRouter.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(OobeSyncState.Checking) }
    var message by remember { mutableStateOf("正在检测教务会话…") }

    fun probe() {
        scope.launch {
            phase = OobeSyncState.Checking
            message = "正在检测教务会话…"
            val result = withContext(Dispatchers.IO) {
                runCatching { EduSession.probe(context) }
                    .getOrElse { EduProbeResult.NetworkFailure(it.message ?: "网络异常") }
            }
            when (result) {
                is EduProbeResult.Valid -> {
                    phase = OobeSyncState.Success
                    message = "教务会话可用"
                    onLoggedIn()
                }
                is EduProbeResult.Expired -> {
                    phase = OobeSyncState.Failure
                    message = "尚未登录成功，请在网页里按提示完成登录"
                }
                is EduProbeResult.NetworkFailure -> {
                    phase = OobeSyncState.Failure
                    message = "网络不通：" + result.message
                }
            }
        }
    }

    LaunchedEffect(Unit) { probe() }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            OobeSyncRow(phase = phase, message = message)
            ArrowPreference(
                title = "打开教务网页登录",
                summary = "在网页里用学号密码完成登录",
                onClick = { router.navigate(AppRoute.QingdanEduLogin) },
            )
            ArrowPreference(
                title = "重新检测会话",
                summary = "登录完成后点这里复核",
                onClick = { probe() },
            )
            if (phase == OobeSyncState.Failure) {
                ArrowPreference(
                    title = "稍后（跳过教务）",
                    summary = "稍后可在「校园 → 教务」登录",
                    onClick = onSkip,
                )
            }
        }
    }
}

/**
 * 生活服务步（洗澡）：三态卡 + 绑定入口 + 状态回显。
 *
 * 电费/空调电费占位由向导骨架统一渲染（跨平台），这里只负责洗澡账号。
 */
@Composable
private fun OobeLifeStepContent(onBoundCount: (Int) -> Unit) {
    val context = LocalContext.current
    val router = LocalAppRouter.current
    val store = remember { ShowerStore(context) }
    var phase by remember { mutableStateOf(OobeSyncState.Checking) }
    var message by remember { mutableStateOf("正在读取洗澡账号…") }

    fun refresh() {
        phase = OobeSyncState.Checking
        message = "正在读取洗澡账号…"
        runCatching {
            val authed = store.auth() != null
            val count = if (authed) store.devices().size else 0
            onBoundCount(if (authed) count else 0)
            phase = OobeSyncState.Success
            message = when {
                !authed -> "未登录，可前往洗澡页登录并绑定"
                count > 0 -> "已登录，已绑定 $count 台设备"
                else -> "已登录，尚未绑定设备"
            }
        }.onFailure {
            phase = OobeSyncState.Failure
            message = it.message ?: "读取洗澡账号失败"
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            OobeSyncRow(phase = phase, message = message)
            ArrowPreference(
                title = "绑定 / 管理洗澡账号",
                summary = "登录趣智校园后绑定热水表",
                onClick = { router.navigate(AppRoute.QingdanShower) },
            )
            ArrowPreference(
                title = "刷新状态",
                summary = "绑定完成后点这里刷新",
                onClick = { refresh() },
            )
        }
    }
}

/** 三态行：左侧圆点 + 状态文案。 */
@Composable
private fun OobeSyncRow(phase: OobeSyncState, message: String) {
    val dot = when (phase) {
        OobeSyncState.Checking -> Color(0xFFB0B7C3)
        OobeSyncState.Success -> Color(0xFF2E7D32)
        OobeSyncState.Failure -> Color(0xFFC62828)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = when (phase) {
                    OobeSyncState.Checking -> "同步中"
                    OobeSyncState.Success -> "同步成功"
                    OobeSyncState.Failure -> "同步失败"
                },
                fontSize = 15.sp,
                color = Color(0xFF000000),
            )
            Spacer(Modifier.height(2.dp))
            Text(text = message, fontSize = 12.sp, color = Color(0x66000000))
        }
    }
}

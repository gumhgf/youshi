// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.R
import com.haooz.chedule.profile.UserAvatar
import com.haooz.chedule.ui.components.CampusRegistry
import com.haooz.chedule.ui.components.PowerCardPrefs
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.LocalAppRouter
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.LocalNexioMotionScale
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberCanvasBackdrop
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CampusScreen(
    hostBackdrop: GlassBackdrop,
    /** 宿主下发的录制修饰符，套内容区（顶栏在层外，见下方说明）。 */
    contentRecordModifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    val router = LocalAppRouter.current
    var lifeSelected by rememberSaveable { mutableStateOf(false) }
    val state = rememberCampusDashboardState(visible = visible && !router.hasOverlay, lifeVisible = lifeSelected)
    val snapshot = state.snapshot
    val scheme = NexioTheme.colorScheme
    val minimal = LocalNexioMinimalStyle.current
    val motion = LocalNexioMotionScale.current
    var showUpcoming by rememberSaveable { mutableStateOf(false) }
    val section = if (lifeSelected) CampusRegistry.SECTION_LIFE else CampusRegistry.SECTION_STUDY
    val modules = CampusRegistry.ofSection(section)
    val open: (AppRoute) -> Unit = router::navigate
    val quickStart = rememberCampusShowerQuickStart(
        onManage = { open(AppRoute.QingdanShower) },
        onFinished = { state.reload() },
    )

    // 分段控件在录制内容内：采宿主组合层（含本页录制层）会自引用成环
    // （0.7.3-hotfix3 闪退根源），改采纯色 canvas；顶栏在录制层外照常采宿主层。
    val segmentBackdrop = rememberCanvasBackdrop { drawRect(scheme.surface) }
    Box(Modifier.fillMaxSize().background(scheme.surface), contentAlignment = Alignment.TopCenter) {
        // 内容录制层：录真实内容给宿主底栏/顶栏玻璃做模糊，与今日/清单页同口径，
        // dock 才是半透明磨砂（此前只录纯底色，dock 采到整块实色、看起来不透明）。
        // 成环前提已拆除：内容内唯一采宿主层的分段控件已改 canvas，卡片不采样；
        // 顶栏在录制层外。background 排在录制修饰符之后才进录制层。
        Box(
            Modifier.fillMaxSize().then(contentRecordModifier).background(scheme.surface),
            contentAlignment = Alignment.TopCenter,
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(top = 52.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Spacer(Modifier.height(2.dp))
            Text(
                LocalDate.now().format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)),
                fontSize = 12.sp, color = scheme.onSurfaceVariant,
            )
            SegmentedControl(
                options = listOf("学习", "生活"),
                selectedIndex = if (lifeSelected) 1 else 0,
                onSelect = { lifeSelected = it == 1 },
                backdrop = segmentBackdrop,
            )
            if (state.loadFailed) {
                CampusNotice("本地概览未能读取，已保留上次内容", "重试") { state.reload() }
            }
            AnimatedContent(
                targetState = lifeSelected,
                transitionSpec = {
                    fadeIn(tween((160 * motion).toInt().coerceAtLeast(0))) togetherWith
                        fadeOut(tween((100 * motion).toInt().coerceAtLeast(0)))
                },
                label = "campus-section",
            ) { life ->
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    if (!life) {
                        CampusSectionHeading(title = "学业概览", subtitle = "成绩与修读进度")
                    }
                    if (life) {
                        CampusShowerCard(state, onOpen = { open(AppRoute.QingdanShower) }, onStart = quickStart)
                        val powerServices = buildList {
                            if (snapshot.powerMode != PowerCardPrefs.MODE_AC && snapshot.powerMode != PowerCardPrefs.MODE_NONE) {
                                add(CampusService.Dorm)
                            }
                            if (snapshot.powerMode != PowerCardPrefs.MODE_DORM && snapshot.powerMode != PowerCardPrefs.MODE_NONE) {
                                add(CampusService.Ac)
                            }
                        }
                        CampusAdaptiveGrid(powerServices, minCellWidth = 300.dp) { service ->
                            CampusPowerCard(
                                state = state,
                                service = service,
                                onOpen = { open(if (service == CampusService.Dorm) AppRoute.DormPower else AppRoute.AcPower) },
                            )
                        }
                    } else {
                        CampusAcademicCard(snapshot, state.loading, open)
                    }
                    CampusSectionHeading(
                        title = if (life) "生活服务" else "学习服务",
                        subtitle = "全部可用服务",
                    )
                    val available = CampusRegistry.ofSection(if (life) CampusRegistry.SECTION_LIFE else CampusRegistry.SECTION_STUDY)
                        .filter { it.available }
                    CampusAdaptiveGrid(available, minCellWidth = 148.dp) { module ->
                        CampusServiceTile(module, open)
                    }
                }
            }
            val upcoming = modules.filterNot { it.available }
            if (upcoming.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CampusTextAction(
                        text = if (showUpcoming) "收起服务预告" else "服务预告 · ${upcoming.size} 项筹备中",
                        onClick = { showUpcoming = !showUpcoming },
                    )
                    AnimatedVisibility(visible = showUpcoming) {
                        Text(
                            upcoming.joinToString("  /  ") { it.title } + "\n尚未开放，不影响现有服务使用。",
                            fontSize = 12.sp,
                            lineHeight = 22.sp,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                "数据来自各服务平台 · 以实际查询结果为准",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 120.dp),
            )
        }
        }
        ProgressiveBlurTopBar(backdrop = hostBackdrop, modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
            CollapsibleTopAppBar(
                title = "临沂大学",
                showLargeTitle = false,
                showSmallTitle = true,
                startAction = { _, _ ->
                    Image(
                        painter = painterResource(if (minimal) R.drawable.lyu_emblem_line else R.drawable.lyu_emblem_color),
                        contentDescription = "临沂大学校徽",
                        modifier = Modifier.size(36.dp),
                    )
                },
                endAction = { _, _ ->
                    Box(Modifier.size(44.dp).clickable { open(AppRoute.QingdanMine) }, contentAlignment = Alignment.Center) {
                        UserAvatar(size = 36.dp)
                    }
                },
            )
        }
    }
}

// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.qingdan.EduCredentials
import com.haooz.chedule.qingdan.EduGradeRepo
import com.haooz.chedule.shower.ShowerStore
import com.haooz.chedule.ui.components.CampusModuleCard
import com.haooz.chedule.ui.components.CampusStatusCard
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.LocalAppRouter
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import kotlinx.coroutines.delay

/**
 * 校园页（0.7.0 定稿形态）。
 *
 * 结构自上而下：
 * 1) 身份头：文字印章式校名 + 英文小字（不使用校徽素材）；
 * 2) 学习 / 生活 胶囊分段（选中块滑动过渡由 [SegmentedControl] 自带）；
 * 3) 英雄卡组：每段一组，支持左右滑 + 圆点指示；自动轮播读
 *    `app_preferences / campus_hero_autoplay`（默认关）。**只注册有真实数据的卡**：
 *    学习段只有教务状态卡、生活段只有洗澡卡；考试卡与电费双卡留注册位（注释占位），
 *    等数据现成 / P1-P2 再挂，不硬造。
 * 4) 模块瓷砖网格：大图标块 + 名称 + 用途副标题 + 角标。
 *
 * 数据一律取现有真实状态，取不到就不显示该字段（不编造）。
 * 风格：页面不判风格，全部由组件内部处理。
 */
@Composable
fun CampusScreen(
    @Suppress("UNUSED_PARAMETER") hostBackdrop: GlassBackdrop,
    contentRecordModifier: Modifier = Modifier,
) {
    val router = LocalAppRouter.current
    val context = LocalContext.current
    val scheme = NexioTheme.colorScheme

    var section by remember { mutableIntStateOf(0) }

    // ── 真实状态（只读；取不到给降级文案或不显示）───────────────────────────
    val eduLoggedIn = remember {
        runCatching { EduCredentials.studentId(context) }.getOrNull().orEmpty().isNotBlank()
    }
    val eduLastSyncAt = remember {
        runCatching { EduGradeRepo.snapshots(context) }
            .getOrDefault(emptyList()).firstOrNull()?.fetchedAt ?: 0L
    }
    val showerState = remember {
        val store = ShowerStore(context)
        val auth = runCatching { store.auth() }.getOrNull()
        if (auth == null) {
            "未登录" to "登录后可查余额与用水"
        } else {
            val n = runCatching { store.devices().size }.getOrDefault(0)
            val using = runCatching { store.bleSession() != null || store.pending() }.getOrDefault(false)
            val status = when {
                using -> "用水进行中 · 待结算"
                n > 0 -> "已绑定 $n 台水表"
                else -> "已登录 · 未绑定水表"
            }
            status to "余额 · 进页面查询"
        }
    }
    val autoplay = remember { AppStorage.store("app_preferences").getBoolean("campus_hero_autoplay", false) }

    // 英雄卡组：本期每段 1 张（真实数据）；注册位留在注释里，不做假卡。
    val heroCount = 1
    val pagerState = rememberPagerState(pageCount = { heroCount })
    LaunchedEffect(autoplay, section, heroCount) {
        if (autoplay && heroCount > 1) {
            while (true) {
                delay(4000)
                pagerState.animateScrollToPage((pagerState.currentPage + 1) % heroCount)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(contentRecordModifier)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(14.dp))

            // ── 身份头（文字印章式，不用校徽）──────────────────────────────
            Text(
                text = "临沂大学",
                color = scheme.onSurface,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "LINYI UNIVERSITY",
                color = scheme.onSurfaceVariant,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(14.dp))

            // ── 分段 ──────────────────────────────────────────────────
            SegmentedControl(
                options = listOf("学习", "生活"),
                selectedIndex = section,
                onSelect = { section = it },
                backdrop = hostBackdrop,
            )
            Spacer(Modifier.height(12.dp))

            // ── 英雄卡组 ───────────────────────────────────────────────
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
                // 注册位：学习段 [0]=教务状态卡；考试卡待考试数据现成后追加为第 2 卡。
                // 生活段 [0]=洗澡卡；宿舍电费 / 空调电费双卡待 P1/P2 追加。
                when (section) {
                    0 -> CampusStatusCard(
                        icon = MinimalIcons.Campus,
                        title = "教务服务",
                        status = if (eduLoggedIn) "已登录" else "未登录",
                        detail = if (eduLastSyncAt > 0) {
                            "上次同步 " + formatSyncTime(eduLastSyncAt)
                        } else {
                            "尚无同步记录"
                        },
                        onClick = { router.navigate(AppRoute.QingdanEdu) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    else -> CampusStatusCard(
                        icon = MinimalIcons.Water,
                        title = "洗澡",
                        status = showerState.first,
                        detail = showerState.second,
                        onClick = { router.navigate(AppRoute.QingdanShower) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            AnimatedVisibility(visible = heroCount > 1, enter = fadeIn(), exit = fadeOut()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    repeat(heroCount) { i ->
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i == pagerState.currentPage) scheme.primary
                                    else scheme.outline.copy(alpha = 0.5f)
                                ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // ── 瓷砖网格 ───────────────────────────────────────────────
            SmallTitle(if (section == 0) "学习" else "生活")
            if (section == 0) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        CampusModuleCard(
                            icon = MinimalIcons.Grades,
                            title = "成绩查询",
                            subtitle = "成绩、学分与绩点",
                            onClick = { router.navigate(AppRoute.QingdanEduGrades) },
                            modifier = Modifier.weight(1f),
                        )
                        CampusModuleCard(
                            icon = MinimalIcons.Exam,
                            title = "考试信息",
                            subtitle = "考试安排与考场",
                            onClick = { router.navigate(AppRoute.QingdanEduExams) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        CampusModuleCard(
                            icon = MinimalIcons.Grades,
                            title = "学业分析",
                            subtitle = "毕业学分与缺口",
                            onClick = { router.navigate(AppRoute.QingdanEduAcademic) },
                            modifier = Modifier.weight(1f),
                        )
                        CampusModuleCard(
                            icon = MinimalIcons.Today,
                            title = "空闲教室",
                            subtitle = "查找空教室",
                            badge = "即将推出",
                            enabled = false,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        CampusModuleCard(
                            icon = MinimalIcons.Exam,
                            title = "体测成绩",
                            subtitle = "体测成绩记录",
                            badge = "即将推出",
                            enabled = false,
                            modifier = Modifier.weight(1f),
                        )
                        CampusModuleCard(
                            icon = MinimalIcons.Add,
                            title = "抢课",
                            subtitle = "选课与抢课",
                            badge = "即将推出",
                            enabled = false,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        CampusModuleCard(
                            icon = MinimalIcons.Water,
                            title = "洗澡",
                            subtitle = "余额与用水",
                            onClick = { router.navigate(AppRoute.QingdanShower) },
                            modifier = Modifier.weight(1f),
                        )
                        CampusModuleCard(
                            icon = MinimalIcons.Customize,
                            title = "宿舍电费",
                            subtitle = "余额与用量",
                            badge = "即将推出",
                            enabled = false,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        CampusModuleCard(
                            icon = MinimalIcons.Customize,
                            title = "空调电费",
                            subtitle = "余额与用量",
                            badge = "即将推出",
                            enabled = false,
                            modifier = Modifier.weight(1f),
                        )
                        CampusModuleCard(
                            icon = MinimalIcons.MoveToList,
                            title = "快递",
                            subtitle = "驿站代取与物流",
                            badge = "即将推出",
                            enabled = false,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        CampusModuleCard(
                            icon = MinimalIcons.Tasks,
                            title = "图书馆座位",
                            subtitle = "座位预约",
                            badge = "即将推出",
                            enabled = false,
                            modifier = Modifier.weight(1f),
                        )
                        CampusModuleCard(
                            icon = MinimalIcons.More,
                            title = "洗衣",
                            subtitle = "洗衣机状态",
                            badge = "即将推出",
                            enabled = false,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(96.dp))
        }
    }
}

/** 快照时间：与「我的」页同口径（MM-dd HH:mm）。 */
private fun formatSyncTime(at: Long): String =
    java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
        .format(java.util.Date(at))
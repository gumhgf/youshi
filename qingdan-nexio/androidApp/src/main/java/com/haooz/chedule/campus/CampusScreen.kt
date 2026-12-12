// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.haooz.chedule.campus.power.DormPowerRepository
import com.haooz.chedule.campus.power.AcPowerApi
import com.haooz.chedule.campus.power.AcGranularity
import com.haooz.chedule.campus.power.AcPowerStore
import com.haooz.chedule.campus.power.DormPowerStore
import com.haooz.chedule.ui.components.PowerCache
import com.haooz.chedule.ui.components.PowerCardPrefs
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.qingdan.EduAcademic
import com.haooz.chedule.profile.UserAvatar
import com.haooz.chedule.profile.UserProfile
import com.haooz.chedule.qingdan.EduCredentials
import com.haooz.chedule.qingdan.EduGradeRepo
import com.haooz.chedule.shower.ShowerApi
import com.haooz.chedule.shower.ShowerBalance
import com.haooz.chedule.shower.ShowerStore
import com.haooz.chedule.ui.components.CampusModuleCard
import com.haooz.chedule.ui.components.CampusStatusCard
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.LocalAppRouter
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.LocalNexioMotionScale
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 校园页（0.7.1）。
 *
 * 结构：身份头 → 学习/生活分段（内容淡入+定向横移+0.985 落定，200ms，走动效 token）
 * → 英雄卡组（教务卡主数字=GPA，洗澡卡主数字=账户余额）→ 模块瓷砖（错峰入场收敛）。
 *
 * 数据口径（全部真实，取不到就降级文案）：
 * - GPA 取 [EduAcademic.loadCached] 的 `summary.gpa`，与「学业分析」页同一份落盘数据、同一
 *   `toString()` 口径，逐字一致；没有缓存时明确提示「点刷新同步学业数据」，不留空。
 * - 洗澡余额取 [ShowerApi.balance]（进页面拉一次，失败降级）；水表状态取 [ShowerStore]。
 */
@Composable
fun CampusScreen(
    @Suppress("UNUSED_PARAMETER") hostBackdrop: GlassBackdrop,
    contentRecordModifier: Modifier = Modifier,
) {
    val router = LocalAppRouter.current
    val context = LocalContext.current
    val scheme = NexioTheme.colorScheme
    val motion = LocalNexioMotionScale.current

    var section by remember { mutableIntStateOf(0) }

    // 首次使用处加载用户资料（昵称 + 头像）。
    LaunchedEffect(Unit) { UserProfile.load(context) }

    // ── 教务：登录态 / 上次同步 / GPA ──────────────────────────────────────
    val eduLoggedIn = remember {
        runCatching { EduCredentials.studentId(context) }.getOrNull().orEmpty().isNotBlank()
    }
    val eduLastSyncAt = remember {
        runCatching { EduGradeRepo.snapshots(context) }
            .getOrDefault(emptyList()).firstOrNull()?.fetchedAt ?: 0L
    }
    var eduGpa by remember {
        mutableStateOf(runCatching { EduAcademic.loadCached(context)?.summary?.gpa }.getOrNull())
    }

    // ── 洗澡：账户余额（一次请求）+ 设备状态 ─────────────────────────────
    val showerStore = remember { ShowerStore(context) }
    val showerAuth = remember { runCatching { showerStore.auth() }.getOrNull() }
    val showerDeviceStatus = remember {
        if (showerAuth == null) {
            "未登录"
        } else {
            val n = runCatching { showerStore.devices().size }.getOrDefault(0)
            val using = runCatching { showerStore.bleSession() != null || showerStore.pending() }.getOrDefault(false)
            when {
                using -> "用水进行中 · 待结算"
                n > 0 -> "已绑定 $n 台水表 · 空闲"
                else -> "已登录 · 未绑定水表"
            }
        }
    }
    var showerBalance by remember { mutableStateOf<ShowerBalance?>(null) }
    var showerBalanceFailed by remember { mutableStateOf(false) }
    LaunchedEffect(showerAuth) {
        if (showerAuth != null) {
            val r = withContext(Dispatchers.IO) { runCatching { ShowerApi().balance(showerAuth) } }
            showerBalance = r.getOrNull()
            showerBalanceFailed = r.isFailure
        }
    }

    var cacheTick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    // 卡片「刷新」= 页内刷新的等价物：直接打接口 → 写同一份缓存 → tick 触发重读
    fun refreshDormCard() {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    DormPowerRepository(context).refresh(java.time.YearMonth.now().toString())
                }
            }.getOrNull()?.let { PowerCache.writeDorm(it.reading.balanceYuan) }
            cacheTick++
        }
    }

    fun refreshAcCard() {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val store = AcPowerStore(context)
                    val api = AcPowerApi(store)
                    val id = store.selectedDeviceId().ifBlank { api.devices().firstOrNull()?.deviceId.orEmpty() }
                    if (id.isBlank()) return@withContext null
                    api.state(id) to api.usage(AcGranularity.Day, id)
                }
            }.getOrNull()?.let { (st, daily) ->
                PowerCache.writeAc(st.remainKwh)
                PowerCache.writeAcSeries(daily.takeLast(14).map { it.value.toFloat() })
            }
            cacheTick++
        }
    }

    val autoplay = remember { AppStorage.store("app_preferences").getBoolean("campus_hero_autoplay", false) }
    // ── 电费卡数据（0.7.3）：绑定/录 openid 后才出现，数字只取真实缓存 ─────────────
    val powerMode = remember { PowerCardPrefs.mode() }
    val powerTtl = remember { PowerCardPrefs.ttlMinutes() }
    val heroChart = remember { PowerCardPrefs.heroChart() }
    val heroSource = remember { PowerCardPrefs.heroSource() }
    // 每帧现读（prefs 有内存缓存，开销可忽略）：绑房/录 openid 返回本页后立刻出现对应卡，
    // 不能 remember，否则页面常驻组合时永远读不到新绑定。
    val dormBound = runCatching { DormPowerStore(context).loadConfig() != null }.getOrDefault(false)
    val acBound = runCatching { AcPowerStore(context).hasOpenid() }.getOrDefault(false)
    val dormCache = remember(dormBound, cacheTick) { runCatching { PowerCache.readDorm() }.getOrNull() }
    val acCache = remember(acBound, cacheTick) { runCatching { PowerCache.readAc() }.getOrNull() }
    val showDormCard = dormBound && powerMode != PowerCardPrefs.MODE_AC && powerMode != PowerCardPrefs.MODE_NONE
    val showAcCard = acBound && powerMode != PowerCardPrefs.MODE_DORM && powerMode != PowerCardPrefs.MODE_NONE
    // 紧急度：折算成元后从低到高（取不到值的排最后）
    fun urgencyOf(yuan: Double?): Double = yuan ?: Double.MAX_VALUE
    val lifeCards = remember(section, showDormCard, showAcCard, dormCache, acCache) {
        if (section == 0) emptyList() else buildList {
            add("shower")
            val dormYuan = dormCache?.value
            val acYuan = acCache?.value?.let { it * 0.54 }
            val pair = listOfNotNull(
                if (showDormCard) "dorm" to urgencyOf(dormYuan) else null,
                if (showAcCard) "ac" to urgencyOf(acYuan) else null,
            ).sortedBy { it.second }
            addAll(pair.map { it.first })
        }
    }
    val heroCount = if (section == 0) 1 else lifeCards.size.coerceAtLeast(1)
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("临沂大学", color = scheme.onSurface, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("LINYI UNIVERSITY", color = scheme.onSurfaceVariant, fontSize = 11.sp)
                }
                UserAvatar(size = 44.dp)
            }
            Spacer(Modifier.height(14.dp))

            SegmentedControl(
                options = listOf("学习", "生活"),
                selectedIndex = section,
                onSelect = { section = it },
                backdrop = hostBackdrop,
            )
            Spacer(Modifier.height(12.dp))

            // ── 英雄卡组 ───────────────────────────────────────────────
            // 英雄卡组等高（0.7.3）：固定卡组高度，避免轮播容器随当前页内容变高变矮，
            // 把下方圆点与瓷砖区顶着跳。200dp 为现有三种卡（教务/洗澡/宿舍/空调含迷你图）
            // 的最高内容 + 余量，卡片内容顶部对齐、不裁切。
            // 卡组高度钉死（0.7.3）：requiredHeight 让约束无条件为 190dp，
            // 不受外层可滚动 Column 的 wrap 影响；卡片 fillMaxSize 铺满，
            // 切页时容器高度与下方圆点/瓷砖的 y 坐标都不变。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .requiredHeight(HERO_CARD_HEIGHT),
            ) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                when (section) {
                    0 -> CampusStatusCard(
                        icon = MinimalIcons.Campus,
                        title = "教务服务",
                        heroValue = eduGpa?.toString() ?: "—",
                        heroSize = 48.sp,
                        status = if (eduGpa != null) {
                            "GPA · " + (if (eduLoggedIn) "已登录" else "未登录") +
                                if (eduLastSyncAt > 0) " · 上次同步 " + formatSyncTime(eduLastSyncAt) else ""
                        } else {
                            "点刷新同步学业数据"
                        },
                        onClick = { router.navigate(AppRoute.QingdanEduAcademic) },
                        modifier = Modifier.fillMaxSize(),
                    )
                    else -> when (lifeCards.getOrNull(page) ?: "shower") {
                        "dorm" -> CampusStatusCard(
                            icon = MinimalIcons.Customize,
                            title = "宿舍电费",
                            heroPrefix = if (dormCache?.value != null) "¥" else null,
                            heroValue = dormCache?.value?.let { fmt2(it) } ?: "—",
                            heroSize = 40.sp,
                            sparkline = remember(dormBound, heroChart, heroSource) {
                                if (heroChart == "none") null else runCatching {
                                    if (heroSource == "balance") {
                                        DormPowerStore(context).samples()
                                            .takeLast(14)
                                            .mapNotNull { it.balanceYuan.toFloat() }
                                    } else {
                                        // 每日用电量：来自日明细缓存（下方 PowerCache 序列）
                                        PowerCache.readDormSeries()
                                    }
                                }.getOrNull()?.takeIf { it.size >= 2 }
                            },
                            sparklineKind = heroChart,
                            onRefresh = { refreshDormCard() },
                            status = dormCache?.let {
                                if (PowerCache.isFresh(it.atMillis, powerTtl)) "更新于 ${PowerCache.formatTime(it.atMillis)}"
                                else "缓存已过期 · 更新于 ${PowerCache.formatTime(it.atMillis)}"
                            } ?: "尚未刷新 · 进页面查询",
                            onClick = { router.navigate(AppRoute.DormPower) },
                            modifier = Modifier.fillMaxSize(),
                        )
                        "ac" -> CampusStatusCard(
                            icon = MinimalIcons.Customize,
                            title = "空调电费",
                            heroValue = acCache?.value?.let { fmt2(it) } ?: "—",
                            heroUnit = if (acCache?.value != null) "kWh" else null,
                            heroSize = 38.sp,
                            sparkline = remember(acBound, heroChart) {
                                if (heroChart == "none") null
                                else runCatching { PowerCache.readAcSeries() }.getOrNull()?.takeIf { it.size >= 2 }
                            },
                            sparklineKind = heroChart,
                            onRefresh = { refreshAcCard() },
                            status = acCache?.let {
                                val money = "≈¥" + fmt2(it.value!! * 0.54) + "（估算）"
                                val fresh = if (PowerCache.isFresh(it.atMillis, powerTtl)) "更新于 ${PowerCache.formatTime(it.atMillis)}"
                                else "缓存已过期 · 更新于 ${PowerCache.formatTime(it.atMillis)}"
                                money + " · " + fresh
                            } ?: "尚未刷新 · 进页面查询",
                            onClick = { router.navigate(AppRoute.AcPower) },
                            modifier = Modifier.fillMaxSize(),
                        )
                        else -> CampusStatusCard(
                            icon = MinimalIcons.Water,
                            title = "洗澡",
                            heroPrefix = if (showerBalance != null) "¥" else null,
                            heroValue = when {
                                showerAuth == null -> "—"
                                showerBalance != null -> showerBalance!!.amount
                                showerBalanceFailed -> "—"
                                else -> "…"
                            },
                            heroSize = 40.sp,
                            status = if (showerAuth == null) {
                                "未登录 · 登录后可查余额与用水"
                            } else if (showerBalanceFailed) {
                                "余额未更新 · $showerDeviceStatus"
                            } else {
                                showerDeviceStatus
                        },
                            onClick = { router.navigate(AppRoute.QingdanShower) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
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

            // ── 分段内容（淡入 + 定向横移 + 0.985 落定，与胶囊同拍）──────────
            val dur = if (motion <= 0f) 0 else (200 * motion).toInt().coerceAtLeast(1)
            AnimatedContent(
                targetState = section,
                transitionSpec = {
                    val forward = targetState > initialState
                    (fadeIn(tween(dur)) +
                        slideInHorizontally(tween(dur)) { w -> if (forward) w / 18 else -w / 18 } +
                        scaleIn(tween(dur), initialScale = 0.985f))
                        .togetherWith(
                            fadeOut(tween((dur * 0.7f).toInt().coerceAtLeast(1))) +
                                slideOutHorizontally(tween(dur)) { w -> if (forward) -w / 22 else w / 22 } +
                                scaleOut(tween(dur), targetScale = 0.985f)
                        )
                },
                label = "campus-section",
            ) { sec ->
                if (sec == 0) {
                    SmallTitle("学习")
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            StaggerItem(0, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.Grades, title = "成绩查询", subtitle = "成绩、学分与绩点",
                                    onClick = { router.navigate(AppRoute.QingdanEduGrades) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            StaggerItem(1, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.Exam, title = "考试信息", subtitle = "考试安排与考场",
                                    onClick = { router.navigate(AppRoute.QingdanEduExams) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            StaggerItem(2, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.Grades, title = "学业分析", subtitle = "毕业学分与缺口",
                                    onClick = { router.navigate(AppRoute.QingdanEduAcademic) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            StaggerItem(3, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.Today, title = "空闲教室", subtitle = "查找空教室",
                                    badge = "即将推出", enabled = false, modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            StaggerItem(4, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.Exam, title = "体测成绩", subtitle = "体测成绩记录",
                                    badge = "即将推出", enabled = false, modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            StaggerItem(5, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.Add, title = "抢课", subtitle = "选课与抢课",
                                    badge = "即将推出", enabled = false, modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                } else {
                    SmallTitle("生活")
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            StaggerItem(0, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.Water, title = "洗澡", subtitle = "余额与用水",
                                    onClick = { router.navigate(AppRoute.QingdanShower) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            StaggerItem(1, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.Customize, title = "宿舍电费", subtitle = "余额与用量",
                                    onClick = { router.navigate(AppRoute.DormPower) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            StaggerItem(2, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.Customize, title = "空调电费", subtitle = "余额与用量",
                                    onClick = { router.navigate(AppRoute.AcPower) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            StaggerItem(3, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.MoveToList, title = "快递", subtitle = "驿站代取与物流",
                                    badge = "即将推出", enabled = false, modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            StaggerItem(4, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.Tasks, title = "图书馆座位", subtitle = "座位预约",
                                    badge = "即将推出", enabled = false, modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            StaggerItem(5, Modifier.weight(1f)) {
                                CampusModuleCard(
                                    icon = MinimalIcons.More, title = "洗衣", subtitle = "洗衣机状态",
                                    badge = "即将推出", enabled = false, modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(96.dp))
        }
    }
}

/** 瓷砖错峰入场：幅度收敛到 12dp / 180ms，段间间隔 40ms；减动效时直接呈现。 */
@Composable
private fun StaggerItem(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val motion = LocalNexioMotionScale.current
    val anim = remember { Animatable(if (motion <= 0f) 1f else 0f) }
    LaunchedEffect(index) {
        if (motion > 0f) {
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = (180 * motion).toInt().coerceAtLeast(1),
                    delayMillis = (index * 40 * motion).toInt().coerceAtLeast(0),
                    easing = LinearOutSlowInEasing,
                ),
            )
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = anim.value
            translationY = (1f - anim.value) * 12.dp.toPx()
        },
    ) { content() }
}

/** 快照时间：与「我的」页同口径（MM-dd HH:mm）。 */
private fun formatSyncTime(at: Long): String =
    java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
        .format(java.util.Date(at))

private val HERO_CARD_HEIGHT = 190.dp

/** 两位小数（卡片数字统一口径）。 */
private fun fmt2(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)

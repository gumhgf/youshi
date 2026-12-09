package com.haooz.chedule.ui.activities.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.navigationback.NavigationBackHandlerFor
import com.haooz.nexioui.theme.LocalNexioMinimalCorner
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BarFill
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.ui.components.CampusOverlayState
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.chedule.ui.glass.ScheduleSoftGlassStyle
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.LocalAppRouter
import com.haooz.chedule.ui.qingdan.QingdanMenuBridge
import com.haooz.chedule.ui.utils.AppMaterialSettings
import com.haooz.chedule.ui.utils.bottomFloatingPadding
import com.haooz.chedule.ui.utils.isAppDarkTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 清单 fork（0.3.0 搬家步骤 3）：底栏长按二级菜单 —— 自研壳 QingdanShell 的
 * 实现整段移植到原宿主内。机制逐项与壳版对齐（壳版已经真机验证）：
 * - 触发：底栏容器上的 Initial pass 观察器（只观察不消费）长按判定；
 *   「再点一次已选中页签」自 0.5.0 起改为设置项（默认关，入口在
 *   State.handleQingdanTabClick，开关在「清单设置 → 快捷菜单」）；
 * - 形态：每项一颗独立玻璃小胶囊，FlowRow 流式排布成簇，整簇一次性弹出；
 *   簇在 qingdanMenuRenderedTab 保活下保持组合，关闭只缩到 0 高、不卸载；
 * - 「按住滑动选择」：长按不松手继续滑，指尖命中的胶囊高亮，松手即执行，
 *   划出簇外松手 = 取消；松手后的尾随 click 由 State 的 suppress 标志吞掉；
 * - 几何只对齐原宿主唯一底栏：胶囊 = 屏宽 × 0.21 × 3 格，「胶囊 + 10dp 间隔
 *   + 56dp 圆钮」整组居中（ScheduleBottomBar 与 nexioui BottomBar 同一公式）。
 * 与壳版的差异只有两点：菜单项数据除课表/今日走宿主 State 外，清单项经
 * [QingdanMenuBridge] 拿快照；打开月历改走今日页自带的跳日期（todayJumpToDateTrigger）。
 */

/** 二级菜单的一项（渲染期下标与 State.qingdanMenuItems 对齐，滑动松手按下标执行）。 */
data class QingdanTabMenuItem(
    val label: String,
    val note: String? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/** 菜单相关偏好：与 androidApp 侧 QingdanMenuSettings / QingdanNavHint 同存储同键，互通。 */
private object QingdanMenuPrefs {
    private const val PREFS_NAME = "app_preferences"
    private const val KEY_SLIDE_SELECT = "qingdan_menu_slide_select"
    private const val KEY_TAP_OPEN = "qingdan_menu_tap_open"
    private const val KEY_HINT_SEEN = "qingdan_nav_menu_hint_seen"

    /** 「按住滑动选择」开关（默认开），外观页的开关写的是同一键。 */
    fun slideSelect(): Boolean =
        AppStorage.store(PREFS_NAME).getBoolean(KEY_SLIDE_SELECT, true)

    /**
     * 「单击页签打开快捷菜单」开关（0.5.0，默认关）：用户真机反馈单击与
     * 长按都会触发、时机混乱（玻璃底栏切页后还有一记同步回声交付会被误读
     * 成再点当前页签），定稿口径是长按为唯一默认触发方式；此开关打开才
     * 恢复「再点一次已选中页签也开菜单」的旧行为。「清单设置」页写同一键。
     */
    fun tapOpen(): Boolean =
        AppStorage.store(PREFS_NAME).getBoolean(KEY_TAP_OPEN, false)

    var hintSeen: Boolean by mutableStateOf(
        AppStorage.store(PREFS_NAME).getBoolean(KEY_HINT_SEEN, false),
    )
        private set

    fun markHintSeen() {
        if (!hintSeen) {
            hintSeen = true
            AppStorage.store(PREFS_NAME).edit { putBoolean(KEY_HINT_SEEN, true) }
        }
    }
}

/** 「单击页签打开快捷菜单」是否开启（0.5.0，默认关）：State 点选入口现读现用。 */
internal fun qingdanTapOpenMenuEnabled(): Boolean = QingdanMenuPrefs.tapOpen()

/**
 * 长按页签观察器：只在 Initial pass 旁观指针（从不消费事件），按下超过
 * longPressTimeout 且未松手/未滑出 touchSlop 时，按落点 x 在胶囊内的三等分
 * 位置判定页签序号。圆钮区域不触发。原有点击照常抵达页签，与菜单目标天然一致。
 *
 * 长按触发后继续跟踪同一根手指：滑动时逐帧做胶囊命中（根坐标），松手时
 * 命中即执行、未命中即取消，并置 suppress 标志吞掉尾随 click。
 * 挂载点是 MainContent 里包住 ScheduleBottomBar 的容器 Box，局部坐标原点
 * 与底栏一致；胶囊左缘按宿主底栏的居中公式算（见文件头）。
 */
fun Modifier.qingdanTabMenuGesture(state: CourseScheduleAppState): Modifier =
    pointerInput(state) {
        awaitPointerEventScope {
            while (true) {
                val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                val down = downEvent.changes.firstOrNull { it.pressed } ?: continue
                // suppress 的生命周期只到「松手那一帧的尾随 click」：click 只会在
                // 松手事件里派发，绝不迟到下一次按下之后。若上次松手在簇上方、
                // press 被取消而 click 没跟来，suppress 会残留——在新按下时清掉，
                // 防止它误吃下一次正常点按（壳版无此清理，属本港的加固）。
                if (state.qingdanMenuSuppressClick) state.qingdanMenuSuppressClick = false
                val downPos = down.position
                val downId = down.id
                var released = false
                var moved = false
                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == downId }
                        if (change == null || !change.pressed) {
                            released = true
                            break
                        }
                        if ((change.position - downPos).getDistance() > viewConfiguration.touchSlop) {
                            moved = true
                            break
                        }
                    }
                }
                if (!released && !moved) {
                    // 0.6.33：底栏 4 格几何；校园页签没有二级菜单，长按直接不介入。
                    val pill = size.width * 0.21f * 4f
                    val capsuleLeft = ((size.width - pill) / 2f).coerceAtLeast(0f)
                    var fired = false
                    if (!state.isShiftMode && pill > 0f &&
                        downPos.x >= capsuleLeft && downPos.x < capsuleLeft + pill
                    ) {
                        val idx = ((downPos.x - capsuleLeft) / (pill / 4f)).toInt().coerceIn(0, 3)
                        if (idx != state.campusTabIndex) {
                            state.openQingdanMenu(idx)
                            QingdanMenuPrefs.markHintSeen()
                            if (QingdanMenuPrefs.slideSelect()) {
                                state.qingdanMenuSlideTracking = true
                            }
                            fired = true
                        }
                    }
                    // 跟踪本次按压直到松手：触发过长按则逐帧报滑动、松手结算。
                    // 0.5.0 长按可靠性修（真机反馈「长按不是每次都能触发」）：
                    // 旧版松手一律走 settleQingdanSlide——滑动选择开时，单纯
                    // 长按后原地松手（落点不在任何胶囊上）会被判「划出簇外」
                    // 直接把刚开的菜单关掉；滑动选择关时 settle 又提前返回、
                    // 连尾随 click 都不吞，长按别的页签会在松手瞬间被尾随
                    // click 切页并关菜单。两种都表现为菜单一闪而过。
                    // 新口径：只有手指真的滑进菜单区（滑出底栏上沿 8dp 以上，
                    // 或曾命中任一胶囊）才算「投入滑动选择」，松手按旧规结算
                    // （命中执行/未命中取消）；没投入的原地长按松手 = 菜单
                    // 保持打开等点按，只置 suppress 吞掉尾随 click。
                    var slideEngaged = false
                    // 跟踪循环退出帧是否还有手指按着（多指场景）：排空与否
                    // 只看这一帧已知的状态，不盲等未来事件（见下方排空处）。
                    var anyPressedAtExit = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        anyPressedAtExit = event.changes.any { it.pressed }
                        val change = event.changes.firstOrNull { it.id == downId }
                        if (change == null || !change.pressed) {
                            if (fired) {
                                if (state.qingdanMenuSlideTracking && slideEngaged) {
                                    settleQingdanSlide(state, change?.position ?: downPos)
                                } else {
                                    state.qingdanMenuSlideTracking = false
                                    state.qingdanMenuHighlight = -1
                                    state.qingdanMenuSuppressClick = true
                                }
                            }
                            break
                        }
                        if (fired) {
                            trackQingdanSlide(state, change.position)
                            if (change.position.y < -8.dp.toPx() ||
                                state.qingdanMenuHighlight >= 0
                            ) {
                                slideEngaged = true
                            }
                        }
                    }
                    // 排空本次按压的其余手指，避免被当成第二次长按——但只在
                    // 退出帧确有其他手指仍按着时才排（0.5.6 根因修复）：旧版
                    // 无条件盲等「下一记无按压事件」，而单指长按的松手事件
                    // 已被上方跟踪循环消费，排空只能靠下一次按压的事件喂满
                    // 才退出——下一次按压的全程（按下/保持/松手）都被困在
                    // 排空里，长按判定根本没跑，表现为菜单以任意方式关闭后
                    // 「下一次长按必废、第三次才恢复」（点选关闭后常因顺手
                    // 的底栏点按先把排空喂满而不显症，点空白/返回关闭后
                    // 直接重试必中）。判定窗口、touchSlop、suppress 与回声
                    // 去重的口径一律不动，只修会话复位。
                    if (anyPressedAtExit) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                }
            }
        }
    }

/** 滑动中：局部坐标 → 根坐标 → 胶囊命中 → 高亮（置灰项不算命中）。 */
private fun trackQingdanSlide(state: CourseScheduleAppState, local: Offset) {
    if (!state.qingdanMenuSlideTracking) return
    val root = state.qingdanBarOrigin + local
    val idx = state.qingdanMenuChipBounds.indexOfFirst { rect -> rect?.contains(root) == true }
    state.qingdanMenuHighlight =
        if (idx >= 0 && state.qingdanMenuItems.getOrNull(idx)?.enabled == true) idx else -1
}

/** 松手结算：命中执行该项、未命中取消关菜单；无论命中与否都吞掉尾随 click。 */
private fun settleQingdanSlide(state: CourseScheduleAppState, local: Offset) {
    if (!state.qingdanMenuSlideTracking) return
    state.qingdanMenuSlideTracking = false
    val root = state.qingdanBarOrigin + local
    val idx = state.qingdanMenuChipBounds.indexOfFirst { rect -> rect?.contains(root) == true }
    val hit = if (idx >= 0 && state.qingdanMenuItems.getOrNull(idx)?.enabled == true) idx else -1
    state.qingdanMenuHighlight = -1
    state.qingdanMenuSuppressClick = true
    if (hit >= 0) {
        state.qingdanMenuItems.getOrNull(hit)?.onClick?.invoke()
    } else {
        state.closeQingdanMenu()
    }
}

/**
 * 菜单浮层：由 CourseScheduleApp 在主内容 Box 里调用（画在原版浮层之上、
 * 路由子页之下）。含遮罩、胶囊簇、首次提示气泡与分级返回注册。
 */
@Composable
fun BoxScope.QingdanTabMenuOverlay(state: CourseScheduleAppState) {
    val router = LocalAppRouter.current
    with(state) {
        // 簇保活：menuTab 清空后 renderedTab 再撑一帧退场（实际靠高度收起保活）
        LaunchedEffect(qingdanMenuTab) {
            if (qingdanMenuTab != null) qingdanMenuRenderedTab = qingdanMenuTab
        }
        LaunchedEffect(qingdanMenuTab) {
            if (qingdanMenuTab == null) {
                qingdanMenuSlideTracking = false
                qingdanMenuHighlight = -1
            }
        }

        val menuVisible = qingdanMenuTab != null
        val shownMenu = if (menuVisible) qingdanMenuTab else qingdanMenuRenderedTab
        if (shownMenu != null) {
            val items = buildQingdanMenuItems(state, shownMenu)
            SideEffect { qingdanMenuItems = items }
            AnimatedVisibility(
                visible = menuVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.22f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { closeQingdanMenu() },
                )
            }
            val density = LocalDensity.current
            val containerHeight = with(density) {
                LocalWindowInfo.current.containerSize.height.toDp()
            }
            val maxHeight = (containerHeight - 190.dp).coerceAtLeast(220.dp)
            QingdanMenuChipsCluster(
                items = items,
                backdrop = overlayGlassBackdrop,
                visible = menuVisible,
                highlightedIndex = qingdanMenuHighlight.takeIf { it >= 0 },
                boundsKey = shownMenu,
                onChipBounds = { qingdanMenuChipBounds = it },
                maxHeight = maxHeight,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 16.dp,
                        end = 16.dp + 56.dp + 10.dp,
                        bottom = bottomFloatingPadding() + 56.dp + 10.dp,
                    )
                    .fillMaxWidth(),
            )
        }

        // 首次提示气泡（用过一次菜单或点「知道了」后不再出现）
        if (!QingdanMenuPrefs.hintSeen && qingdanMenuTab == null) {
            QingdanGlassCapsule(
                backdrop = overlayGlassBackdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = bottomFloatingPadding() + 56.dp + 12.dp,
                    ),
            ) {
                Row(
                    Modifier
                        .clickable { QingdanMenuPrefs.markHintSeen() }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "长按页签，有快捷菜单",
                        fontSize = 12.sp,
                        color = NexioTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "知道了",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NexioTheme.colorScheme.primary,
                    )
                }
            }
        }
    }

    // 分级返回（主底座层级，注册早于各页/弹窗自带 handler，优先级低于它们）：
    // 菜单开着先关菜单；清单过滤清过滤；不在今日页先回今日；都没有则不启用，
    // 放行给宿主默认行为（与原版一致）。子页（路由栈）打开时不启用，出栈由
    // AppNavHost/子页自己的 handler 负责。
    // 0.7.1 返回优先级：面板打开时全局返回必须让位（面板自己的 handler 先关面板），
    // 避免「面板里按返回却回了今日页」。
    val backEnabled = !CampusOverlayState.toolsPanelOpen &&
        (state.qingdanMenuTab != null ||
            (!router.hasOverlay &&
                (QingdanMenuBridge.currentFilter != null || state.selectedTab != 0)))
    NavigationBackHandlerFor(
        enabled = backEnabled,
        onBackCompleted = {
            when {
                state.qingdanMenuTab != null -> state.closeQingdanMenu()
                QingdanMenuBridge.currentFilter != null ->
                    QingdanMenuBridge.currentFilter = null
                state.selectedTab != 0 -> state.onMainTabSelected(0)
            }
        },
        onBackCancelled = {},
    )
}

/** 按页签组装菜单项。文案与壳版一致（清单 fork 专属菜单，暂硬编码中文）。 */
@Composable
private fun buildQingdanMenuItems(
    state: CourseScheduleAppState,
    menuTab: Int,
): List<QingdanTabMenuItem> {
    val router = LocalAppRouter.current
    with(state) {
        return when (menuTab) {
            0 -> listOf(
                QingdanTabMenuItem("开始专注") {
                    closeQingdanMenu()
                    router.navigate(AppRoute.QingdanFocus)
                },
                QingdanTabMenuItem("回今天") {
                    scrollToTodayTrigger++
                    onMainTabSelected(0)
                    closeQingdanMenu()
                },
                QingdanTabMenuItem("打开月历") {
                    // 新家用今日页自带的跳日期（原版日期选择器），不再挂壳的月历弹窗
                    todayJumpToDateTrigger++
                    onMainTabSelected(0)
                    closeQingdanMenu()
                },
                QingdanTabMenuItem("新建任务") {
                    closeQingdanMenu()
                    QingdanMenuBridge.requestNewTask()
                    onMainTabSelected(qingdanTabIndex)
                },
                // 今日统计页未做：不放（如实说明，与壳版一致）
            )
            1 -> listOf(
                // 0.3.2 第 10 项定稿：视图切换/清单管理不再放二级菜单——统一走清单页
                // 左上角视图入口（及页内视图条）打开的切换面板；菜单只留动作类条目
                // 与显示模式入口（0.4.0 起看板/四象限/时间线为真入口）。
                QingdanTabMenuItem("新建任务") {
                    closeQingdanMenu()
                    QingdanMenuBridge.requestNewTask()
                    onMainTabSelected(qingdanTabIndex)
                },
                // 0.4.7：语音新建——经桥置位请求，清单页体切过来后调起
                // 系统语音识别，结果作为标题打开新建编辑面板
                QingdanTabMenuItem("语音新建") {
                    closeQingdanMenu()
                    QingdanMenuBridge.requestVoiceNewTask()
                    onMainTabSelected(qingdanTabIndex)
                },
                QingdanTabMenuItem("列表视图", note = "当前", enabled = false) {},
                // 0.4.0：看板/四象限/时间线做成真入口——经桥置位请求，
                // 清单页体（持有 router）消费后 navigate 到对应视图页
                QingdanTabMenuItem("看板视图") {
                    closeQingdanMenu()
                    QingdanMenuBridge.requestView("kanban")
                },
                QingdanTabMenuItem("四象限视图") {
                    closeQingdanMenu()
                    QingdanMenuBridge.requestView("quadrant")
                },
                QingdanTabMenuItem("时间线视图") {
                    closeQingdanMenu()
                    QingdanMenuBridge.requestView("timeline")
                },
            )
            else -> {
                // 课表页签（手机下标 2；本菜单只在手机底栏触发，下标即 scheduleTabIndex）
                val liveWeek = currentWeek.coerceIn(1, totalWeeks.coerceAtLeast(1))
                val nextWeek = (liveWeek + 1).coerceAtMost(totalWeeks.coerceAtLeast(1))
                listOf(
                    QingdanTabMenuItem("本周", note = "第 $liveWeek 周") {
                        coroutineScope.launch { weekPageState.animateTo(liveWeek - 1) }
                        onMainTabSelected(scheduleTabIndex)
                        closeQingdanMenu()
                    },
                    QingdanTabMenuItem("下周", note = "第 $nextWeek 周") {
                        coroutineScope.launch { weekPageState.animateTo(nextWeek - 1) }
                        onMainTabSelected(scheduleTabIndex)
                        closeQingdanMenu()
                    },
                    QingdanTabMenuItem("添加课程") {
                        viewModel.showAddDialog()
                        onMainTabSelected(scheduleTabIndex)
                        closeQingdanMenu()
                    },
                    QingdanTabMenuItem("导入课表文件", note = "原版 JSON") {
                        router.navigate(AppRoute.ImportExport)
                        onMainTabSelected(scheduleTabIndex)
                        closeQingdanMenu()
                    },
                )
            }
        }
    }
}

/**
 * 二级菜单的小胶囊簇：每项一颗独立玻璃小胶囊，FlowRow 流式排布。打开时整簇
 * 一次性弹出（淡入 + 缩放，弹簧口径与全应用一致）；簇保活保持组合，关闭时
 * 高度收起到 0（不挡页面触摸），重开零现画。滑动选择时指尖命中的胶囊高亮，
 * 每颗胶囊的根坐标范围经 [onChipBounds] 上报做命中判定。
 * 簇限高并可纵向滚动，项再多也不顶出屏幕。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QingdanMenuChipsCluster(
    items: List<QingdanTabMenuItem>,
    backdrop: GlassBackdrop,
    visible: Boolean,
    highlightedIndex: Int?,
    boundsKey: Int,
    onChipBounds: (List<Rect?>) -> Unit,
    maxHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            pop.animateTo(1f, spring(dampingRatio = 0.77f, stiffness = 420f))
        } else {
            pop.animateTo(0f, tween(140))
        }
    }
    val bounds = remember(boundsKey, items.size) { arrayOfNulls<Rect>(items.size) }
    val scheme = NexioTheme.colorScheme
    Box(
        modifier
            .graphicsLayer {
                val p = pop.value
                alpha = p
                scaleX = 0.96f + 0.04f * p
                scaleY = 0.96f + 0.04f * p
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .then(if (visible) Modifier else Modifier.height(0.dp)),
    ) {
        // 0.3.2：簇背后加一层轻微加深的底衬（主题 surface 半透明整片垫底），
        // 胶囊之间的缝隙不再直接透出花背景，整簇文字更易读；底衬随簇的
        // graphicsLayer 一起淡入缩放，不单独动画。
        Box(
            if (LocalNexioMinimalStyle.current) {
                // 0.5.5 极简：簇底衬改线框语言——实色 surface 整片垫底
                // （不再半透明透出背景）、1dp 强线描边、圆角跟随线框
                // 圆角令牌（与卡片/弹层同族；不用导航栏令牌——簇是浮层
                // 面板不是底栏本体）。玻璃的 0.45 半透明口径（0.3.2）不动。
                val clusterShape = androidx.compose.foundation.shape.RoundedCornerShape(
                    LocalNexioMinimalCorner.current,
                )
                Modifier
                    .background(scheme.surface, clusterShape)
                    .border(1.dp, scheme.outline, clusterShape)
                    .padding(7.dp)
            } else {
                Modifier
                    .background(
                        scheme.surface.copy(alpha = 0.45f),
                        androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
                    )
                    .padding(7.dp)
            },
        ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState()),
        ) {
            items.forEachIndexed { index, item ->
                QingdanMenuChip(
                    item = item,
                    backdrop = backdrop,
                    highlighted = highlightedIndex == index,
                    clickEnabled = visible,
                    modifier = Modifier.onGloballyPositioned { coords ->
                        bounds[index] = coords.boundsInRoot()
                        onChipBounds(bounds.toList())
                    },
                )
            }
        }
        }
    }
}

/** 二级菜单的单个小胶囊：独立玻璃胶囊（标签 + 可选注记），置灰项半透明。 */
@Composable
private fun QingdanMenuChip(
    item: QingdanTabMenuItem,
    backdrop: GlassBackdrop,
    highlighted: Boolean = false,
    clickEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    val minimalChip = LocalNexioMinimalStyle.current
    val chipCorner = LocalNexioMinimalCorner.current
    QingdanGlassCapsule(
        backdrop = backdrop,
        modifier = modifier
            .then(
                if (item.enabled) {
                    Modifier
                } else {
                    Modifier.graphicsLayer { alpha = 0.5f }
                },
            )
            .then(
                if (highlighted) {
                    Modifier.graphicsLayer {
                        scaleX = 1.07f
                        scaleY = 1.07f
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            Modifier
                .then(
                    if (highlighted) {
                        if (minimalChip) {
                            // 0.5.5 极简高亮 = 反色块（墨底纸字，与线框语言
                            // 的选中表达一致）；玻璃的 primary 25% 洗色不动。
                            Modifier.background(
                                scheme.onSurface,
                                androidx.compose.foundation.shape.RoundedCornerShape(chipCorner),
                            )
                        } else {
                            Modifier.background(
                                scheme.primary.copy(alpha = 0.25f),
                                ContinuousCapsule(),
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .clickable(enabled = clickEnabled && item.enabled, onClick = item.onClick)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                item.label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (minimalChip && highlighted) scheme.surface else scheme.onSurface,
            )
            item.note?.let {
                Spacer(Modifier.width(6.dp))
                Text(
                    it,
                    fontSize = 11.sp,
                    color = if (minimalChip && highlighted) {
                        scheme.surface.copy(alpha = 0.7f)
                    } else {
                        scheme.onSurfaceVariantSummary
                    },
                )
            }
        }
    }
}

/**
 * 玻璃胶囊容器：与原 App 液态底栏同一套材质配方（AppMaterialSettings.chromeGlassStyle
 * + SOFT_GLASS_LIVE_SHADER），配方抄自 ui.components.LiquidGlassBottomBar。
 * 自研壳 QingdanGlass.GlassCapsule 的 ui-shared 移植版（配方逐项一致）。
 */
@Composable
fun QingdanGlassCapsule(
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    shape: Shape = ContinuousCapsule(),
    content: @Composable () -> Unit,
) {
    // 0.5.5 极简分支：胶囊改线框语言——实色 surface 填充 + 1dp 强线描边
    // + 线框圆角令牌，不走 drawBackdrop（无采样、无玻璃 shader、无底色
    // 垫层）；玻璃配方（0.3.2 口径）整段保留、逐像素不变。首次提示气泡
    // 与菜单 chip 共用本容器，一并受益。
    if (LocalNexioMinimalStyle.current) {
        val minimalShape = androidx.compose.foundation.shape.RoundedCornerShape(
            LocalNexioMinimalCorner.current,
        )
        val minimalScheme = NexioTheme.colorScheme
        Box(
            modifier
                .background(minimalScheme.surface, minimalShape)
                .border(1.dp, minimalScheme.outline, minimalShape),
        ) {
            content()
        }
        return
    }
    val isDark = isAppDarkTheme()
    // 0.3.2：底色加厚——0.3.0 时 surface 只有 0.4 且玻璃开启时根本不画，
    // 花背景上胶囊近乎全透明、文字看不清。本版把底色提到近不透明，
    // 并改为恒定经 onDrawSurface 画在玻璃采样层之上、文字之下打底，
    // 玻璃模糊/着色器仍在底下工作，观感是「带底色的毛玻璃」。
    val containerColor =
        if (!isDark) Color(0xFFFAFAFA).copy(alpha = 0.82f) else Color(0xFF121212).copy(alpha = 0.85f)
    val glassBlur = AppMaterialSettings.glassBlurDp()
    val glassEffectsOn = AppMaterialSettings.glassEffectsEnabled()
    val barGlassStyle = AppMaterialSettings.chromeGlassStyle(
        base = ScheduleSoftGlassStyle,
        isDark = isDark,
        fill = BarFill,
        tone = BrightLargeTone,
    )
    val density = LocalDensity.current
    val effects: GlassEffectScope.() -> Unit =
        remember(glassBlur, glassEffectsOn, barGlassStyle, density) {
            {
                if (glassEffectsOn) {
                    blur(glassBlur.dp.toPx(), TileMode.Mirror)
                    padding = 0f
                    runtimeShaderEffect(
                        key = "QingdanGlassCapsule",
                        shaderString = SOFT_GLASS_LIVE_SHADER,
                        uniformShaderName = "content",
                    ) {
                        applySoftGlass(
                            style = barGlassStyle,
                            width = size.width,
                            height = size.height,
                        )
                    }
                }
            }
        }
    val surface: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
        remember(containerColor) { { drawRect(containerColor) } }
    Box(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = effects,
                // 0.3.2：无论玻璃效果开没开都画底色（drawBackdrop 的绘制序是
                // 采样层 → onDrawSurface → 内容，底色正好垫在文字下面）
                onDrawSurface = surface,
            ),
    ) {
        content()
    }
}

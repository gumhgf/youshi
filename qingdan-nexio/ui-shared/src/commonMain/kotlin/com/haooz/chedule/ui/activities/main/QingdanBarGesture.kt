package com.haooz.chedule.ui.activities.main

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.qingdan.QingdanMenuBridge
import kotlin.math.abs

/**
 * 底栏页签上滑手势自定义（0.4.1，用户 2026-11-28 提出）：手机底栏三个页签
 * 快速上滑触发一个可配动作。与既有底栏手势的共存设计（本文件是唯一新增的
 * 触摸层，挂在底栏容器上、与长按观察器 [qingdanTabMenuGesture] 并列）：
 *
 * - 观察方式同长按观察器：Initial pass 只旁观，本观察器在触发前从不消费
 *   事件，底栏自身的点击 / 液态滑块拖动 / 长按判定都先于或并行于它工作；
 * - 判定窗口只到长按超时为止：手指按下后，若在 longPressTimeout 内上滑
 *   位移 > 24dp 且竖直占优（dy > 1.5 × |dx|），立即触发并置
 *   [CourseScheduleAppState.qingdanMenuSuppressClick]——松手后的尾随 click
 *   与滑块落位回调都汇入 handleQingdanTabClick，被该标志吞掉，不会误切页
 *   或误开二级菜单；触发后继续消费本次按压的位移事件，防滑块被余程带走；
 * - 超过长按超时仍未达阈值 → 本次按压就此让位（长按菜单的地盘），
 *   只排空手指不再介入；横向滑动 dy 永远占不到优，滑块拖动不受影响；
 * - 落点判定与长按观察器同一套胶囊几何（屏宽 × 0.21 × 3 格居中），
 *   胶囊外（圆钮 / 间隙）按下不介入——「我的」圆钮本版不做上滑：它的
 *   点击路径是 ScheduleBottomBar 内的裸 onOpenSettings 回调，没有
 *   handleQingdanTabClick 那样的 suppress 汇入口，硬拦有误触进「我的」
 *   页的风险（且圆钮是设置唯一入口），故不做；
 * - 排班模式（单页签）与二级菜单已打开时不介入；平板 rail 形态下底栏
 *   容器根本不组合，本手势天然只在手机形态生效。
 *
 * 配置存 app_preferences（键 qingdan_bar_swipe_<页签下标>），与 androidApp
 * 侧 QingdanBarGestureSettings 同存储同键互通；手势触发时现读现用，
 * 设置页改完即时生效、无需重启。默认值：清单页签 = 新建任务（用户原话
 * 举的例子），今日 / 课表 = 无。
 */
object QingdanBarGesturePrefs {
    const val ACTION_NONE = "none"
    const val ACTION_NEW_TASK = "new_task"
    const val ACTION_SEARCH = "search"
    const val ACTION_FILTER = "filter"
    const val ACTION_FOCUS = "focus"
    const val ACTION_NEW_COURSE = "new_course"
    const val ACTION_CALENDAR = "calendar"

    /** 动作池（与 androidApp 设置页的呈现顺序一致）。 */
    val pool: List<String> = listOf(
        ACTION_NONE,
        ACTION_NEW_TASK,
        ACTION_SEARCH,
        ACTION_FILTER,
        ACTION_FOCUS,
        ACTION_NEW_COURSE,
        ACTION_CALENDAR,
    )

    private const val PREFS_NAME = "app_preferences"

    private fun key(tab: Int): String = "qingdan_bar_swipe_$tab"

    fun defaultFor(tab: Int): String = if (tab == 1) ACTION_NEW_TASK else ACTION_NONE

    /** 现读现用：设置页写入后下一次上滑即按新配置走。非法值回落到默认值。 */
    fun actionFor(tab: Int): String {
        val raw = AppStorage.store(PREFS_NAME).getString(key(tab), defaultFor(tab))
        return if (raw in pool) raw else defaultFor(tab)
    }
}

/**
 * 执行页签 [tab] 配置的上滑动作。调用点与二级菜单项完全同款（菜单项已经
 * 真机验证过的宿主能力）：新建任务 / 搜索 / 视图与筛选走 [QingdanMenuBridge]
 * 待处理标志 + 切到清单页签，由清单页体消费；专注走路由；新建课程走
 * viewModel 的添加课程弹窗 + 切课表页签；打开月历走今日页自带的跳日期。
 */
private fun executeQingdanBarSwipe(state: CourseScheduleAppState, tab: Int) {
    with(state) {
        when (QingdanBarGesturePrefs.actionFor(tab)) {
            QingdanBarGesturePrefs.ACTION_NEW_TASK -> {
                QingdanMenuBridge.requestNewTask()
                onMainTabSelected(qingdanTabIndex)
            }
            QingdanBarGesturePrefs.ACTION_SEARCH -> {
                QingdanMenuBridge.requestSearch()
                onMainTabSelected(qingdanTabIndex)
            }
            QingdanBarGesturePrefs.ACTION_FILTER -> {
                QingdanMenuBridge.requestSwitcher()
                onMainTabSelected(qingdanTabIndex)
            }
            QingdanBarGesturePrefs.ACTION_FOCUS ->
                router.navigate(AppRoute.QingdanFocus)
            QingdanBarGesturePrefs.ACTION_NEW_COURSE -> {
                viewModel.showAddDialog()
                onMainTabSelected(scheduleTabIndex)
            }
            QingdanBarGesturePrefs.ACTION_CALENDAR -> {
                todayJumpToDateTrigger++
                onMainTabSelected(0)
            }
            else -> Unit
        }
    }
}

/**
 * 上滑观察器：挂载点与长按观察器相同（MainContent 里包住 ScheduleBottomBar
 * 的容器 Box），局部坐标原点与底栏一致，胶囊几何按宿主底栏的居中公式算。
 */
fun Modifier.qingdanTabSwipeGesture(state: CourseScheduleAppState): Modifier =
    pointerInput(state) {
        awaitPointerEventScope {
            while (true) {
                val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                val down = downEvent.changes.firstOrNull { it.pressed } ?: continue
                val downPos = down.position
                val downId = down.id
                val downTime = down.uptimeMillis
                val gap = 10.dp.toPx()
                val circle = 56.dp.toPx()
                val pill = size.width * 0.21f * 3f
                val capsuleLeft = ((size.width - pill - gap - circle) / 2f).coerceAtLeast(0f)
                val tab = if (!state.isShiftMode && state.qingdanMenuTab == null && pill > 0f &&
                    downPos.x >= capsuleLeft && downPos.x < capsuleLeft + pill
                ) {
                    ((downPos.x - capsuleLeft) / (pill / 3f)).toInt().coerceIn(0, 2)
                } else {
                    -1
                }
                // 该页签没配动作 → 本次按压全程不介入（连 suppress 都不碰）
                val armed = tab >= 0 &&
                    QingdanBarGesturePrefs.actionFor(tab) != QingdanBarGesturePrefs.ACTION_NONE
                val thresholdPx = 24.dp.toPx()
                var fired = false
                var stoodDown = false
                // 跟踪循环退出帧是否还有手指按着（多指场景）：排空与否只看
                // 这一帧已知的状态，不盲等未来事件（0.5.7，与长按观察器
                // 0.5.6 的根因修复同款，见下方排空处）。
                var anyPressedAtExit = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    anyPressedAtExit = event.changes.any { it.pressed }
                    val change = event.changes.firstOrNull { it.id == downId }
                    if (change == null || !change.pressed) break
                    if (fired) {
                        // 已触发：吃掉余程位移，免得液态滑块被拖着走；
                        // 松手结算仍归 suppress 标志（见文件头）
                        change.consume()
                        continue
                    }
                    if (!armed || stoodDown) continue
                    if (change.uptimeMillis - downTime > viewConfiguration.longPressTimeoutMillis) {
                        // 长按先到点：本次按压让位给长按菜单，不再介入
                        stoodDown = true
                        continue
                    }
                    val dy = downPos.y - change.position.y
                    val dx = change.position.x - downPos.x
                    if (dy > thresholdPx && dy > abs(dx) * 1.5f) {
                        fired = true
                        state.qingdanMenuSuppressClick = true
                        change.consume()
                        executeQingdanBarSwipe(state, tab)
                    }
                }
                // 排空本次按压的其余手指，避免被当成第二次按下——但只在
                // 退出帧确有其他手指仍按着时才排（0.5.7 根因修复，与长按
                // 观察器 0.5.6 第五件同款病同款修法）：旧版无条件盲等
                // 「下一记无按压事件」，而单指按压的松手事件已被上方跟踪
                // 循环消费，排空只能靠下一次按压的事件喂满才退出——下一次
                // 按压全程被困在排空里，上滑判定根本没跑，表现为上滑手势
                // 偶发「废一次」。判定窗口/阈值/触发口径一律不动。
                if (anyPressedAtExit) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
        }
    }

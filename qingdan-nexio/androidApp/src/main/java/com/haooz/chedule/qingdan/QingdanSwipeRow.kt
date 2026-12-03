package com.haooz.chedule.qingdan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import com.haooz.chedule.ui.utils.AppStyleSettings
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.nexioui.icon.extended.Delete
import com.haooz.nexioui.icon.extended.Months
import com.haooz.nexioui.icon.extended.MoveFile
import com.haooz.nexioui.icon.extended.Ok
import com.haooz.nexioui.icon.extended.Pin
import com.haooz.nexioui.icon.extended.Unpin
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousSurface
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 任务行左右滑 + 长按拖动（0.1.6 手写手势；0.1.7 修显现/跟手未愈；0.1.8 换实现路线）。
 * 不用 material3 SwipeToDismissBox（本工程 material3 alpha 与 foundation Style
 * 有崩溃前科，见 0.1.4 记录）。
 *
 * ── 0.1.7 抖动/不跟手的根因（0.1.8 认定，详见 BUILD-NOTES 0.1.8 条）──
 * 旧前景链：`.offset{…}.graphicsLayer{…}.continuousSurface(…).pointerInput(…)`，
 * 位移元素（offset 布局偏移、graphicsLayer 平移）全在 pointerInput 外侧。
 * Compose 把指针事件换算到 pointerInput 所在节点的局部坐标系，该坐标系包含
 * 外侧元素的当前变换 → 手势测得的位移 = 手指真实位移 − 行自身已被驱动的位移，
 * 构成负反馈：行只跟到约一半（不跟手），且逐帧变换变化使测值来回跳（抖动）。
 * 左右滑与拖动共用这条链，故同病。次因：滑动每事件 launch 一个 snapTo 并取消
 * 上一笔，未执行的 snap 被丢弃造成位置跳变；拖动每事件写 targetIndex 触发
 * TasksPage 整页重组，兄弟行 Animatable 反复改目标追赶成上下振荡。
 *
 * ── 0.1.8 的结构（手势坐标系恒定）──
 * - 手势节点（带 pointerInput 的 Box）修饰符链上没有任何动态变换，位置/尺寸
 *   全程静止 → change.position 永远在同一坐标系里，总位移测量精确；
 * - 动态位移全部放在手势节点的内层 Box（pointerInput 的下游）：滑动平移走
 *   offset（布局期读 Animatable）、兄弟行让位走 graphicsLayer，都不污染坐标系；
 * - 滑动落位走 Conflated Channel：手势只 trySend 最新目标位，pointerInput
 *   作用域内单个收集协程顺序 snapTo——不逐事件 launch、不互相取消，
 *   最终位必达、旧位不回放（PointerInputScope 是受限挂起作用域，
 *   不能在手势里直接调 snapTo，故用 Channel 中转）；
 * - 动作层静态绘制在内容层之下、尺寸恒定，显现只靠内容层平移揭开，
 *   不再用 alpha/scale 驱动显现；
 * - 拖动排序改浮层路线（见 TasksPage）：被拖行在本行只留等高空槽，
 *   真身由页面级浮层 1:1 跟随手指绝对 Y 绘制；原位行布局全程静止，
 *   本行手势上报的 rowLocalY 坐标稳定。兄弟行让位仍走各自 Animatable，
 *   但目标只由静态 layoutInfo 算出、变化频率低，不再整页追赶。
 *
 * ── 0.1.9 修 A/B（真机复测 0.1.8 后）──
 * A 抓握点跳：0.1.8 的浮层 Y 用 layoutInfo 的列表内容坐标（info.offset，原点在
 * 列表内容区起点）直接当页面 Box 坐标用，漏掉 LazyColumn 顶部 contentPadding
 * （pageContentPadding top = 84dp + 状态栏高 ≈ 110dp），拾起瞬间被拖行上跳
 * 约 110dp「飘到最上面」。0.1.9 全程只用根坐标：手势经手势节点的
 * LayoutCoordinates.localToRoot 上报指针根 Y 与抓握偏移（down 点在行内的
 * 相对 Y），浮层位置 = 指针根 Y − 抓握偏移 − 页面根 Box 的根 Y，拾起瞬间
 * 与原行严丝合缝（偏移为零）；layoutInfo 只用于目标位计算，且在拾起时用
 * 被拖行自身标定换算常数（layoutOriginRootYPx = 行根 Y − info.offset），
 * 不再假设两套坐标原点重合。
 * B 拖到目标行上它「被左右滑」：兄弟行让位平移（graphicsLayer translationY）
 * 0.1.8 只加在内容层上，行底下静态绘制的动作钮层没跟着动——卡片被让位动画
 * 移走后，左右两排动作钮原地裸露，看起来像那一行被滑开了。0.1.9：两排动作钮
 * 加同一条让位平移、与卡片同步移动；另加总闸——拖动会话激活期间，非被拖行
 * 的手势一律在入口吞掉全部事件（Initial pass 消费，连点击也不放行），
 * 让位只由会话按指针根 Y 与各行布局中心计算。
 *
 * ── 0.1.10 修提交重放 + 空槽黑块（真机复测 0.1.9 后）──
 * 重放：0.1.9 的提交跨了两个时间点——手势侧 session.reset() 先落一帧（浮层撤、
 * 兄弟行 siblingAnim tween 归位、被拖行回原位），Repo 的新顺序要等 IO 写库 +
 * refresh 才到（reorderTasks 原先纯异步），到货那帧 animateItem 又把交换滑一遍。
 * 0.1.10 三处合到同一帧：Repo.reorderTasks 先同步乐观更新 _tasks 的 sortOrder；
 * TasksPage 提交帧置 suppressSettleAnim（行摘掉 animateItem、本行收到
 * siblingSnap）；本行让位位移在该帧 snapTo(0) 瞬时清零（新布局已等价吸收位移）。
 * 黑块：占位空槽照常画的 continuousSurface(pageBase) 不透明填充（深色模式
 * #131318 近黑），绘制顺序在本行之后的它整块盖住被让位挤进槽位的兄弟行。
 * 0.1.10 空槽改全透明（只留高度）、占位时不画动作钮；浮层的无形状
 * shadowElevation 矩形阴影一并去掉（见 QingdanPages 浮层处）。
 * 同版拖动全链路审计另修四处（详见 BUILD-NOTES 0.1.10 审计清单）：拖动被
 * 系统取消不再误提交（onDragEnd 带正常/取消标志）；多指竞态下会话不被别行
 * 覆盖/误结束（startReorder active 总闸 + move/end/cancel 按属主转发）；
 * 提交前校验快照与当前分组 id 集合一致；让位判定加 8dp 迟滞死区 +
 * target 变更轻触感（后两处在 QingdanPages.dragReorder）。
 *
 * ── 0.1.11 修被挤行松手闪一帧（真机复测 0.1.10 后）──
 * 现象：拖第 2 条压向第 1 条，松手瞬间第 1 条（被挤行）在新位置上先向下
 * 闪一帧再回正。帧序坐实：endReorder 的三笔写（suppressSettleAnim、Repo
 * 乐观改序、session.reset）同批生效，提交帧重组时被挤行已按新下标组合、
 * LazyColumn 在该帧布局期就把它放到新槽位（旧布局 + 让位位移）；但它的
 * 视觉平移读 siblingAnim，而清零 Animatable 的唯一动作是 LaunchedEffect
 * 里的 snapTo——效应协程在提交帧的组合/布局/绘制管线之后才被调度，清零
 * 写状态落到下一帧才被绘制读到。于是提交帧画出「新布局 + 残留偏移」=
 * 向下多一格，下一帧才回正。suppressSettleAnim 摘掉的 animateItem 是条目
 * 放置动画，管不到行自身的 graphicsLayer 偏移，故 0.1.10 没堵住这一帧。
 * 修法：清零改由布局事件触发——本行最外层 Box（链上无平移、测得纯布局
 * 位置）挂 onGloballyPositioned，提交帧布局 Y 跳变且 Animatable 还带着
 * 让位值、且已无让位目标时，在布局期同步置 layoutAbsorbed；三处
 * graphicsLayer 改读 absorbed ? 0 : siblingAnim.value。清零与布局换位
 * 严格同帧，snapTo 退化为事后退休 Animatable，何时落地都不影响画面。
 * 取消拖动布局不跳变、不触发，仍走 tween 平滑归位。
 */

/** 手势回调载体：组合期逐帧刷新字段，pointerInput 只挂一次。 */
private class TaskRowGestureHandler {
    var onSwipeStart: () -> Unit = {}
    /** 滑动起始时 offsetX 的基准值（已打开的行从锚点起算）。 */
    var swipeBase: () -> Float = { 0f }
    var onSwipeEnd: (Float) -> Unit = {}
    /** 拖动拾起：参数为（指针根 Y, 抓握偏移 = 指针在行内的相对 Y），全程根坐标（0.1.9）。 */
    var onDragStart: (Float, Float) -> Unit = { _, _ -> }
    /** 拖动移动：参数为指针根 Y。 */
    var onDragMove: (Float) -> Unit = {}
    /** 拖动结束：true = 正常抬手（提交落位）；false = 被系统取消/节点移除/指针流异常消失（不提交，0.1.10）。 */
    var onDragEnd: (Boolean) -> Unit = {}
    /** 手势节点的布局坐标（onGloballyPositioned 回填）：本地↔根坐标换算的唯一依据。 */
    var nodeCoords: LayoutCoordinates? = null
    /** 总闸：拖动会话激活期间（且本行不是被拖行）为 true，手势入口直接吞事件（0.1.9）。 */
    var gesturesBlocked: () -> Boolean = { false }
    /**
     * 横滑开关（0.3.6 批量多选）：false 时横滑手势在判定层被吃掉（不进滑动
     * 状态机、不落位），轻点与竖滑滚动不受影响。只加这一道判定，手势机制
     * 本身（坐标系/落位管道/长按拖动）一概不动。
     */
    var swipeEnabled: () -> Boolean = { true }
}

/**
 * [onSwipeOffset] 是滑动位移的出口：PointerInputScope 是受限挂起作用域，
 * 不能在手势里直接调 Animatable.snapTo（suspend）；改由调用方给一个
 * 同步的 sink（Conflated Channel.trySend），组合层收集协程顺序落位。
 */
private suspend fun PointerInputScope.detectTaskRowGestures(
    handler: TaskRowGestureHandler,
    onSwipeOffset: (Float) -> Unit,
) {
    awaitEachGesture {
        // 总闸（0.1.9）：别的行正在拖动排序时，本行手势整体停用——在 Initial
        // pass 吞掉这根手指的全部事件（先于子节点 clickable 与列表滚动），
        // 不进状态机、不触发点击；让位判定只归拖动会话管。
        if (handler.gesturesBlocked()) {
            var drained = false
            while (!drained) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
                if (event.changes.none { it.pressed }) drained = true
            }
            return@awaitEachGesture
        }
        val down = awaitFirstDown(requireUnconsumed = false)
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var lastDx = 0f
        val slop = viewConfiguration.touchSlop

        // 第一阶段：长按超时前观察移动方向。返回 1=横滑 / 2=竖滑放弃 / 3=已抬手；
        // 超时无结论（null）= 长按成立，进拖动排序。判定只在本阶段发生一次，
        // 进入任一分支后不再翻转。
        val phase = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var result = 3
            var keepGoing = true
            while (keepGoing) {
                val change: PointerInputChange? =
                    awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    result = 3
                    keepGoing = false
                } else {
                    tracker.addPosition(change.uptimeMillis, change.position)
                    if (!change.pressed) {
                        result = 3
                        keepGoing = false
                    } else {
                        lastDx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (abs(lastDx) > slop || abs(dy) > slop) {
                            result = if (abs(lastDx) >= abs(dy)) 1 else 2
                            keepGoing = false
                        }
                    }
                }
            }
            result
        }

        when (phase) {
            null -> {
                // 长按成立：全程换算到根坐标（0.1.9 修 A）。抓握偏移 = down 点
                // 根 Y − 手势节点根 Y（即指针在行内的相对 Y，与 down.position.y
                // 在无变换时相等，但经 localToRoot 换算后对祖先变换免疫）；
                // 拾起瞬间浮层顶 = 指针根 Y − 抓握偏移 = 行顶根 Y，偏移为零。
                val coords = handler.nodeCoords
                val downRootY = coords?.localToRoot(down.position)?.y ?: down.position.y
                val nodeTopRootY = coords?.positionInRoot()?.y ?: 0f
                handler.onDragStart(downRootY, downRootY - nodeTopRootY)
                // 正常抬手才算落位（0.1.10 审计修）：0.1.9 的 finally 无条件
                // onDragEnd → 来电、系统手势、节点被移除等取消路径也会把半路的
                // target 当落位提交。现区分：循环里见到抬手 = 正常结束；
                // 指针流异常消失 / awaitPointerEvent 抛 CancellationException
                // = 取消，上层只撤会话不写库，兄弟行平滑归位。
                var completedNormally = false
                try {
                    var ended = false
                    while (!ended) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null) break
                        if (!change.pressed) {
                            completedNormally = true
                            ended = true
                        } else {
                            change.consume()
                            handler.onDragMove(
                                coords?.localToRoot(change.position)?.y ?: change.position.y,
                            )
                        }
                    }
                } finally {
                    // 取消时也保证会话收尾，否则会话残留会让列表一直禁滚
                    // （0.1.9 触控自查项）；收尾方式由 completedNormally 决定
                    handler.onDragEnd(completedNormally)
                }
            }
            1 -> {
                if (!handler.swipeEnabled()) {
                    // 横滑禁用（批量多选）：把这根手指剩余事件吃完，不进滑动
                    // 状态机；行不位移、不落位，抬手即结束。
                    var ended = false
                    while (!ended) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) ended = true else change.consume()
                    }
                    return@awaitEachGesture
                }
                handler.onSwipeStart()
                onSwipeOffset(handler.swipeBase() + lastDx)
                var swipeFinished = false
                try {
                    var ended = false
                    while (!ended) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null) break
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (!change.pressed) {
                            ended = true
                            swipeFinished = true
                            handler.onSwipeEnd(tracker.calculateVelocity().x)
                        } else {
                            change.consume()
                            onSwipeOffset(handler.swipeBase() + (change.position.x - down.position.x))
                        }
                    }
                } finally {
                    // 异常取消时以零速度落位，避免 gesturing 残留导致行再也收不起
                    if (!swipeFinished) handler.onSwipeEnd(0f)
                }
            }
            else -> Unit // 2=竖滑（不消费，列表滚动）/ 3=轻点（clickable 处理）
        }
    }
}

/**
 * 长按拖动排序会话（0.1.8 浮层路线；0.1.9 全程根坐标）。
 *
 * 拖动全程数据顺序与列表布局都不变：被拖行在原位留等高空槽（布局静止 →
 * layoutInfo 读数恒定、目标位计算无追赶），真身由 TasksPage 的页面级浮层
 * 按 [pointerRootYPx] 绘制：浮层顶（页面坐标）= 指针根 Y − [grabOffsetYPx]
 * − 页面根 Box 根 Y，只在浮层 offset 布局期读，不经任何动画/弹簧中转。
 * 0.1.9 起指针与抓握偏移都走根坐标（手势节点 localToRoot 上报），不再拿
 * layoutInfo 的列表内容坐标当页面坐标用（0.1.8 拾起上跳约 110dp 的根因）；
 * layoutInfo 只用于目标位计算，换算常数 [layoutOriginRootYPx] 在拾起时用
 * 被拖行自身标定。松手时上层才按 [startIndex]→[targetIndex] 改序并落库。
 * 0.1.10 起改序走 Repo 的同步乐观更新，与本会话 reset 同帧生效（提交无缝化，
 * 见文件头 0.1.10 条）。
 */
@Stable
class TaskReorderSession {
    var draggingId by mutableStateOf<String?>(null)
    var task: QdTask? = null
    var sectionKey: String? = null
    var startIndex: Int = -1
    var targetIndex by mutableIntStateOf(-1)
    var itemHeightPx: Int = 0
    /** 抓握偏移：down 点在被拖行内的相对 Y（根坐标之差，px）。 */
    var grabOffsetYPx: Float = 0f
    /** 标定常数：layoutInfo 内容坐标 → 根坐标的 Y 平移（拾起时 = 行顶根 Y − info.offset）。 */
    var layoutOriginRootYPx: Float = 0f
    var orderSnapshot: List<String> = emptyList()

    /**
     * 拖成子任务（0.3.6）：快照里被排除在外的被拖任务子孙 id。嵌套模式下
     * 子孙行在拖动期间不渲染（整支「收进」被拖行），快照与渲染同集，
     * 下标数学才成立；提交守卫校验分组完整性时也要把这集减掉再比。
     */
    var excludedDescendantIds: Set<String> = emptySet()

    /**
     * 当前命中的嵌套落点行 id（0.3.6）：浮层中心压在某行身上且重叠过阈值时
     * 置位，松手即把被拖任务挂到它名下；null = 普通行间落位（排序/换层）。
     * 防环由上层保证：子孙行不在快照里，天然命不中；自身是占位槽，也跳过。
     */
    var nestTargetId: String? by mutableStateOf(null)

    /** 手指根 Y（px）：只在浮层 offset 布局期与目标位计算时读，不进组合。 */
    val pointerRootYPx = mutableFloatStateOf(0f)

    val active: Boolean get() = draggingId != null

    /** 兄弟行让位位移（px）：位于原位与目标位之间的行，朝原位方向让出一个身位。 */
    fun siblingDisplacement(index: Int, spacingPx: Float): Float {
        if (!active || startIndex < 0 || targetIndex < 0 || itemHeightPx == 0) return 0f
        val shift = itemHeightPx + spacingPx
        return when {
            startIndex < targetIndex && index in (startIndex + 1)..targetIndex -> -shift
            startIndex > targetIndex && index in targetIndex until startIndex -> shift
            else -> 0f
        }
    }

    fun reset() {
        draggingId = null
        task = null
        sectionKey = null
        startIndex = -1
        targetIndex = -1
        itemHeightPx = 0
        grabOffsetYPx = 0f
        layoutOriginRootYPx = 0f
        orderSnapshot = emptyList()
        excludedDescendantIds = emptySet()
        nestTargetId = null
        pointerRootYPx.value = 0f
    }
}

@Composable
fun SwipeTaskRow(
    task: QdTask,
    list: QdList?,
    tags: List<QdTag>,
    isOpen: Boolean,
    onOpenRequest: () -> Unit,
    onCloseRequest: () -> Unit,
    onAction: (String) -> Unit,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
    isPlaceholder: Boolean,
    placeholderHeightPx: Int,
    siblingDisplacementPx: Float,
    /**
     * 提交帧标记（0.1.10）：拖动改序提交的那一帧为 true。此时让位位移归 0 是
     * 「新布局已等价吸收位移」而不是「动画归位」。0.1.10 靠效应里 snapTo 瞬时
     * 清零防重放；0.1.11 起视觉清零改由 layoutAbsorbed 在布局期保证（snapTo
     * 晚一帧会让被挤行在提交帧多出一格偏移、向下闪一帧），snapTo 只作退休。
     */
    siblingSnap: Boolean = false,
    /** 总闸（0.1.9）：有拖动会话在进行且本行不是被拖行时为 true，本行手势整体停用。 */
    dragGateClosed: Boolean,
    onDragStart: (Float, Float) -> Unit,
    onDragMove: (Float) -> Unit,
    onDragEnd: () -> Unit,
    /** 拖动被系统取消时的收尾（不提交落位）；默认与正常结束相同以兼容旧调用（0.1.10）。 */
    onDragCancel: () -> Unit = onDragEnd,
    modifier: Modifier = Modifier,
    /** 关联课程小标签（0.2.0）：仅透传给内层 TaskRow 渲染，不参与手势。 */
    courseName: String? = null,
    courseColor: Color? = null,
    /** 横滑开关（0.3.6 批量多选时关）：只透传给手势判定层，滑动机制不动。 */
    swipeEnabled: Boolean = true,
    /** 嵌套落点高亮（0.3.6）：本行正被拖行压住、松手将成其父任务时画主色描边。 */
    nestHighlighted: Boolean = false,
    /** 批量多选态（0.3.6）：null = 不在多选模式；非 null = 本行是否已选中。 */
    batchSelected: Boolean? = null,
    /** 子任务计数与展开（0.3.6）：仅透传给内层 TaskRow 渲染，不参与手势。 */
    childDone: Int = 0,
    childTotal: Int = 0,
    childExpanded: Boolean = false,
    onToggleChildExpand: (() -> Unit)? = null,
    /** 刚新建的任务（0.5.0 极简场景 6）：仅透传给内层 TaskRow，不参与手势。 */
    freshEntry: Boolean = false,
) {
    val rightActions = QingdanSwipeSettings.rightActions
    val leftActions = QingdanSwipeSettings.leftActions
    val density = LocalDensity.current
    // 每钮占位 54dp（46 圆 + 8 间距），两侧再各留一点呼吸
    val rightReveal = if (rightActions.isEmpty()) 0f else with(density) { (16 + rightActions.size * 54).dp.toPx() }
    val leftReveal = if (leftActions.isEmpty()) 0f else with(density) { (16 + leftActions.size * 54).dp.toPx() }

    val offsetX = remember(task.id) { Animatable(0f) }
    // 滑动落位管道（组合层收集）：手势只 trySend 最新目标位（Conflated：
    // 未被消费的旧值直接被新值覆盖，不排队、不回放），这里单个协程顺序
    // snapTo——最终位必达、snapTo 之间不互相取消（0.1.7 每事件 launch+cancel
    // 丢位的问题在此结构上不存在；PointerInputScope 是受限挂起作用域且
    // 本工程 CMP 版本不带 CoroutineScope，故收集器只能放组合层）。
    val swipeSink = remember(task.id) { Channel<Float>(Channel.CONFLATED) }
    LaunchedEffect(task.id) {
        for (value in swipeSink) offsetX.snapTo(value)
    }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var gesturing by remember(task.id) { mutableStateOf(false) }
    var dragBase by remember(task.id) { mutableFloatStateOf(0f) }

    // Animatable 边界即两侧露宽：snapTo 自动夹紧，手势里不用再 coerce
    LaunchedEffect(leftReveal, rightReveal) {
        offsetX.updateBounds(-leftReveal, rightReveal)
    }

    // 兄弟行让位动画（本行不是被拖行、但同组有人在拖时才非 0）
    val siblingAnim = remember(task.id) { Animatable(0f) }
    // 布局吸收标记（0.1.11）：提交后本行的新布局位置已把让位位移等价吸收时
    // 为 true，三处 graphicsLayer 读到 true 即把平移按 0 画。置位时机不在
    // LaunchedEffect 里，而在本行最外层 Box 的 onGloballyPositioned（布局期
    // 触发、早于本帧绘制，见下方外层 Box 处）——0.1.10 只靠这里的 snapTo
    // 清零，效应协程在提交帧绘制之后才执行，清零晚了整整一帧：提交帧画出
    // 「新布局 + 残留让位偏移」，被挤行向下闪一帧（详见 BUILD-NOTES 0.1.11）。
    var layoutAbsorbed by remember(task.id) { mutableStateOf(false) }
    var lastLayoutRootY by remember(task.id) { mutableFloatStateOf(Float.NaN) }
    val displacementState = rememberUpdatedState(siblingDisplacementPx)
    LaunchedEffect(siblingDisplacementPx, siblingSnap) {
        if (siblingDisplacementPx == 0f && siblingSnap) {
            // 提交帧：数据已改序（Repo 乐观更新，与 reset 同批），本行的新布局
            // 位置 = 旧布局 + 让位位移。视觉清零由 layoutAbsorbed 在布局期
            // 保证（与布局换位同帧）；这里 snapTo 只负责把 Animatable 退休，
            // 它何时落地都不影响画面（absorbed 期间绘制不读 Animatable）。
            layoutAbsorbed = true
            siblingAnim.snapTo(0f)
        } else {
            // 让位 / 取消拖动时的平滑归位（目标回 0 时即归位动画）。新的让位
            // 动画开始前复位吸收标记，平移重新由 Animatable 说了算。
            layoutAbsorbed = false
            siblingAnim.animateTo(siblingDisplacementPx, tween(160))
        }
    }

    // 被外部关闭（另一行打开 / 列表滚动 / 点了别处）：不在手势中才动画收起
    LaunchedEffect(isOpen) {
        if (!isOpen && !gesturing && offsetX.value != 0f) {
            offsetX.animateTo(0f, tween(200))
        }
    }

    fun settle(velocityX: Float) {
        val current = offsetX.value
        val anchors = buildList {
            if (leftReveal > 0f) add(-leftReveal)
            add(0f)
            if (rightReveal > 0f) add(rightReveal)
        }
        var target = anchors.minByOrNull { abs(it - current) } ?: 0f
        if (abs(velocityX) > 900f) {
            target = if (velocityX > 0) {
                anchors.filter { it > current + 1f }.minOrNull() ?: target
            } else {
                anchors.filter { it < current - 1f }.maxOrNull() ?: target
            }
        }
        val wasOpen = dragBase != 0f
        scope.launch { offsetX.animateTo(target, tween(220)) }
        if (target != 0f) {
            if (!wasOpen) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onOpenRequest()
        } else {
            onCloseRequest()
        }
    }

    val handler = remember { TaskRowGestureHandler() }
    handler.onSwipeStart = {
        gesturing = true
        dragBase = offsetX.value
        onOpenRequest()
    }
    handler.swipeBase = { dragBase }
    handler.onSwipeEnd = { velocityX ->
        gesturing = false
        settle(velocityX)
    }
    handler.onDragStart = { pointerRootY, grabOffsetY ->
        // 排序前先把本行滑动收起
        if (offsetX.value != 0f) {
            scope.launch { offsetX.animateTo(0f, tween(150)) }
            onCloseRequest()
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onDragStart(pointerRootY, grabOffsetY)
    }
    handler.onDragMove = onDragMove
    handler.onDragEnd = { completedNormally ->
        if (completedNormally) onDragEnd() else onDragCancel()
    }
    handler.gesturesBlocked = { dragGateClosed }
    handler.swipeEnabled = { swipeEnabled }

    // 前景垫底色：与页面背景渐变的中段色一致（壳层 QingdanShell 的 bgColors），
    // 卡面半透明粉彩盖在它上面与直接盖在渐变上观感一致，但整体完全不透明，
    // 动作钮只随内容层平移被揭开，不会透出。
    val pageBase = if (NexioTheme.isDark) Color(0xFF131318) else Color(0xFFEFF0EE)

    Box(
        modifier
            .fillMaxWidth()
            // 布局吸收的触发点（0.1.11）：本节点链上没有任何平移（让位/滑动
            // 平移都在内层），positionInRoot 是纯布局位置。提交帧 LazyColumn
            // 把本行放到新槽位时，本回调在本帧布局期（绘制之前）触发：本行
            // 还带着让位平移（siblingAnim != 0）且已无让位目标（改序后
            // displacement 归 0），说明新布局已把位移等价吸收——同步置
            // layoutAbsorbed，本帧绘制即按 0 画，与布局换位严格同帧，不再
            // 等 LaunchedEffect 的 snapTo（它晚一帧，0.1.10 被挤行就闪那一帧）。
            // 取消拖动时布局不跳变，不会误触发，仍走 tween 归位。
            .onGloballyPositioned { coords ->
                val y = coords.positionInRoot().y
                val prev = lastLayoutRootY
                lastLayoutRootY = y
                if (!prev.isNaN() && y != prev &&
                    siblingAnim.value != 0f && displacementState.value == 0f
                ) {
                    layoutAbsorbed = true
                }
            },
    ) {
        // 右滑露出：左侧动作钮。静态绘制在内容层之下，尺寸恒定，
        // 显现只靠内容层平移揭开（0.1.8 起不再用 alpha/scale 驱动显现）。
        // 让位平移与卡片同值（0.1.9 修 B）：兄弟行被让位动画移走时动作钮
        // 必须同行移动，否则卡片移开、动作钮原地裸露像被滑开。
        // 占位状态不画动作钮（0.1.10）：空槽已改透明（见下），再画钮会让
        // 被拖行自己的两排钮在空槽里裸露。
        if (!isPlaceholder && rightActions.isNotEmpty()) {
            Row(
                Modifier
                    .align(Alignment.CenterStart)
                    .graphicsLayer { translationY = if (layoutAbsorbed) 0f else siblingAnim.value }
                    .padding(start = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rightActions.forEach { action ->
                    SwipeActionButton(action, task) { onAction(action) }
                }
            }
        }
        // 左滑露出：右侧动作钮（同上，让位平移同值；占位状态同样不画）
        if (!isPlaceholder && leftActions.isNotEmpty()) {
            Row(
                Modifier
                    .align(Alignment.CenterEnd)
                    .graphicsLayer { translationY = if (layoutAbsorbed) 0f else siblingAnim.value }
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leftActions.forEach { action ->
                    SwipeActionButton(action, task) { onAction(action) }
                }
            }
        }
        // 手势节点：链上只有 fillMaxWidth + pointerInput，没有任何动态变换，
        // 坐标系全程恒定（0.1.8 的关键修复，见文件头根因说明）。
        // onGloballyPositioned 回填节点坐标供拖动时换算根坐标（0.1.9）；
        // 它只读布局结果、不引入变换，不影响上面的恒定性。
        Box(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { handler.nodeCoords = it }
                .pointerInput(task.id) {
                    detectTaskRowGestures(handler) { target -> swipeSink.trySend(target) }
                },
        ) {
            // 视觉层：在手势节点内侧（pointerInput 下游），位移在此处应用，
            // 不回污染手势坐标。滑动平移走 offset（布局期读），兄弟行让位
            // 走 graphicsLayer（绘制期读），两者都不触发本行重组。
            Box(
                Modifier
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .graphicsLayer { translationY = if (layoutAbsorbed) 0f else siblingAnim.value }
                    // 占位状态不铺底色（0.1.10 修黑块）：0.1.9 时空槽照常画
                    // continuousSurface(pageBase) 不透明填充（深色模式 pageBase
                    // = #131318 近黑），且本行在 LazyColumn 里绘制顺序靠后，
                    // 正好整块盖住被让位平移挤进本槽位的兄弟行卡片，看起来像
                    // 一层黑色遮罩。空槽只保留高度、完全透明，透出页面背景。
                    .then(
                        if (isPlaceholder) {
                            Modifier
                        } else if (AppStyleSettings.isMinimal()) {
                            // 极简（0.5.0）：行底衬 = 页面纯色（行靠分隔线
                            // 分区、无卡面），滑动时露钮区与页面同底。
                            Modifier.background(NexioTheme.colorScheme.background)
                        } else {
                            Modifier.continuousSurface(pageBase, 20.dp)
                        },
                    )
                    // 嵌套落点 / 批量选中描边（0.3.6）：纯绘制层加框，不碰手势
                    // 与位移链；圆角与卡片底衬同取 20dp 近似对齐。
                    .then(
                        if (!isPlaceholder && (nestHighlighted || batchSelected == true)) {
                            Modifier.border(
                                2.dp,
                                NexioTheme.colorScheme.primary,
                                // 极简（0.5.0）：描边角收敛到形状刻度 4dp。
                                RoundedCornerShape(
                                    if (AppStyleSettings.isMinimal()) 4.dp else 20.dp,
                                ),
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                if (isPlaceholder) {
                    // 拖动排序中：真身在页面级浮层里，这里只留等高空槽，
                    // 本行布局尺寸与静止时一致（高度由会话记录的 itemHeightPx 撑住）。
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(with(density) { placeholderHeightPx.toDp() }),
                    )
                } else {
                    TaskRow(
                        task = task,
                        list = list,
                        tags = tags,
                        onToggleDone = onToggleDone,
                        onClick = onClick,
                        courseName = courseName,
                        courseColor = courseColor,
                        childDone = childDone,
                        childTotal = childTotal,
                        childExpanded = childExpanded,
                        onToggleChildExpand = onToggleChildExpand,
                        freshEntry = freshEntry,
                    )
                }
            }
        }
        // 批量多选角标（0.3.6）：右上角小圆标，已选 = 主色底白勾，未选 = 描边空心。
        // 纯绘制、无手势（点选走整行 clickable），不进手势节点。
        if (batchSelected != null && !isPlaceholder) {
            val scheme = NexioTheme.colorScheme
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (batchSelected) scheme.primary else scheme.surfaceContainerHigh)
                    .border(
                        1.5.dp,
                        if (batchSelected) scheme.primary else scheme.onSurfaceVariantSummary,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (batchSelected) {
                    Text(
                        "✓",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimary,
                    )
                }
            }
        }
        // 露钮点击命中层（0.3.2 修，真机实测露钮点不动）：两排动作钮画在手势
        // 节点之下，而手势节点 fillMaxWidth 盖满整行（含露钮条），每次按下都
        // 先进它的 awaitEachGesture 状态机，下层按钮的 clickable 拿不到完整
        // 点击。修法不动手势层本身：行滑开落位后（isOpen 且不在手势中），在
        // 最上层按与可见钮相同的位置/尺寸补一层透明命中盒，点中直接走
        // onAction。未打开/手势中/占位/他人拖动期间不渲染——点行本体收起、
        // 滑回收起、长按拖动、删除撤销等既有路径一律不受影响。
        if (isOpen && !gesturing && !isPlaceholder && !dragGateClosed) {
            if (rightActions.isNotEmpty()) {
                Row(
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rightActions.forEach { action ->
                        Box(
                            Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .clickable { onAction(action) },
                        )
                    }
                }
            }
            if (leftActions.isNotEmpty()) {
                Row(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    leftActions.forEach { action ->
                        Box(
                            Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .clickable { onAction(action) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeActionButton(action: String, task: QdTask, onClick: () -> Unit) {
    // 极简（0.5.0，规格 §3.5）：露钮收敛为 ink 实心圆 + 白图标，语义色
    // 只留删除一处用强调红（§2.1 红白名单）；尺寸/位置零改动（热区不缩）。
    if (AppStyleSettings.isMinimal()) {
        val scheme = NexioTheme.colorScheme
        // 0.5.5：极简分支内的图标造型换线框图标集（白描边绘在 ink 圆上，
        // tint = background 白口径不变）；玻璃分支的填充图标不动。
        val icon = when (action) {
            QingdanSwipeSettings.ACTION_DONE -> com.haooz.nexioui.icon.MinimalIcons.Check
            QingdanSwipeSettings.ACTION_PIN ->
                if (task.pinned) com.haooz.nexioui.icon.MinimalIcons.Unpin else com.haooz.nexioui.icon.MinimalIcons.Pin
            QingdanSwipeSettings.ACTION_DATE -> com.haooz.nexioui.icon.MinimalIcons.Schedule
            QingdanSwipeSettings.ACTION_MOVE -> com.haooz.nexioui.icon.MinimalIcons.MoveToList
            QingdanSwipeSettings.ACTION_DELETE -> com.haooz.nexioui.icon.MinimalIcons.Delete
            else -> com.haooz.nexioui.icon.MinimalIcons.Check
        }
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(
                    if (action == QingdanSwipeSettings.ACTION_DELETE) {
                        scheme.error
                    } else {
                        scheme.onSurface
                    },
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = icon,
                contentDescription = QingdanSwipeSettings.pool.firstOrNull { it.first == action }?.second,
                modifier = Modifier.size(21.dp),
                colorFilter = ColorFilter.tint(
                    if (action == QingdanSwipeSettings.ACTION_DELETE) {
                        scheme.onPrimary
                    } else {
                        scheme.background
                    },
                ),
            )
        }
        return
    }
    val (color, icon) = when (action) {
        QingdanSwipeSettings.ACTION_DONE ->
            Color(0xFF3E9B4F) to NexioIcons.Ok
        QingdanSwipeSettings.ACTION_PIN ->
            Color(0xFFF76B15) to if (task.pinned) NexioIcons.Unpin else NexioIcons.Pin
        QingdanSwipeSettings.ACTION_DATE ->
            Color(0xFFF76B15) to NexioIcons.Months
        QingdanSwipeSettings.ACTION_MOVE ->
            Color(0xFF3482FF) to NexioIcons.MoveFile
        QingdanSwipeSettings.ACTION_DELETE ->
            Color(0xFFE5484D) to NexioIcons.Delete
        else -> Color.Gray to NexioIcons.Ok
    }
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = QingdanSwipeSettings.pool.firstOrNull { it.first == action }?.second,
            modifier = Modifier.size(21.dp),
            colorFilter = ColorFilter.tint(Color.White),
        )
    }
}

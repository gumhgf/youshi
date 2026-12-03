package com.haooz.chedule.ui.qingdan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 底栏二级菜单里一个清单项的快照（id / 名称 / 未完成数）。 */
data class QingdanMenuListEntry(
    val id: String,
    val name: String,
    val openCount: Int,
)

/**
 * 平板清单二级导航的一条（0.3.3 发布，0.5.6 改由 rail 右侧飞出面板渲染）：
 * 清单页体把「智能视图 + 全部清单 + 管理入口」拼成现成条目发布到桥上，
 * 飞出面板只负责渲染与回传点选，过滤语义（[filter] 的取值约定）仍由清单
 * 侧定义，面板不解释。
 * [icon] 是条目图标的语义键，面板侧映射到具体图标资源：
 * inbox / all / today / tomorrow / week / list / manage。
 */
data class QingdanRailEntry(
    /** 点选后写入 [QingdanMenuBridge.currentFilter] 的值；[isManage] 时无意义。 */
    val filter: String?,
    val label: String,
    val openCount: Int,
    val icon: String,
    /** 非空 = 本条起一个新分组小节，值为小节标题。 */
    val sectionTitle: String? = null,
    /** true = 「管理清单」入口：走 requestManageLists()，不写过滤状态。 */
    val isManage: Boolean = false,
)

/**
 * 清单页签内容（androidApp 装配）与原宿主底栏二级菜单（ui-shared）之间的数据桥。
 *
 * ui-shared 不能反向依赖 androidApp 的 QingdanRepo，所以清单侧把菜单需要的
 * 快照（清单列表、当前过滤）与动作请求（新建任务 / 管理清单）经这个单例传递：
 * - 清单页签内容组合时用 SideEffect 持续写入 [lists] 快照；
 * - [currentFilter] 是过滤状态的唯一持有者：菜单点选直接写它，页签内容直接读它，
 *   两侧天然同步，也不存在页签未组合时点选丢失的问题；
 * - 跨页签动作（在今日页菜单里点「新建任务」）走待处理标志：菜单置位标志并
 *   切到清单页签，页签内容用 LaunchedEffect(标志) 消费（置位即执行并清位）。
 *   标志在内容首次组合时也会被 LaunchedEffect 读到，所以「内容从未组合过、
 *   切过去才第一次组合」时请求不丢；消费后清位，重组不会重复触发。
 */
object QingdanMenuBridge {

    /** 菜单渲染用的清单快照（页签内容维护）。 */
    var lists: List<QingdanMenuListEntry> by mutableStateOf(emptyList())

    /** 当前清单过滤（null = 全部任务）。 */
    var currentFilter: String? by mutableStateOf(null)

    /**
     * 清单页列表滚动中（0.5.0）：清单页体经 TasksPage 的滚动回调维护，
     * 宿主两份采样层重录谓词（liquidGlassMustRecord / chromeBarMustRecord）
     * 读它决定清单内容层要不要跟录——与今日页的 todayListScrollInProgress 同款。
     */
    var listScrollInProgress: Boolean by mutableStateOf(false)

    /** 平板清单二级导航条目（0.3.3），清单页体组合时维护（见页体 SideEffect）；0.5.6 起由飞出面板消费。 */
    var railEntries: List<QingdanRailEntry> by mutableStateOf(emptyList())

    /** 「新建任务」待处理标志：菜单置位，清单页签内容消费后清位。 */
    var newTaskPending: Boolean by mutableStateOf(false)

    /** 「管理清单」待处理标志：菜单置位，清单页签内容消费后清位。 */
    var manageListsPending: Boolean by mutableStateOf(false)

    fun requestNewTask() {
        newTaskPending = true
    }

    // ── 0.4.7：语音添加 ─────────────────────────────────────
    // [newTaskPrefillTitle] 是 [newTaskPending] 的可选伴随载荷：语音
    // 识别结果先落这里，清单页体消费 newTaskPending 时一并读走并清空，
    // 透传给编辑器作初始标题。requestNewTask() 的既有语义不变——
    // 不经 requestNewTaskWithTitle 的新建，预填恒为 null。

    /** 带标题预填的新建请求载荷：置位方写、清单页体消费后清位。 */
    var newTaskPrefillTitle: String? by mutableStateOf(null)

    fun requestNewTaskWithTitle(title: String) {
        newTaskPrefillTitle = title
        newTaskPending = true
    }

    /**
     * 「语音新建」待处理标志：二级菜单 / 通知动作置位，清单页体消费
     * 后调起系统语音识别；识别结果再走 [requestNewTaskWithTitle]。
     * 识别的调起只能在 androidApp 侧做（系统 Activity 契约），桥只传请求。
     */
    var voiceNewTaskPending: Boolean by mutableStateOf(false)

    fun requestVoiceNewTask() {
        voiceNewTaskPending = true
    }

    fun requestManageLists() {
        manageListsPending = true
    }

    // ── 课节级联动（0.3.4 备注融合）────────────────────────────
    // 原版课程详情页（ui-shared）的备注区下方经 [courseSessionContent] 槽位
    // 渲染清单侧的「这节课的待办」块（装配在 androidApp 的 MainActivity）。
    // 块里的两个动作都跨页签：先关详情页、再经 TabletNavSideState.pendingMainTab
    // 切到清单页（页号 1，0.3.3 起两形态一致），请求本身走下面的待处理状态，
    // 由清单页体 LaunchedEffect 消费（同 newTaskPending 的不丢/不重复口径）。

    /** 详情页备注区下方的「这节课待办」槽位：(courseId, week, 关详情页动作)。 */
    var courseSessionContent: (@Composable (String, Int, () -> Unit) -> Unit)? by mutableStateOf(null)

    /** 「新建关联任务」请求：到清单页打开新建编辑器并预置该课节关联。 */
    var sessionTaskRequest: SessionTaskRequest? by mutableStateOf(null)

    /** 「编辑已有任务」请求：到清单页打开该任务的编辑器。 */
    var editTaskRequest: String? by mutableStateOf(null)

    fun requestNewSessionTask(courseId: String, week: Int) {
        sessionTaskRequest = SessionTaskRequest(courseId, week)
    }

    fun requestEditTask(taskId: String) {
        editTaskRequest = taskId
    }

    // ── 0.4.0：视图页请求 / 专注关联任务 ─────────────────────
    // 二级菜单（ui-shared）点「看板/四象限/时间线」时置位 [viewRequest]，
    // 清单页体（androidApp，持有 router）用 LaunchedEffect 消费并 navigate。
    // 取值：quadrant / kanban / timeline。

    /** 视图页待打开请求：菜单置位，清单页体消费后清位。 */
    var viewRequest: String? by mutableStateOf(null)

    fun requestView(kind: String) {
        viewRequest = kind
    }

    // ── 0.4.1：底栏页签上滑动作请求 ─────────────────────────
    // 上滑手势（ui-shared）置位下面两个标志并切到清单页签，清单页体 /
    // 任务页用 LaunchedEffect 消费（同 newTaskPending 的不丢/不重复口径）。

    /** 「打开清单搜索」待处理标志：手势置位，任务页消费后清位并浮现搜索框。 */
    var searchPending: Boolean by mutableStateOf(false)

    /** 「打开视图与筛选」待处理标志：手势置位，清单页体消费后清位并打开切换面板。 */
    var switcherPending: Boolean by mutableStateOf(false)

    fun requestSearch() {
        searchPending = true
    }

    fun requestSwitcher() {
        switcherPending = true
    }

    /**
     * 专注关联任务：提醒通知「专注」动作 / 编辑页专注入口置位，专注页读到后
     * 本轮计时记到该任务名下（专注记录落库用），专注页消费后清位。
     */
    var focusTaskId: String? by mutableStateOf(null)

    /** 课节定位：课程 id + 周次（星期/节次由课程本身决定）。 */
    data class SessionTaskRequest(
        val courseId: String,
        val week: Int,
    )
}

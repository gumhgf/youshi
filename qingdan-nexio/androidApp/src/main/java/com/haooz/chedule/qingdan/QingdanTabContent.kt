package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Add
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ListView
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.navigationback.NavigationBackHandlerFor
import com.haooz.nexioui.window.isTabletWidth
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.data.model.Course
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.LocalAppRouter
import kotlinx.coroutines.delay
import com.haooz.chedule.ui.components.LocalPageStartPadding
import com.haooz.chedule.ui.qingdan.QingdanMenuBridge
import com.haooz.chedule.ui.utils.AppStyleSettings
import com.haooz.chedule.ui.qingdan.QingdanMenuListEntry
import com.haooz.chedule.ui.qingdan.QingdanRailEntry

/**
 * 清单主 tab 页体（0.3.0 搬家步骤 2）：经 CourseScheduleApp 的 qingdanTabContent
 * 槽位装进原宿主 pager 第 1 页，替代自研壳的清单页。
 *
 * 与壳版的行为对齐点：
 * - 顶栏走原版口径（ProgressiveBlurTopBar + CollapsibleTopAppBar），标题「清单」，
 *   右侧加号开新建；列表滚动喂同一份 SharedScrollBehavior；
 * - 过滤状态不在本地持有，直接读写 [QingdanMenuBridge.currentFilter]——底栏
 *   二级菜单点选清单即过滤，页内清除即菜单注记同步；
 * - 清单快照经 remember 计算 + LaunchedEffect 同步给菜单桥（菜单在宿主侧渲染，拿不到 Repo）；
 * - 跨页签请求（今日页菜单「新建任务」、本页菜单「管理清单」）走桥的待处理
 *   标志，本页 LaunchedEffect 读到即执行并清位，首次组合也不丢、重组不重复；
 * - 编辑弹窗 [TaskEditSheet] 组合在本页子树内、宿主 Scaffold 之下，走
 *   DialogLayout 挂根 NexioPopupHost（盖住底栏），与壳版的唯一差别正是层级；
 * - 「管理清单」是页内浮层（全屏盖住任务页 + 自带顶栏），返回键由本页注册的
 *   handler 先消费（注册晚于宿主分级返回，优先级更高）。
 */
@Composable
fun QingdanTabContent(
    repo: QingdanRepo,
    courses: List<Course>,
    backdrop: GlassBackdrop,
    /** A 根治：宿主下发的「内容区录制修饰符」（layerBackdrop(qingdanContentBackdrop)）。只套在任务内容区，不含顶栏。 */
    contentRecordModifier: Modifier = Modifier,
) {
    val tasks by repo.tasks.collectAsState()
    val lists by repo.lists.collectAsState()
    val tags by repo.tags.collectAsState()
    val folders by repo.folders.collectAsState()
    val router = LocalAppRouter.current
    val scheme = NexioTheme.colorScheme

    // 菜单桥快照：清单项 + 未完成数，供宿主底栏二级菜单渲染。
    // 0.4.5：计数与条目构建改 remember 只在 tasks/lists/日期变化时重算，写桥走
    // LaunchedEffect 快照键触发——此前是 SideEffect，每次重组（含切页两次重组）
    // 都全量 count 扫描，与清单页管线同帧叠加（掉帧调查②）。
    val bridgeToday = java.time.LocalDate.now()
    val menuListsSnapshot = remember(tasks, lists) {
        lists.map { list ->
            QingdanMenuListEntry(
                id = list.id,
                name = list.name,
                openCount = tasks.count { it.listId == list.id && !it.done },
            )
        }
    }
    // 0.3.3：平板 rail 展开态二级条目（智能视图 + 全部清单 + 管理入口），
    // 与切换面板同结构、同计数口径（只数未完成）。收集箱按全应用既有约定
    // 取清单首项（种子清单、编辑器默认清单同口径），其余清单进「全部清单」组。
    val railEntriesSnapshot = remember(tasks, lists, bridgeToday) {
        val today = bridgeToday
        val inbox = lists.firstOrNull()
        val restLists = if (inbox != null) lists.drop(1) else lists
        buildList {
            if (inbox != null) {
                add(
                    QingdanRailEntry(
                        filter = inbox.id,
                        label = inbox.name,
                        openCount = tasks.count { it.listId == inbox.id && !it.done },
                        icon = "inbox",
                        sectionTitle = "智能视图",
                    )
                )
            }
            add(
                QingdanRailEntry(
                    filter = null,
                    label = "全部任务",
                    openCount = tasks.count { !it.done },
                    icon = "all",
                    sectionTitle = if (inbox == null) "智能视图" else null,
                )
            )
            QdTimeView.all.forEach { (view, label) ->
                add(
                    QingdanRailEntry(
                        filter = view,
                        label = label,
                        openCount = tasks.count {
                            !it.done && QdTimeView.contains(it, view, today)
                        },
                        icon = when (view) {
                            QdTimeView.TODAY -> "today"
                            QdTimeView.TOMORROW -> "tomorrow"
                            else -> "week"
                        },
                    )
                )
            }
            restLists.forEachIndexed { index, list ->
                add(
                    QingdanRailEntry(
                        filter = list.id,
                        label = list.name,
                        openCount = tasks.count { it.listId == list.id && !it.done },
                        icon = "list",
                        sectionTitle = if (index == 0) "全部清单" else null,
                    )
                )
            }
            add(
                QingdanRailEntry(
                    filter = null,
                    label = "管理清单",
                    openCount = 0,
                    icon = "manage",
                    sectionTitle = if (restLists.isEmpty()) "全部清单" else null,
                    isManage = true,
                )
            )
        }
    }
    LaunchedEffect(menuListsSnapshot, railEntriesSnapshot) {
        QingdanMenuBridge.lists = menuListsSnapshot
        QingdanMenuBridge.railEntries = railEntriesSnapshot
    }

    // 编辑器状态（与壳版同构：editingTask 为 null 表示新建）
    var editorOpen by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<QdTask?>(null) }
    fun openEditor(task: QdTask?) {
        editingTask = task
        editorOpen = true
    }

    // 标题预填（0.4.7）：语音识别结果经桥的 newTaskPrefillTitle 随新建
    // 请求一起到，只对紧接着的这一次新建生效，编辑器关掉即清（与课节
    // 预置同一口径，防下次普通新建串味）。
    var presetTitle by remember { mutableStateOf<String?>(null) }

    // 跨页签请求消费：菜单置位待处理标志，本页 LaunchedEffect 读到即执行并清位。
    // 首次组合时 LaunchedEffect 也会以当前值跑一次，切页过来才第一次组合时
    // 请求不丢；清位后重组不会重复触发。
    LaunchedEffect(QingdanMenuBridge.newTaskPending) {
        if (QingdanMenuBridge.newTaskPending) {
            QingdanMenuBridge.newTaskPending = false
            presetTitle = QingdanMenuBridge.newTaskPrefillTitle
            QingdanMenuBridge.newTaskPrefillTitle = null
            openEditor(null)
        }
    }

    // 语音新建消费（0.4.7）：二级菜单 / 常驻通知「语音添加」经桥置位，
    // 本页调起系统语音识别（识别在系统界面完成，不申请录音权限）；
    // 识别结果走带标题预填的新建通道打开编辑器，取消 / 无结果静默
    // 回到原界面、不留空编辑面板；设备无识别服务时 toast 提示。
    val tabContext = LocalContext.current
    val speechLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        QdSpeechContract(),
    ) { text ->
        if (!text.isNullOrBlank()) {
            QingdanMenuBridge.requestNewTaskWithTitle(text)
        }
    }
    LaunchedEffect(QingdanMenuBridge.voiceNewTaskPending) {
        if (QingdanMenuBridge.voiceNewTaskPending) {
            QingdanMenuBridge.voiceNewTaskPending = false
            if (QdSpeech.isAvailable(tabContext)) {
                runCatching { speechLauncher.launch(Unit) }
                    .onFailure {
                        com.haooz.chedule.data.platform.showToast("语音识别调起失败", false)
                    }
            } else {
                com.haooz.chedule.data.platform.showToast("本机没有可用的语音识别服务", false)
            }
        }
    }

    // 课节联动请求（0.3.4 备注融合）：从课程详情页跳来——新建预置该课节
    // 关联（类型默认作业），或直接打开某个已关联任务的编辑器。预置只对
    // 紧接着的这一次新建生效，编辑器关掉即清（presetActive 落位），
    // 之后点「＋」新建不会串味。
    var presetActive by remember { mutableStateOf(false) }
    var presetCourseId by remember { mutableStateOf<String?>(null) }
    var presetLinkType by remember { mutableStateOf<String?>(null) }
    var presetSessions by remember { mutableStateOf<List<QdTaskSession>>(emptyList()) }
    // 课节截止默认（0.6.0）：请求消费时按设置算好，随预置一并透传编辑器
    var presetDueDate by remember { mutableStateOf<java.time.LocalDate?>(null) }
    var presetDueTime by remember { mutableStateOf<Int?>(null) }
    val courseRepoForSessionDue = remember {
        runCatching { com.haooz.chedule.data.repo.CourseRepository() }.getOrNull()
    }
    fun clearPreset() {
        presetActive = false
        presetCourseId = null
        presetLinkType = null
        presetSessions = emptyList()
        presetDueDate = null
        presetDueTime = null
    }
    LaunchedEffect(QingdanMenuBridge.sessionTaskRequest) {
        val req = QingdanMenuBridge.sessionTaskRequest
        if (req != null) {
            QingdanMenuBridge.sessionTaskRequest = null
            val course = courses.firstOrNull { it.id == req.courseId }
            presetCourseId = req.courseId
            presetLinkType = QdLinkType.HOMEWORK
            presetSessions = if (course != null) {
                listOf(
                    QdTaskSession(
                        taskId = "",
                        courseId = req.courseId,
                        week = req.week,
                        dayOfWeek = course.dayOfWeek,
                        startSection = course.startSection,
                        endSection = course.endSection,
                    ),
                )
            } else {
                emptyList()
            }
            // 课节截止默认（0.6.0）：设置开启且预置恰为单节课时，截止
            // 默认 = 该节课开始时间；整课/多节不设（维持原口径）
            presetDueDate = null
            presetDueTime = null
            if (QdSessionDueSettings.useSessionStart) {
                val session = presetSessions.firstOrNull()
                val repo = courseRepoForSessionDue
                if (session != null && course != null && repo != null) {
                    qdSessionStartDateTime(session, course, repo)?.let { (date, minutes) ->
                        presetDueDate = date
                        presetDueTime = minutes
                    }
                }
            }
            presetActive = true
            editingTask = null
            editorOpen = true
        }
    }
    LaunchedEffect(QingdanMenuBridge.editTaskRequest) {
        val id = QingdanMenuBridge.editTaskRequest
        if (id != null) {
            QingdanMenuBridge.editTaskRequest = null
            tasks.firstOrNull { it.id == id }?.let { openEditor(it) }
        }
    }
    var showLists by remember { mutableStateOf(false) }
    LaunchedEffect(QingdanMenuBridge.manageListsPending) {
        if (QingdanMenuBridge.manageListsPending) {
            QingdanMenuBridge.manageListsPending = false
            showLists = true
        }
    }

    // 标签过滤与视图切换面板（0.3.2）：标签过滤状态本页持有（多选、任一命中）；
    // 切换面板从任务页首行的视图条打开，与长按菜单的清单点选写同一份过滤状态
    var tagFilter by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSwitcher by remember { mutableStateOf(false) }
    // 按课程筛（0.4.0）：联动最后一项——选一门课只看其关联任务（含课节级）
    var courseFilter by remember { mutableStateOf<String?>(null) }

    // 视图页请求消费（0.4.0）：二级菜单点看板/四象限/时间线时桥置位，
    // 本页持有 router，在此 navigate（菜单在 ui-shared、拿不到 router）
    LaunchedEffect(QingdanMenuBridge.viewRequest) {
        val kind = QingdanMenuBridge.viewRequest
        if (kind != null) {
            QingdanMenuBridge.viewRequest = null
            when (kind) {
                "quadrant" -> router.navigate(AppRoute.QingdanQuadrant)
                "kanban" -> router.navigate(AppRoute.QingdanKanban)
                "timeline" -> router.navigate(AppRoute.QingdanTimeline)
            }
        }
    }

    // 底栏上滑「视图与筛选」（0.4.1）：手势经桥置位，本页打开切换面板
    LaunchedEffect(QingdanMenuBridge.switcherPending) {
        if (QingdanMenuBridge.switcherPending) {
            QingdanMenuBridge.switcherPending = false
            showSwitcher = true
        }
    }

    // ── 批量编辑（0.3.6）──
    // 入口在切换面板管理区「批量编辑」行（点选关面板进多选）。状态本页持有：
    // 顶栏批量栏与底部动作条都在本页，TasksPage 只负责行渲染与点选转发。
    // 切视图自动退出（LaunchedEffect 盯 currentFilter）；退出即清选中态。
    var batchMode by remember { mutableStateOf(false) }
    var batchSelection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var batchVisibleIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var batchDateOpen by remember { mutableStateOf(false) }
    var batchListOpen by remember { mutableStateOf(false) }
    var batchPriorityOpen by remember { mutableStateOf(false) }
    /** 批量删除的撤销快照（整批子树、父先于子），与单删同一 4 秒撤销口径。 */
    var batchDeleted by remember { mutableStateOf<List<QdTask>>(emptyList()) }
    fun exitBatch() {
        batchMode = false
        batchSelection = emptySet()
    }
    fun batchDelete() {
        // 快照口径与单删一致：每条选中任务整棵子树，合并去重后按
        // 「祖先代数」排序成全局父先于子，撤销时外键顺序才成立
        val childrenMap = qdChildrenMap(tasks)
        val snapshot = batchSelection.flatMap { id ->
            tasks.firstOrNull { it.id == id }
                ?.let { qdSubtreeParentFirst(childrenMap, it) }
                ?: emptyList()
        }.distinctBy { it.id }
        val byId = snapshot.associateBy { it.id }
        fun generation(task: QdTask): Int {
            var g = 0
            var p = task.parentTaskId
            val seen = mutableSetOf<String>()
            while (p != null && p in byId && seen.add(p)) {
                g++
                p = byId[p]?.parentTaskId
            }
            return g
        }
        batchDeleted = snapshot.sortedBy { generation(it) }
        repo.batchDelete(batchSelection.toList())
        exitBatch()
    }
    LaunchedEffect(batchDeleted) {
        if (batchDeleted.isNotEmpty()) {
            delay(4000)
            batchDeleted = emptyList()
        }
    }
    // 文件夹编辑（0.3.6）：管理浮层里点文件夹组头的「编辑」打开
    var editingFolder by remember { mutableStateOf<QdFolder?>(null) }
    // 当前过滤三态（0.3.2）：null=全部任务 / QdTimeView 保留值=时间视图 / 其余=清单 id
    val currentFilter = QingdanMenuBridge.currentFilter
    val currentList = if (QdTimeView.isView(currentFilter)) null
        else lists.firstOrNull { it.id == currentFilter }
    val viewLabel: String = when {
        currentFilter == null -> "全部任务"
        currentFilter == QdAbandonedView.FILTER -> QdAbandonedView.LABEL
        QdTimeView.isView(currentFilter) -> QdTimeView.label(currentFilter) ?: "全部任务"
        else -> currentList?.name ?: "全部任务"
    }
    // 时间视图未完成计数（与切换面板其他计数同口径：只数未完成）
    val timeViewCounts = remember(tasks, showSwitcher) {
        if (!showSwitcher) emptyMap()
        else {
            val today = java.time.LocalDate.now()
            QdTimeView.all.associate { (view, _) ->
                view to tasks.count { !it.done && QdTimeView.contains(it, view, today) }
            }
        }
    }

    // 清单管理浮层打开时返回先关它（弹窗自带 handler 注册更晚、不受影响）
    NavigationBackHandlerFor(
        enabled = showLists,
        onBackCompleted = { showLists = false },
        onBackCancelled = {},
    )
    // 批量模式下返回先退出多选（0.3.6）
    NavigationBackHandlerFor(
        enabled = batchMode,
        onBackCompleted = { exitBatch() },
        onBackCancelled = {},
    )
    // 切视图自动退出多选（0.3.6）：过滤一变，旧作用域的选中态全部作废
    LaunchedEffect(QingdanMenuBridge.currentFilter) {
        if (batchMode) exitBatch()
    }

    val scrollBehavior = rememberSharedScrollBehavior()
    val isTablet = isTabletWidth()
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.surface),
    ) {
      Box(
        Modifier
            .fillMaxSize()
            // 0.3.3 平板：整页（任务列表 + 顶栏 + 管理浮层）让位 rail 并限宽居中。
            // 手机形态不套任何新修饰符，与 0.3.2.2 逐像素一致（红线）。
            .then(if (isTablet) LocalPageStartPadding.current else Modifier),
      ) {
        QingdanWidthLimited {
          Box(Modifier.fillMaxSize()) {
        // A：只把「内容区」（背景衬底 + TasksPage）录进清单内容层；顶栏 / 批量条 /
        // 全部清单页都在录制层之外，避免顶栏玻璃采到含自身的组合层而自引用成环。
        // 页面底色必须画在录制层**内**（background 排在 record 修饰符之后）：
        // 此前底色只在最外层 Box 上，录制层里 dock 高度处是透明的，玻璃档
        // 底栏采不到像素、没有模糊背景（真机反馈清单页 dock 看不清）。
        Box(Modifier.fillMaxSize().then(contentRecordModifier).background(scheme.surface)) {
        // 清单背景色（0.4.4）：当前清单设了 bg_color 时，页面顶部垫一段
        // 该色的竖向渐变衬底（顶部淡、向下透尽），任务卡与顶栏浮在其上；
        // alpha 克制（亮 0.20 / 暗 0.16），不盖玻璃顶栏。未设背景的清单
        // 与全部任务/时间视图不绘制，与旧版逐像素一致。
        // 极简（0.5.0，规格 §3.12 语义色配额）：背景洗色关闭——清单色在
        // 极简下只许以色点/左色线出现，整页染色出配额。
        (if (AppStyleSettings.isMinimal()) null else currentList?.bgColor)?.let { bg ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(bg).copy(
                                    alpha = if (NexioTheme.isDark) 0.16f else 0.20f,
                                ),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }
        TasksPage(
            repo = repo,
            tasks = tasks,
            lists = lists,
            tags = tags,
            listFilter = QingdanMenuBridge.currentFilter,
            onEditTask = { openEditor(it) },
            topBarScrollBehavior = scrollBehavior,
            courses = courses,
            tagFilter = tagFilter,
            courseFilter = courseFilter,
            // 0.3.4：页内视图条/标签行已删（入口统一到顶栏左钮的合并面板）；
            // 清单主页开启下拉搜索
            searchEnabled = true,
            // 0.5.0：滚动状态写桥，宿主采样层据此跟录清单内容层（底栏材质）。
            onListScrollInProgress = { QingdanMenuBridge.listScrollInProgress = it },
            // 0.3.6 批量多选：行渲染与点选转发，状态在本页
            batchMode = batchMode,
            batchSelection = batchSelection,
            onToggleBatchSelect = { task ->
                batchSelection = if (task.id in batchSelection) {
                    batchSelection - task.id
                } else {
                    batchSelection + task.id
                }
            },
            onBatchVisibleIds = { batchVisibleIds = it },
            onAddTask = { openEditor(null) },
        )
        }
        if (batchMode) {
            // 批量顶栏（0.3.6）：替换常态顶栏——左 ✕ 退出，标题报已选数，
            // 右「全选」作用于当前视图作用域（TasksPage 回报告的可见 id）
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
            ) {
                CollapsibleTopAppBar(
                    title = "已选 ${batchSelection.size} 条",
                    largeTitle = "已选 ${batchSelection.size} 条",
                    showLargeTitle = false,
                    scrollBehavior = scrollBehavior,
                    startAction = { _, _ ->
                        Box(
                            Modifier
                                .padding(start = 12.dp)
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(scheme.surfaceContainerHigh)
                                .clickable { exitBatch() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("✕", fontSize = 15.sp, color = scheme.onSurface)
                        }
                    },
                    endAction = { _, _ ->
                        val allSelected = batchVisibleIds.isNotEmpty() &&
                            batchSelection.containsAll(batchVisibleIds)
                        Box(
                            Modifier
                                .padding(end = 12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(scheme.surfaceContainerHigh)
                                .clickable {
                                    batchSelection = if (allSelected) {
                                        batchSelection - batchVisibleIds.toSet()
                                    } else {
                                        batchSelection + batchVisibleIds
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Text(
                                if (allSelected) "取消全选" else "全选",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                        }
                    },
                )
            }
        } else {
        ProgressiveBlurTopBar(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
        ) {
            CollapsibleTopAppBar(
                // 0.3.2：顶栏标题跟随当前视图（清单名/时间视图名）；左上角视图
                // 入口按钮与右上角「+」对位（第 10 项定稿的主入口），点开切换面板。
                // 0.4.4：当前清单设了图标时标题前带图标
                title = if (currentFilter == null) {
                    "清单"
                } else {
                    currentList?.icon?.takeIf { it.isNotEmpty() }?.let { "$it $viewLabel" } ?: viewLabel
                },
                largeTitle = if (currentFilter == null) {
                    "清单"
                } else {
                    currentList?.icon?.takeIf { it.isNotEmpty() }?.let { "$it $viewLabel" } ?: viewLabel
                },
                showLargeTitle = false,
                // 0.5.4：清单页只有小标题，极简下 opt-in 点阵化（标题含
                // emoji 图标时组件自动退回普通字体，见 DotMatrixText 规则）
                dotMatrixSmallTitle = true,
                scrollBehavior = scrollBehavior,
                startAction = { backdropAlpha, shadowAlpha ->
                    // 0.3.4：过滤生效指示——当前不是「全部任务」或有标签被选中时
                    // 按钮右上角加一个小圆点（仅指示、无文字；页内过滤条已删，
                    // 靠它避免过滤状态完全不可见，清过滤在合并面板里完成）
                    Box {
                        IconButton(
                            onClick = { showSwitcher = true },
                            backdrop = backdrop,
                            icon = if (AppStyleSettings.isMinimal()) {
                                com.haooz.nexioui.icon.MinimalIcons.Tasks
                            } else {
                                NexioIcons.ListView
                            },
                            contentDescription = "切换视图",
                            iconSize = 20.dp,
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                        if (currentFilter != null || tagFilter.isNotEmpty() || courseFilter != null) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 7.dp, end = 7.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(scheme.primary),
                            )
                        }
                    }
                },
                endAction = { backdropAlpha, shadowAlpha ->
                    IconButton(
                        onClick = { openEditor(null) },
                        backdrop = backdrop,
                        icon = if (AppStyleSettings.isMinimal()) {
                            com.haooz.nexioui.icon.MinimalIcons.Add
                        } else {
                            NexioIcons.Add
                        },
                        contentDescription = "新建任务",
                        iconSize = 20.dp,
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                    )
                },
            )
        }
        }

        // 批量底部动作条（0.3.6）：浮在宿主底栏上方（底距与 TasksPage 的
        // 删除撤销条同口径）；未选任何任务时动作禁用。完成执行后留在多选
        // 模式，删除走撤销条恢复。
        if (batchMode) {
            val density = LocalDensity.current
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        // 与 TasksPage 删除撤销条同口径：92dp + 导航栏，贴在底栏胶囊上方
                        bottom = 92.dp +
                            with(density) { WindowInsets.navigationBars.getBottom(density).toDp() },
                    )
                    .clip(RoundedCornerShape(50))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val hasSelection = batchSelection.isNotEmpty()
                BatchAction("改日期", enabled = hasSelection) { batchDateOpen = true }
                BatchAction("改清单", enabled = hasSelection) { batchListOpen = true }
                BatchAction("优先级", enabled = hasSelection) { batchPriorityOpen = true }
                BatchAction("完成", enabled = hasSelection) {
                    repo.batchSetDone(batchSelection.toList(), true)
                }
                BatchAction("删除", enabled = hasSelection, danger = true) { batchDelete() }
            }
        }
        // 批量删除撤销条（0.3.6）：与单删同款式同位置，4 秒内整批恢复
        if (batchDeleted.isNotEmpty()) {
            val density = LocalDensity.current
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        // 与 TasksPage 删除撤销条同口径：92dp + 导航栏，贴在底栏胶囊上方
                        bottom = 92.dp +
                            with(density) { WindowInsets.navigationBars.getBottom(density).toDp() },
                    )
                    .clip(RoundedCornerShape(50))
                    .background(scheme.surfaceContainerHigh)
                    .padding(start = 16.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (batchDeleted.size > 1) {
                        "已删除 ${batchDeleted.size} 条任务（含子任务）"
                    } else {
                        "已删除 1 条任务"
                    },
                    fontSize = 13.sp,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            repo.restoreTasks(batchDeleted)
                            batchDeleted = emptyList()
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("撤销", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scheme.primary)
                }
            }
        }

        if (showLists) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(scheme.surface),
            ) {
                ListsPage(
                    repo = repo,
                    lists = lists,
                    tasks = tasks,
                    onOpenList = { list ->
                        QingdanMenuBridge.currentFilter = list.id
                        showLists = false
                    },
                    topBarScrollBehavior = scrollBehavior,
                    folders = folders,
                    onCreateFolder = { name -> repo.addFolder(name) },
                    onEditFolder = { folder -> editingFolder = folder },
                )
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CollapsibleTopAppBar(
                        title = "全部清单",
                        largeTitle = "全部清单",
                        showLargeTitle = false,
                        // 0.5.4：极简下小标题点阵化（同清单主页）
                        dotMatrixSmallTitle = true,
                        scrollBehavior = scrollBehavior,
                        startAction = { backdropAlpha, shadowAlpha ->
                            IconButton(
                                onClick = { showLists = false },
                                backdrop = backdrop,
                                icon = if (AppStyleSettings.isMinimal()) {
                                    com.haooz.nexioui.icon.MinimalIcons.ChevronBackward
                                } else {
                                    NexioIcons.ChevronBackward
                                },
                                contentDescription = "返回",
                                iconSize = 20.dp,
                                backdropAlpha = backdropAlpha,
                                shadowAlpha = shadowAlpha,
                            )
                        },
                    )
                }
            }
        }
          }
        }
      }
    }

    // 标签计数（0.3.4 合并面板）：与原独立标签筛选面板同口径——按当前
    // 视图/清单作用域统计每个标签下的任务数（全部状态，含已完成）
    // 计数只在切换面板打开时算：面板关闭时（切页签帧）不全量扫任务。
    val tagCounts = remember(tasks, tags, currentFilter, showSwitcher) {
        if (!showSwitcher) return@remember emptyMap()
        val today = java.time.LocalDate.now()
        val f = currentFilter
        val scoped = when {
            f == null -> tasks
            QdTimeView.isView(f) -> tasks.filter { QdTimeView.contains(it, f, today) }
            else -> tasks.filter { it.listId == f }
        }
        tags.associate { tag -> tag.id to scoped.count { task -> tag.id in task.tagIds } }
    }

    // 视图切换面板（0.3.2；0.3.4 与标签筛选合并）：上半切换视图/清单，
    // 下半标签多选筛选；切视图即关面板，标签多选不关（保持原各自语义）
    QingdanListSwitchSheet(
        show = showSwitcher,
        lists = lists,
        openCounts = remember(tasks, showSwitcher) {
            if (!showSwitcher) emptyMap()
            else tasks.filter { !it.done }.groupingBy { it.listId }.eachCount()
        },
        totalOpen = remember(tasks, showSwitcher) {
            if (!showSwitcher) 0 else tasks.count { !it.done }
        },
        timeCounts = timeViewCounts,
        currentFilter = QingdanMenuBridge.currentFilter,
        tags = tags,
        tagCounts = tagCounts,
        selectedTags = tagFilter,
        onToggleTag = { tag ->
            tagFilter = if (tag.id in tagFilter) tagFilter - tag.id else tagFilter + tag.id
        },
        onClearTags = { tagFilter = emptySet() },
        onDismiss = { showSwitcher = false },
        onPickAll = {
            QingdanMenuBridge.currentFilter = null
            showSwitcher = false
        },
        onPickView = { view ->
            QingdanMenuBridge.currentFilter = view
            showSwitcher = false
        },
        onPickList = { list ->
            QingdanMenuBridge.currentFilter = list.id
            showSwitcher = false
        },
        onManage = {
            showSwitcher = false
            showLists = true
        },
        folders = folders,
        onBatchEdit = {
            showSwitcher = false
            batchSelection = emptySet()
            batchMode = true
        },
        // 0.4.0：已放弃视图 / 更多视图入口 / 按课程筛
        abandonedCount = remember(tasks, showSwitcher) {
            if (!showSwitcher) 0 else tasks.count { it.abandoned }
        },
        onPickAbandoned = {
            QingdanMenuBridge.currentFilter = QdAbandonedView.FILTER
            showSwitcher = false
        },
        onOpenView = { kind ->
            showSwitcher = false
            when (kind) {
                "quadrant" -> router.navigate(AppRoute.QingdanQuadrant)
                "kanban" -> router.navigate(AppRoute.QingdanKanban)
                "timeline" -> router.navigate(AppRoute.QingdanTimeline)
            }
        },
        courses = courses,
        courseCounts = remember(tasks, showSwitcher) {
            if (!showSwitcher) emptyMap()
            else tasks.filter { !it.abandoned }
                .groupingBy { it.courseId ?: "" }.eachCount()
        },
        courseFilter = courseFilter,
        onPickCourse = { courseId ->
            courseFilter = if (courseFilter == courseId) null else courseId
        },
    )

    // 批量三面板（0.3.6）：全部复用现成面板——日期面板、清单选择面板
    // （currentListId 传空串 = 无当前项高亮）、优先级面板（current 传 -1 =
    // 无预选高亮，因为批量目标的现值本就不统一）。确认后留在多选模式，
    // 方便接着做下一项批量操作；✕/返回退出多选。
    QingdanDateSheet(
        show = batchDateOpen,
        initial = QdDateSelection(null, null, null, ""),
        onDismiss = { batchDateOpen = false },
        onConfirm = { selection ->
            repo.batchSetSchedule(batchSelection.toList(), selection)
            batchDateOpen = false
        },
    )
    QingdanListPickSheet(
        show = batchListOpen,
        lists = lists,
        currentListId = "",
        counts = remember(tasks, batchListOpen) {
            if (!batchListOpen) emptyMap()
            else tasks.groupingBy { it.listId }.eachCount()
        },
        onDismiss = { batchListOpen = false },
        onPick = { list ->
            repo.batchMoveToList(batchSelection.toList(), list.id)
            batchListOpen = false
        },
    )
    QingdanPrioritySheet(
        show = batchPriorityOpen,
        current = -1,
        onDismiss = { batchPriorityOpen = false },
        onPick = { priority ->
            repo.batchSetPriority(batchSelection.toList(), priority)
            batchPriorityOpen = false
        },
    )

    // 文件夹编辑面板（0.3.6）：管理浮层的文件夹组头「编辑」打开；
    // 上移/下移即时换位落库（面板保持打开），改名走 ✓，删除两段确认
    FolderEditSheet(
        folder = editingFolder,
        folders = folders,
        listCount = editingFolder?.let { f -> lists.count { it.folderId == f.id } } ?: 0,
        onDismiss = { editingFolder = null },
        onRename = { folder, name -> repo.renameFolder(folder, name) },
        onMove = { folder, delta ->
            val idx = folders.indexOfFirst { it.id == folder.id }
            val target = idx + delta
            if (idx >= 0 && target in folders.indices) {
                val reordered = folders.toMutableList().also {
                    val moved = it.removeAt(idx)
                    it.add(target, moved)
                }
                repo.reorderFolders(reordered.map { it.id })
            }
        },
        onDelete = { folder -> repo.deleteFolder(folder) },
    )

    TaskEditSheet(
        show = editorOpen,
        task = editingTask,
        lists = lists,
        tags = tags,
        liquidGlassBackdrop = backdrop,
        // 新建任务的默认清单只认真实清单；时间视图/全部任务下回落编辑器自身的缺省
        defaultListId = currentList?.id,
        // 课节预置（0.3.4）：只在备注融合跳来的那一次新建时透传
        presetCourseId = if (presetActive) presetCourseId else null,
        presetLinkType = if (presetActive) presetLinkType else null,
        presetSessions = if (presetActive) presetSessions else emptyList(),
        presetDueDate = if (presetActive) presetDueDate else null,
        presetDueTime = if (presetActive) presetDueTime else null,
        // 标题预填（0.4.7）：语音识别结果，只对这一次新建生效
        presetTitle = presetTitle,
        onDismiss = {
            editorOpen = false
            clearPreset()
            presetTitle = null
        },
        onCreateTag = { name -> repo.createTag(name) },
        onRenameTag = { tag, name -> repo.renameTag(tag, name) },
        onDeleteTag = { tag -> repo.deleteTag(tag) },
        listTaskCounts = remember(tasks, editorOpen, editingTask) {
            if (!editorOpen && editingTask == null) emptyMap()
            else tasks.groupingBy { it.listId }.eachCount()
        },
        onSave = { saved, subtaskTitles ->
            repo.saveTask(saved, subtaskTitles)
            editorOpen = false
            clearPreset()
            presetTitle = null
        },
        courses = courses,
        onStartFocus = {
            // 专注关联（0.4.0）：记下当前任务，专注页本轮计时记到它名下
            QingdanMenuBridge.focusTaskId = editingTask?.id
            editorOpen = false
            router.navigate(AppRoute.QingdanFocus)
        },
        // 附件同步（0.4.0）：编辑页保存时随任务一起回调，宿主落库
        onSyncAttachments = { taskId, attachments ->
            repo.syncAttachments(taskId, attachments)
        },
        // 存为模板（0.4.0）：模板名先用任务标题，管理在「我的 → 任务模板」
        onSaveTemplate = { task, subtaskTitles ->
            repo.addTemplate(task.title, task, subtaskTitles)
        },
        // 子任务隶属行（0.3.6）：编辑子任务时显示父任务名并可「移出」
        parentTaskName = remember(tasks, editingTask) {
            editingTask?.parentTaskId?.let { pid -> tasks.firstOrNull { it.id == pid }?.title }
        },
        // 子任务区（0.3.6.1）：父任务编辑页的回链——直接子任务按全量快照
        // 现算（置顶 → sort_order，与列表分组同序）；点行由编辑页先保存
        // 当前编辑、再回调这里在编辑器内换成子任务编辑（editorOpen 不动，
        // 只换 editingTask，面板不关不闪）
        // 性能：这两项原先在调用参数位置现算——宿主每次重组（滚动采样、面板开合、
        // 批量栏切换）都要全量扫一遍任务；remember 后只随任务快照或编辑对象变化。
        childTasks = remember(tasks, editingTask) {
            editingTask?.let { parent ->
                tasks.filter { it.parentTaskId == parent.id }
                    .sortedWith(compareByDescending<QdTask> { it.pinned }.thenBy { it.sortOrder })
            } ?: emptyList()
        },
        onOpenChildTask = { child -> openEditor(child) },
        // 新建子任务（v0.6.1 ②）：编辑页「添加子任务」真正落库的入口——
        // 只落库、不关页不换编辑对象，新子任务立刻经 tasks 快照出现在
        // 下方回链区与工具栏角标里（这与 onDuplicateTask 同口径，区别
        // 只在构造方：那条由编辑页按 parentTaskId 造好带过来）。
        onCreateChildTask = { child, subtaskTitles -> repo.saveTask(child, subtaskTitles) },
        // 置顶即时落库（0.5.8 修订 5''）：与任务行右滑置顶同一入口
        onSetPinned = { task, pinned -> repo.setTaskPinned(task, pinned) },
        // 编辑页删除（0.5.8 修订 5''）：与批量删除同一 4 秒撤销口径——
        // 整棵子树快照（父先于子）先存进 batchDeleted（撤销条与恢复
        // 逻辑现成复用），再软删并关编辑页
        onDeleteTask = { task ->
            val childrenMap = qdChildrenMap(tasks)
            batchDeleted = qdSubtreeParentFirst(childrenMap, task)
            repo.deleteTask(task)
            editorOpen = false
            clearPreset()
            presetTitle = null
        },
        // 保存并新建（0.5.8 修订 5''）：落库后只换编辑对象为新建态，
        // editorOpen 不动——编辑页字段状态按 task id 键自动重置
        onSaveAndNew = { saved, subtaskTitles ->
            repo.saveTask(saved, subtaskTitles)
            editingTask = null
            clearPreset()
            presetTitle = null
        },
        // 创建副本（0.5.8 修订 5''）：只落库，不关页不换编辑对象
        onDuplicateTask = { copy, subtaskTitles ->
            repo.saveTask(copy, subtaskTitles)
        },
    )
}

/** 批量动作条的一项（0.3.6）：文字钮，禁用态灰字、删除为危险色。 */
@Composable
private fun BatchAction(
    label: String,
    enabled: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> scheme.onSurfaceVariantSummary
                danger -> scheme.error
                else -> scheme.onSurface
            },
        )
    }
}

/**
 * 清单视图切换面板（0.3.2）：从任务页首行的视图条打开，与清单选择面板同款
 * BlurBottomSheet 保活口径。一屏选完即切：
 * - 「智能视图」区：全部任务（清过滤，回到按日期分组的全局视图）；
 * - 「全部清单」区：每个清单一行（颜色点 + 名称 + 未完成数），当前项高亮；
 * - 末尾「管理清单」入口，接现有的管理浮层。
 * 选择结果写 QingdanMenuBridge.currentFilter，与长按菜单点选同一份状态。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun QingdanListSwitchSheet(
    show: Boolean,
    lists: List<QdList>,
    openCounts: Map<String, Int>,
    totalOpen: Int,
    timeCounts: Map<String, Int>,
    currentFilter: String?,
    tags: List<QdTag>,
    tagCounts: Map<String, Int>,
    selectedTags: Set<String>,
    onToggleTag: (QdTag) -> Unit,
    onClearTags: () -> Unit,
    onDismiss: () -> Unit,
    onPickAll: () -> Unit,
    onPickView: (String) -> Unit,
    onPickList: (QdList) -> Unit,
    onManage: () -> Unit,
    /** 文件夹（0.3.6）：全部清单组按文件夹分组列出（分组标题平列，不折叠）。 */
    folders: List<QdFolder> = emptyList(),
    /** 批量编辑入口（0.3.6）：管理区「批量编辑」行，点选关面板进多选模式。 */
    onBatchEdit: () -> Unit = {},
    /** 已放弃视图（0.4.0）：智能视图组里的一行，计数为已放弃任务数。 */
    abandonedCount: Int = 0,
    onPickAbandoned: () -> Unit = {},
    /** 更多视图入口（0.4.0）：quadrant / kanban / timeline，点选关面板跳转。 */
    onOpenView: (String) -> Unit = {},
    /** 按课程筛（0.4.0）：课程候选 + 每门课关联任务数 + 当前选中（再点取消）。 */
    courses: List<Course> = emptyList(),
    courseCounts: Map<String, Int> = emptyMap(),
    courseFilter: String? = null,
    onPickCourse: (String) -> Unit = {},
) {
    var mounted by remember { mutableStateOf(show) }
    LaunchedEffect(show) {
        if (show) {
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    if (!mounted) return
    val scheme = NexioTheme.colorScheme
    QingdanAdaptiveSheet(
        show = show,
        title = "视图与筛选",
        dimBackground = true,
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
    ) {
        // 0.3.2.1：与选择清单面板同口径——高度按内容自适应，超过可用高度
        // （窗口高 − 键盘高）的约 85% 才封顶滚动；底部补 sheetBottomOverflow()，
        // 防末行「管理清单」被容器下移量裁掉（与 QingdanListPickSheet 同病同修）。
        val density = LocalDensity.current
        val availableHeight = with(density) {
            LocalWindowInfo.current.containerSize.height.toDp()
        } - with(density) { WindowInsets.ime.getBottom(density).toDp() }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = (availableHeight * 0.85f).coerceAtLeast(0.dp))
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 18.dp + sheetBottomOverflow()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "智能视图",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariantSummary,
            )
            SwitcherRow(
                title = "全部任务",
                note = "$totalOpen 待办",
                current = currentFilter == null,
                onClick = onPickAll,
            )
            QdTimeView.all.forEach { (view, label) ->
                SwitcherRow(
                    title = label,
                    note = "${timeCounts[view] ?: 0} 待办",
                    current = currentFilter == view,
                    onClick = { onPickView(view) },
                )
            }
            // 已放弃（0.4.0）：放弃的任务只在这里进得去，行内可恢复
            SwitcherRow(
                title = QdAbandonedView.LABEL,
                note = "$abandonedCount 个",
                current = currentFilter == QdAbandonedView.FILTER,
                onClick = onPickAbandoned,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "更多视图",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariantSummary,
            )
            // 视图页（0.4.0）：独立页面（路由），点选关面板跳转
            SwitcherRow(
                title = "四象限视图",
                note = "重要 × 紧急",
                current = false,
                onClick = { onOpenView("quadrant") },
            )
            SwitcherRow(
                title = "看板视图",
                note = "按清单分列",
                current = false,
                onClick = { onOpenView("kanban") },
            )
            SwitcherRow(
                title = "时间线视图",
                note = "按日期纵轴",
                current = false,
                onClick = { onOpenView("timeline") },
            )
            Spacer(Modifier.height(6.dp))
            // ── 分组与排序（0.4.4）：两组单选可任意组合、即时生效、落存储
            // （QingdanViewSettings 全局一份）；面板不关。今日内嵌页不经
            // TasksPage 的这段分组逻辑（todayOnly 固定今日/已完成两组）。
            Text(
                "分组与排序",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariantSummary,
            )
            Text(
                "分组",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 2.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    QingdanViewSettings.GROUP_DATE to "按日期",
                    QingdanViewSettings.GROUP_NONE to "不分组",
                    QingdanViewSettings.GROUP_PRIORITY to "按优先级",
                    QingdanViewSettings.GROUP_LIST to "按清单",
                    QingdanViewSettings.GROUP_TAG to "按标签",
                ).forEach { (value, label) ->
                    SwitcherChip(label, QingdanViewSettings.groupMode == value) {
                        QingdanViewSettings.updateGroupMode(value)
                    }
                }
            }
            Text(
                "排序",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 2.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    QingdanViewSettings.SORT_MANUAL to "手动",
                    QingdanViewSettings.SORT_DUE to "截止日期",
                    QingdanViewSettings.SORT_PRIORITY to "优先级",
                    QingdanViewSettings.SORT_CREATED to "创建时间",
                    QingdanViewSettings.SORT_TITLE to "标题",
                ).forEach { (value, label) ->
                    SwitcherChip(label, QingdanViewSettings.sortMode == value) {
                        QingdanViewSettings.updateSortMode(value)
                    }
                }
            }
            if (QingdanViewSettings.sortMode != QingdanViewSettings.SORT_MANUAL) {
                Text(
                    "当前为「${when (QingdanViewSettings.sortMode) {
                        QingdanViewSettings.SORT_DUE -> "截止日期"
                        QingdanViewSettings.SORT_PRIORITY -> "优先级"
                        QingdanViewSettings.SORT_CREATED -> "创建时间"
                        else -> "标题"
                    }}」排序：长按拖动已停用，切回「手动」恢复拖动排序。",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "全部清单",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariantSummary,
            )
            // 文件夹分组（0.3.6）：有文件夹时按「文件夹（组标题平列）→ 组内
            // 清单」列出，未归类垫底；无文件夹时与旧版完全一致的平列
            val folderById = folders.associateBy { it.id }
            val listGroups: List<Pair<QdFolder?, List<QdList>>> = buildList {
                folders.forEach { folder ->
                    add(folder to lists.filter { it.folderId == folder.id })
                }
                add(null to lists.filter { it.folderId == null || it.folderId !in folderById })
            }
            listGroups.forEach { (folder, groupLists) ->
                if (groupLists.isEmpty()) return@forEach
                if (folders.isNotEmpty()) {
                    Text(
                        folder?.name ?: "未归类",
                        fontSize = 11.5.sp,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 2.dp, top = 2.dp),
                    )
                }
                groupLists.forEach { list ->
                    SwitcherRow(
                        title = list.name,
                        note = "${openCounts[list.id] ?: 0} 待办",
                        current = currentFilter == list.id,
                        dotColor = Color(list.color),
                        icon = list.icon,
                        onClick = { onPickList(list) },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onManage)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "管理清单",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text("›", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
            }
            // 批量编辑入口（0.3.6）：与管理清单同款行；点选关面板进多选模式
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onBatchEdit)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "批量编辑",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text("›", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
            }
            // ── 按课程筛（0.4.0）：联动最后一项。选一门课只看其关联任务
            // （课节级关联同 course_id 一并命中）；再点同一门课取消。
            // 与视图/清单作用域叠加生效，面板不关（同标签筛选口径）。
            if (courses.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "按课程筛选",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariantSummary,
                )
                courses.forEach { course ->
                    val active = courseFilter == course.id
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (active) scheme.primary.copy(alpha = 0.12f)
                                else scheme.surfaceContainerHigh,
                            )
                            .clickable { onPickCourse(course.id) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(12.dp).clip(CircleShape)
                                .background(Color(course.colorRes.toInt())),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            course.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${courseCounts[course.id] ?: 0} 个任务",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                        if (active) {
                            Spacer(Modifier.width(8.dp))
                            Text("已选", fontSize = 12.sp, color = scheme.primary)
                        }
                    }
                }
                if (courseFilter != null) {
                    Text(
                        "点同一门课取消课程筛选；筛选与当前视图叠加生效",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            // ── 标签筛选区（0.3.4 合并）：原独立标签筛选面板的行原样搬入——
            // 多选即时生效、面板不关；底部带清除。0.4.4 加逻辑切换：
            // 满足其一（或，旧行为）/ 同时满足（且），标题行右侧小钮切换、
            // 状态落 QingdanViewSettings 存储；与课程筛选/视图作用域之间
            // 恒为 AND（组合语义见交付说明）。
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "标签筛选",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.weight(1f),
                    )
                    val tagAnd = QingdanViewSettings.tagLogic == QingdanViewSettings.TAG_AND
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.surfaceContainerHigh)
                            .clickable {
                                QingdanViewSettings.updateTagLogic(
                                    if (tagAnd) QingdanViewSettings.TAG_OR
                                    else QingdanViewSettings.TAG_AND,
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            if (tagAnd) "同时满足（且）" else "满足其一（或）",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = scheme.primary,
                        )
                    }
                }
                tags.forEach { tag ->
                    val active = selectedTags.contains(tag.id)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (active) scheme.primary.copy(alpha = 0.12f)
                                else scheme.surfaceContainerHigh,
                            )
                            .clickable { onToggleTag(tag) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(Color(tag.color)))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "#${tag.name}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${tagCounts[tag.id] ?: 0} 个任务",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (active) scheme.primary else Color.Transparent)
                                .then(
                                    if (active) Modifier else Modifier.border(
                                        1.8.dp,
                                        scheme.onSurfaceVariantSummary,
                                        CircleShape,
                                    ),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (active) {
                                Text("✓", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = scheme.onPrimary)
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (selectedTags.isEmpty()) {
                            "点选标签即时筛选，可多选"
                        } else {
                            "已选 ${selectedTags.size} 个标签（${
                                if (QingdanViewSettings.tagLogic == QingdanViewSettings.TAG_AND) {
                                    "同时满足"
                                } else {
                                    "任一命中"
                                }
                            }）"
                        },
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.weight(1f),
                    )
                    if (selectedTags.isNotEmpty()) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(scheme.error.copy(alpha = 0.12f))
                                .clickable(onClick = onClearTags)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text("清除全部", fontSize = 12.sp, color = scheme.error)
                        }
                    }
                }
            }
        }
    }
}

/** 切换面板的小单选钮（0.4.4 分组与排序区用）：与日期面板 PanelChip 同款式。 */
@Composable
private fun SwitcherChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) scheme.primary else scheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
        )
    }
}

/** 切换面板的一行：可选图标/颜色点 + 名称 + 右侧注记，当前项淡主色底高亮。 */
@Composable
private fun SwitcherRow(
    title: String,
    note: String,
    current: Boolean,
    dotColor: Color? = null,
    /** 清单图标（0.4.4）：非空时替代颜色点显示在行首。 */
    icon: String? = null,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (current) scheme.primary.copy(alpha = 0.12f)
                else scheme.surfaceContainerHigh,
            )
            .clickable(enabled = !current, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!icon.isNullOrEmpty()) {
            Text(icon, fontSize = 16.sp)
            Spacer(Modifier.width(10.dp))
        } else if (dotColor != null) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(dotColor))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Text(note, fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
        if (current) {
            Spacer(Modifier.width(8.dp))
            Text("当前", fontSize = 12.sp, color = scheme.primary)
        }
    }
}

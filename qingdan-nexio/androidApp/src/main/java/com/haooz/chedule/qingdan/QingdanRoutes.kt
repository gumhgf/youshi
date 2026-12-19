package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.AppRouter
import com.haooz.chedule.ui.qingdan.QingdanMenuBridge

/**
 * 清单 fork（0.3.0 搬家步骤 3/4）：清单自有页面在原宿主路由栈里的包装。
 *
 * 顶栏/返回/转场全走宿主现成件（[DocumentPageScaffold] 与原版文档页同款），
 * 返回即 router.popBack（AppNavHost 的分级返回与手势跟手自动生效），不再有
 * 壳时代的自研覆盖页管理。数据与清单页签、今日当日任务共用同一 QingdanRepo
 * 语义（同一数据库连接），各包装 remember 自己的实例、读的是同一份数据。
 */

/** 「我的」页（底栏圆钮入口）：外观直达原版偏好、清单设置与原版设置都从这里进。 */
@Composable
fun QingdanMineRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val lists by repo.lists.collectAsState()
    val tasks by repo.tasks.collectAsState()
    val tags by repo.tags.collectAsState()
    // 0.4.0：成就/垃圾桶计数要用到的数据流
    val trashed by repo.trashedTasks.collectAsState()
    val checkins by repo.habitCheckins.collectAsState()
    val focusSessions by repo.focusSessions.collectAsState()
    val achievement = remember(tasks, checkins, focusSessions) {
        qdAchievementOf(tasks, checkins.size, focusSessions)
    }

    // ── IA Step 1：入口带状态 ────────────────────────────────────────────
    val habits by repo.habits.collectAsState()
    val countdowns by repo.countdowns.collectAsState()
    val habitCard = buildMineHabitCard(habits, checkins, countdowns)

    // 洗澡：只报本机可判断的状态（余额是实时查询、不缓存）
    val showerStore = remember { com.haooz.chedule.shower.ShowerStore(context) }
    val showerState: Pair<String, Boolean> = run {
        val auth = runCatching { showerStore.auth() }.getOrNull()
        if (auth == null) {
            "趣智校园 · 未登录" to false
        } else {
            val n = runCatching { showerStore.devices().size }.getOrDefault(0)
            // 0.8.x 修 stale：只认蓝牙会话（真在用水），pending 不算
            val using = runCatching { showerStore.usingWater() }.getOrDefault(false)
            if (using) "趣智校园 · 用水进行中/待结算" to true
            else "趣智校园 · 已绑定 $n 台水表" to (n > 0)
        }
    }

    // 教务：本地已有成绩同步快照的时间
    val eduSnap = runCatching { EduGradeRepo.snapshots(context) }
        .getOrDefault(emptyList()).firstOrNull()
    val eduSynced = eduSnap != null && eduSnap.fetchedAt > 0
    val eduStatus = if (eduSnap != null && eduSnap.fetchedAt > 0) {
        val dt = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date(eduSnap.fetchedAt))
        "临沂大学 · 已同步 $dt"
    } else {
        "临沂大学 · 未登录"
    }

    DocumentPageScaffold(
        title = "我的",
        onBack = { router.popBack() },
    ) { scrollBehavior, _ ->
        // 0.3.3：平板限宽居中（手机直通），与清单主页同口径
        QingdanWidthLimited {
            MinePage(
                lists = lists,
                tasks = tasks,
                tags = tags,
                // 0.4.2 设置融合：「外观」直达原版偏好设置（主题/材质/莫奈的
                // 唯一入口）；任务提醒开关迁到「清单设置」页，本页不再传
                // onToggleReminder（行为 null 时整组不渲染）。
                onOpenAppearance = { router.navigate(AppRoute.PreferenceSettings) },
                onOpenQingdanSettings = { router.navigate(AppRoute.QingdanSettings) },
                onOpenSettings = { router.navigate(AppRoute.Settings) },
                topBarScrollBehavior = scrollBehavior,
                docSkeleton = true,
                // 新家已是默认入口，壳时代的「新家预览」临时入口不再出现
                onOpenHostPreview = null,
                achievement = achievement,
                onOpenHabits = { router.navigate(AppRoute.QingdanHabits) },
                onOpenTemplates = { router.navigate(AppRoute.QingdanTemplates) },
                onOpenStats = { router.navigate(AppRoute.QingdanStats) },
                trashCount = trashed.size,
                onOpenTrash = { router.navigate(AppRoute.QingdanTrash) },
                // 0.5.8：备份收口到数据管理页，本页只留一行入口
                onOpenDataManagement = { router.navigate(AppRoute.QingdanData) },
                onOpenEdu = { router.navigate(AppRoute.QingdanEdu) },
                onOpenShower = { router.navigate(AppRoute.QingdanShower) },
                onOpenHomeCards = { router.navigate(AppRoute.QingdanHomeCards) },
                habitCard = habitCard,
                showerStatus = showerState.first,
                showerActive = showerState.second,
                eduStatus = eduStatus,
                eduSynced = eduSynced,
            )
        }
    }
}

/** 「首页组件」管理页（IA Step 2）：选择显示/隐藏 + 排序（持久化）。 */
@Composable
fun QingdanHomeCardsRoute(router: AppRouter) {
    QingdanHomeCardsPage(onBack = { router.popBack() })
}



/**
 * 「清单设置」页（0.4.2 设置融合，取代自研外观页 QingdanAppearance）：
 * 入口在原版设置主页新增的「清单设置」行与「我的」页，页面本体
 * [QingdanListSettingsPage] 全用原版骨架与控件。任务提醒的通知权限
 * 申请与精确闹钟状态读取在此（0.4.0 时挂在「我的」页路由，随开关迁入）。
 */
@Composable
fun QingdanSettingsRoute(router: AppRouter) {
    val context = LocalContext.current
    // 通知权限（Android 13+）：开任务提醒时顺手申请，被拒不阻塞（提醒
    // 开关照常生效，只是系统不展示通知——用户可去系统设置里再开）
    val notifPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // 授权刚到手时补发一次常驻通知（开关开着但此前没权限被系统丢弃的情形）
        if (granted) QdQuickAdd.sync(context)
    }
    val alarmManager = remember {
        context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager
    }
    val exactAlarmAllowed = if (android.os.Build.VERSION.SDK_INT >= 31) {
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }
    DocumentPageScaffold(
        title = "清单设置",
        onBack = { router.popBack() },
    ) { scrollBehavior, backdrop ->
        QingdanWidthLimited {
            QingdanListSettingsPage(
                scrollBehavior = scrollBehavior,
                liquidGlassBackdrop = backdrop,
                reminderEnabled = QdReminderSettings.enabled,
                onToggleReminder = { enabled ->
                    QdReminderSettings.setEnabled(context, enabled)
                    if (enabled && android.os.Build.VERSION.SDK_INT >= 33 &&
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            context, android.Manifest.permission.POST_NOTIFICATIONS,
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                quickAddEnabled = QdQuickAddSettings.enabled,
                onToggleQuickAdd = { enabled ->
                    QdQuickAddSettings.setEnabled(context, enabled)
                    if (enabled && android.os.Build.VERSION.SDK_INT >= 33 &&
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            context, android.Manifest.permission.POST_NOTIFICATIONS,
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                exactAlarmAllowed = exactAlarmAllowed,
                onOpenExactAlarmSettings = {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                android.net.Uri.parse("package:" + context.packageName),
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
        }
    }
}

/** 全部清单管理页（独立入口）：点清单 = 设为过滤并返回主界面。 */
@Composable
fun QingdanListsRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val lists by repo.lists.collectAsState()
    val tasks by repo.tasks.collectAsState()
    DocumentPageScaffold(
        title = "全部清单",
        onBack = { router.popBack() },
    ) { scrollBehavior, _ ->
        // 0.3.3：平板限宽居中（手机直通），与清单主页同口径
        QingdanWidthLimited {
            ListsPage(
                repo = repo,
                lists = lists,
                tasks = tasks,
                onOpenList = { list ->
                    QingdanMenuBridge.currentFilter = list.id
                    router.popBack()
                },
                topBarScrollBehavior = scrollBehavior,
                docSkeleton = true,
            )
        }
    }
}

/** 专注计时页：动作入口（今日菜单 / 任务编辑器），不占页签。 */
@Composable
fun QingdanFocusRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    DocumentPageScaffold(
        title = "专注",
        onBack = { router.popBack() },
    ) { scrollBehavior, _ ->
        // 0.3.3：平板限宽居中（手机直通）；专注页内容本身居中，限宽只收其列宽
        QingdanWidthLimited {
            FocusPage(repo = repo, scrollBehavior = scrollBehavior, docSkeleton = true)
        }
    }
}

/** 视图页点任务卡的统一跳法（0.4.0）：写桥编辑请求 + 切清单页 + 退本页。 */
private fun jumpToTaskEdit(router: AppRouter, taskId: String) {
    QingdanMenuBridge.requestEditTask(taskId)
    com.haooz.chedule.ui.components.TabletNavSideState.pendingMainTab = 1
    router.popBack()
}

/** 四象限视图（0.4.0）。 */
@Composable
fun QingdanQuadrantRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val tasks by repo.tasks.collectAsState()
    val lists by repo.lists.collectAsState()
    DocumentPageScaffold(
        title = "四象限",
        onBack = { router.popBack() },
    ) { scrollBehavior, _ ->
        QingdanWidthLimited {
            QuadrantPage(
                repo = repo,
                tasks = tasks,
                lists = lists,
                onOpenTask = { jumpToTaskEdit(router, it.id) },
                scrollBehavior = scrollBehavior,
            )
        }
    }
}

/** 看板视图（0.4.0）。 */
@Composable
fun QingdanKanbanRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val tasks by repo.tasks.collectAsState()
    val lists by repo.lists.collectAsState()
    DocumentPageScaffold(
        title = "看板",
        onBack = { router.popBack() },
    ) { scrollBehavior, _ ->
        KanbanPage(
            repo = repo,
            tasks = tasks,
            lists = lists,
            onOpenTask = { jumpToTaskEdit(router, it.id) },
            scrollBehavior = scrollBehavior,
        )
    }
}

/** 时间线视图（0.4.0）。 */
@Composable
fun QingdanTimelineRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val tasks by repo.tasks.collectAsState()
    val lists by repo.lists.collectAsState()
    DocumentPageScaffold(
        title = "时间线",
        onBack = { router.popBack() },
    ) { scrollBehavior, _ ->
        QingdanWidthLimited {
            TimelinePage(
                tasks = tasks,
                lists = lists,
                onOpenTask = { jumpToTaskEdit(router, it.id) },
                scrollBehavior = scrollBehavior,
            )
        }
    }
}

/** 垃圾桶（0.4.0）：软删任务恢复 / 彻底删除；打开时顺带清理 30 天前的。 */
@Composable
fun QingdanTrashRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val trashed by repo.trashedTasks.collectAsState()
    val lists by repo.lists.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { repo.purgeExpiredTrash() }
    DocumentPageScaffold(
        title = "垃圾桶",
        onBack = { router.popBack() },
    ) { scrollBehavior, _ ->
        QingdanWidthLimited {
            TrashPage(
                repo = repo,
                trashed = trashed,
                lists = lists,
                scrollBehavior = scrollBehavior,
            )
        }
    }
}

/** 习惯与倒数日（0.4.0）。 */
@Composable
fun QingdanHabitsRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val habits by repo.habits.collectAsState()
    val countdowns by repo.countdowns.collectAsState()
    val checkins by repo.habitCheckins.collectAsState()
    DocumentPageScaffold(
        title = "习惯与倒数日",
        onBack = { router.popBack() },
    ) { scrollBehavior, _ ->
        QingdanWidthLimited {
            HabitsPage(
                repo = repo,
                habits = habits,
                checkins = checkins,
                countdowns = countdowns,
                scrollBehavior = scrollBehavior,
            )
        }
    }
}

/** 任务模板（0.4.0）：列表 / 删除 / 从模板新建（建完跳清单页打开编辑）。 */
@Composable
fun QingdanTemplatesRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val lists by repo.lists.collectAsState()
    val templates by repo.templates.collectAsState()
    DocumentPageScaffold(
        title = "任务模板",
        onBack = { router.popBack() },
    ) { scrollBehavior, _ ->
        QingdanWidthLimited {
            TemplatesPage(
                templates = templates,
                onDelete = { repo.deleteTemplate(it) },
                scrollBehavior = scrollBehavior,
                onCreate = { template ->
                    val listId = lists.firstOrNull()?.id
                    if (listId != null) {
                        val created = repo.createTaskFromTemplate(template, listId)
                        jumpToTaskEdit(router, created.id)
                    }
                },
            )
        }
    }
}

/** 专注统计与成就值（0.4.0）。 */
@Composable
fun QingdanStatsRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val sessions by repo.focusSessions.collectAsState()
    val tasks by repo.tasks.collectAsState()
    val checkins by repo.habitCheckins.collectAsState()
    DocumentPageScaffold(
        title = "专注统计",
        onBack = { router.popBack() },
    ) { scrollBehavior, _ ->
        QingdanWidthLimited {
            StatsPage(
                sessions = sessions,
                tasks = tasks,
                habitCheckinCount = checkins.size,
                scrollBehavior = scrollBehavior,
            )
        }
    }
}

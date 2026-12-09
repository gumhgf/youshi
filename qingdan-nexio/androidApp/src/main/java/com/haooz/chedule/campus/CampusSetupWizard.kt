// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.data.platform.PrivacyConsent
import com.haooz.chedule.data.repo.CourseRepository
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.pageTopExtra
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.utils.AppMaterialSettings
import com.haooz.chedule.ui.utils.AppStyleSettings
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.collapsibleTopInset

/**
 * 六步初始化向导的持久化状态。
 *
 * 独立于业务数据：只用一个专门的 SharedPreferences 文件 `campus_setup`，
 * 不碰包名 / 数据库 / 备份格式。`seen_version` 与「已发布策略」对齐，当前为 78；
 * 递增它可让全部用户重新走一遍向导。
 *
 * ⚠ 本对象与 [CampusSetupWizard] 同在 `:androidApp`（依赖 Android Context）。
 * `:ui-shared` 的 commonMain 无法引用它，因此设置页的「重新运行」只负责导航；
 * 真正的重置由向导入口按 `done` 状态完成（见 [CampusSetupWizard] 的 `wasDone`）。
 */
object CampusSetupState {

    /** 当前向导版本号；`seen_version` 低于它会重新触发向导。 */
    const val SEEN_VERSION: Int = 78

    private const val PREFS_NAME = "campus_setup"
    private const val KEY_STEP = "step"
    private const val KEY_DONE = "done"
    private const val KEY_SEEN_VERSION = "seen_version"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 是否需要走向导：尚未完成，或已完成的版本低于 [SEEN_VERSION]。 */
    fun isDue(context: Context): Boolean {
        val p = prefs(context)
        return !p.getBoolean(KEY_DONE, false) || p.getInt(KEY_SEEN_VERSION, 0) < SEEN_VERSION
    }

    /** 完成后标记：`done=true` 且记录已看版本为当前版本。 */
    fun markSeen(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_DONE, true)
            .putInt(KEY_SEEN_VERSION, SEEN_VERSION)
            .apply()
    }

    /** 供「重新运行向导」：清掉完成标记与当前步，下次进入从第一步开始。 */
    fun reset(context: Context) {
        prefs(context).edit()
            .remove(KEY_DONE)
            .remove(KEY_STEP)
            .apply()
    }

    fun isDone(context: Context): Boolean = prefs(context).getBoolean(KEY_DONE, false)

    /** 上次停留的步（0 起）；无记录或非法值回落 0。 */
    fun savedStep(context: Context): Int =
        prefs(context).getInt(KEY_STEP, 0).coerceIn(0, LAST_STEP)

    /** 每次切步写一次。 */
    fun saveStep(context: Context, step: Int) {
        prefs(context).edit().putInt(KEY_STEP, step.coerceIn(0, LAST_STEP)).apply()
    }

    /** 最后一步下标（共 6 步，0..5）。 */
    const val LAST_STEP: Int = 5
}

/**
 * 六步初始化向导（Android）。
 *
 * 1) 欢迎 + 隐私协议（同意后才可继续）
 * 2) 教务登录（可跳过）
 * 3) 课表确认（可跳过）
 * 4) 生活服务（可跳过）
 * 5) 个性化（可跳过）
 * 6) 完成小结 + 开始使用
 *
 * 风格/材质不在此判：全部交给 NexioUI 组件与 [AppStyleSettings] / [AppMaterialSettings]。
 *
 * @param onDone 收尾（开始使用、或第 1 步「暂不同意」退出）。由调用方决定回退/关闭。
 * @param onOpenRoute 打开既有子路由（隐私、教务登录、导入、洗澡等）。
 */
@Composable
fun CampusSetupWizard(
    onDone: () -> Unit,
    onOpenRoute: (AppRoute) -> Unit,
) {
    val context = LocalContext.current
    // 进入时若是「已完成过」再次打开（设置页「重新运行」），从第一步重来并清掉完成标记。
    val wasDone = remember { CampusSetupState.isDone(context) }
    LaunchedEffect(Unit) {
        if (wasDone) CampusSetupState.reset(context)
    }
    var step by remember {
        mutableIntStateOf(if (wasDone) 0 else CampusSetupState.savedStep(context))
    }
    // 第 1 步协议同意：直接复用 PrivacyConsent 的同一份状态。
    var agreed by remember { mutableStateOf(PrivacyConsent.hasConsented()) }
    // 各步结果（内存）：index → 「已前往…」/「已完成」/「已跳过」
    val statuses = remember { mutableStateMapOf<Int, String>() }
    val appPrefs = remember { AppStorage.store("app_preferences") }

    fun goTo(target: Int) {
        step = target
        CampusSetupState.saveStep(context, target)
    }

    fun goNext() {
        when {
            step == 0 -> {
                // 与既有引导同口径：点继续即视为同意当前版本隐私政策。
                PrivacyConsent.setConsented()
                statuses[0] = "已同意隐私协议"
                goTo(1)
            }
            step < CampusSetupState.LAST_STEP -> {
                if (statuses[step] == null) statuses[step] = "已完成"
                goTo(step + 1)
            }
            else -> {
                CampusSetupState.markSeen(context)
                onDone()
            }
        }
    }

    fun skip() {
        if (step in 1..4) {
            statuses[step] = "已跳过"
            goTo(step + 1)
        }
    }

    DocumentPageScaffold(
        title = "初始化向导",
        onBack = { if (step > 0) goTo(step - 1) else onDone() },
    ) { scrollBehavior, _ ->
        val scrollBehaviorModifier = remember(scrollBehavior) {
            Modifier
                .collapsibleTopInset(scrollBehavior)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
        }
        Scaffold(topBar = {}) { paddingValues ->
            Box(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .then(scrollBehaviorModifier)
                        .padding(horizontal = 16.dp)
                        .padding(
                            top = paddingValues.calculateTopPadding() +
                                CollapsibleTopAppBarDefaults.CollapsedHeight +
                                pageTopExtra(isTablet = false, hasSmallTitle = false),
                            bottom = 132.dp,
                        ),
                ) {
                    Text(
                        text = "第 ${step + 1} / 6 步",
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    when (step) {
                        0 -> StepWelcome(
                            agreed = agreed,
                            onAgreedChange = { agreed = it },
                            onOpenPrivacy = { onOpenRoute(AppRoute.PrivacyPolicy) },
                        )
                        1 -> StepEduLogin(
                            onLogin = {
                                statuses[1] = "已前往教务登录"
                                onOpenRoute(AppRoute.QingdanEduLogin)
                            },
                        )
                        2 -> StepSchedule(
                            onImport = {
                                statuses[2] = "已前往文件导入"
                                onOpenRoute(AppRoute.ImportExport)
                            },
                        )
                        3 -> StepLife(
                            onShower = {
                                statuses[3] = "已前往洗澡绑定"
                                onOpenRoute(AppRoute.QingdanShower)
                            },
                        )
                        4 -> StepPersonalize(appPrefs = appPrefs)
                        else -> StepFinish(statuses = statuses)
                    }
                }

                // 底部按钮条：固定贴底，风格交给 Card / NexioUI 组件。
                Card(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (step > 0) {
                            FlatTextButton(
                                text = "上一步",
                                onClick = { goTo(step - 1) },
                                colors = ButtonDefaults.textButtonColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (step in 1..4) {
                            FlatTextButton(
                                text = "跳过",
                                onClick = { skip() },
                                colors = ButtonDefaults.textButtonColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (step == 0) {
                            FlatTextButton(
                                text = "暂不同意",
                                onClick = onDone,
                                colors = ButtonDefaults.textButtonColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Button(
                            onClick = { goNext() },
                            enabled = step != 0 || agreed,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.weight(1.4f),
                        ) {
                            Text(
                                text = if (step == CampusSetupState.LAST_STEP) "开始使用" else "下一步",
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── 第 1 步：欢迎 + 协议 ─────────────────────────────────────────────────────

@Composable
private fun StepWelcome(
    agreed: Boolean,
    onAgreedChange: (Boolean) -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    Text(
        text = "有事",
        color = NexioTheme.colorScheme.onSurface,
        fontSize = 34.sp,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = "本地优先，数据在自己手机上。",
        color = NexioTheme.colorScheme.onSurfaceVariant,
        fontSize = 15.sp,
    )
    Spacer(Modifier.height(16.dp))

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "隐私政策",
                summary = "查看本应用如何保护你的数据",
                onClick = onOpenPrivacy,
            )
            // TODO: 常见问题暂无独立路由，先做成不可点占位（不要编路由）。
            Text(
                text = "常见问题（即将上线）",
                color = NexioTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Text(
        text = "请先阅读并同意隐私政策，才能继续配置。",
        color = NexioTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
    )
    Spacer(Modifier.height(4.dp))
    // 复用既有组件作同意开关；同意状态即 PrivacyConsent 的同一份。
    SwitchPreference(
        title = "我已阅读并同意《隐私政策》",
        checked = agreed,
        onCheckedChange = onAgreedChange,
    )
}

// ── 第 2 步：教务登录 ────────────────────────────────────────────────────────

@Composable
private fun StepEduLogin(onLogin: () -> Unit) {
    SmallTitle(text = "教务登录")
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = "登录教务后，成绩、考试与学业分析会自动可用。",
                color = NexioTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            ArrowPreference(
                title = "前往教务网页登录",
                summary = "打开学校教务系统，由你自己完成登录",
                onClick = onLogin,
            )
        }
    }
}

// ── 第 3 步：课表确认 ────────────────────────────────────────────────────────

@Composable
private fun StepSchedule(onImport: () -> Unit) {
    val courseCount = remember {
        runCatching { CourseRepository.getInstance().getAllCourses().size }.getOrNull()
    }
    SmallTitle(text = "课表确认")
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = when {
                    courseCount == null -> "导入后可在这里确认。"
                    courseCount > 0 -> "本机已有 $courseCount 门课程。"
                    else -> "本机暂无课程，导入后可在这里确认。"
                },
                color = NexioTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
            ArrowPreference(
                title = "从文件导入课表",
                summary = "支持 ICS 文件、分享口令等既有导入方式",
                onClick = onImport,
            )
        }
    }
}

// ── 第 4 步：生活服务 ────────────────────────────────────────────────────────

@Composable
private fun StepLife(onShower: () -> Unit) {
    SmallTitle(text = "生活服务")
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "绑定洗澡账号",
                summary = "登录后可查余额与用水状态",
                onClick = onShower,
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "宿舍电费",
                summary = "即将推出",
                enabled = false,
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "空调电费",
                summary = "即将推出",
                enabled = false,
            )
        }
    }
}

// ── 第 5 步：个性化 ──────────────────────────────────────────────────────────

@Composable
private fun StepPersonalize(appPrefs: com.haooz.chedule.data.storage.KeyValueStore) {
    var heroAutoplay by remember {
        mutableStateOf(appPrefs.getBoolean("campus_hero_autoplay", false))
    }
    var toolPanel by remember {
        mutableStateOf(appPrefs.getBoolean("campus_tool_panel_enabled", true))
    }

    SmallTitle(text = "界面风格")
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            AppStyleSettings.entries.forEach { (key, label) ->
                ArrowPreference(
                    title = label,
                    summary = when {
                        AppStyleSettings.style == key -> "当前使用"
                        key == AppStyleSettings.MD -> "即将推出"
                        else -> null
                    },
                    enabled = key != AppStyleSettings.MD,
                    onClick = {
                        AppStyleSettings.apply(key)
                        appPrefs.edit { putString(AppStyleSettings.KEY_APP_STYLE, key) }
                    },
                )
            }
        }
    }

    SmallTitle(text = "材质效果")
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            AppMaterialSettings.entries.forEach { (level, label) ->
                ArrowPreference(
                    title = label,
                    summary = when {
                        AppStyleSettings.isMinimal() -> "极简风格下不可用"
                        AppMaterialSettings.level == level -> "当前使用"
                        else -> null
                    },
                    enabled = !AppStyleSettings.isMinimal(),
                    onClick = {
                        AppMaterialSettings.apply(level)
                        appPrefs.edit { putString(AppMaterialSettings.KEY_APP_MATERIAL, level) }
                    },
                )
            }
        }
    }

    SmallTitle(text = "首页功能")
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            SwitchPreference(
                title = "英雄卡自动轮播",
                summary = "校园页顶部卡片自动翻页（默认关）",
                checked = heroAutoplay,
                onCheckedChange = {
                    heroAutoplay = it
                    appPrefs.edit { putBoolean("campus_hero_autoplay", it) }
                },
            )
            SwitchPreference(
                title = "显示工具面板",
                summary = "首页底部工具入口（默认开）",
                checked = toolPanel,
                onCheckedChange = {
                    toolPanel = it
                    appPrefs.edit { putBoolean("campus_tool_panel_enabled", it) }
                },
            )
        }
    }
}

// ── 第 6 步：完成 ────────────────────────────────────────────────────────────

@Composable
private fun StepFinish(statuses: Map<Int, String>) {
    val labels = listOf("隐私协议", "教务登录", "课表确认", "生活服务", "个性化")
    Text(
        text = "配置完成",
        color = NexioTheme.colorScheme.onSurface,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = "下面是你这次的选择，随时可以在设置里重新运行。",
        color = NexioTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
    )
    Spacer(Modifier.height(14.dp))
    SmallTitle(text = "配置小结")
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { index, label ->
                Text(
                    text = "$label：${statuses[index] ?: "已完成"}",
                    color = NexioTheme.colorScheme.onSurface,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

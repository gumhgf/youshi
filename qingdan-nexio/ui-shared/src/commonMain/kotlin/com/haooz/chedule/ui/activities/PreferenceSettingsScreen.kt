/** 偏好设置页面 - Screen */
package com.haooz.chedule.ui.activities

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.data.holiday.HolidayManager
import com.haooz.chedule.data.school.ScriptRepository
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.data.storage.getStringOrNull
import com.haooz.chedule.i18n.CommonStr
import com.haooz.chedule.i18n.PreferenceStr
import com.haooz.chedule.i18n.WeatherStr
import com.haooz.chedule.ui.basic.OverlayDropdownMenu
import com.haooz.nexioui.cardexpand.CardExpand
import com.haooz.chedule.ui.components.pageTopExtra
import com.haooz.chedule.ui.components.text.material.Text as Text
import com.haooz.chedule.ui.theme.KEY_MONET_COLOR
import com.haooz.chedule.ui.theme.LocalSystemDarkTheme
import com.haooz.chedule.ui.theme.isMonetColorAvailable
import com.haooz.chedule.ui.utils.AppMaterialSettings
import com.haooz.chedule.ui.utils.AppStyleSettings
import com.haooz.chedule.ui.utils.FeatureLog
import com.haooz.chedule.ui.utils.KEY_TODAY_INFO_CARDS
import com.haooz.chedule.ui.utils.PredictiveBackSettings
import com.haooz.chedule.ui.utils.rememberWeatherVisible
import com.haooz.chedule.uishared.resources.Res
import com.haooz.chedule.uishared.resources.theme_preview_light
import com.haooz.chedule.uishared.resources.theme_preview_night
import com.haooz.chedule.viewmodel.settingsViewModel
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.DropdownDefaults
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.window.isTabletWidth
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic

@Composable
fun PreferenceSettingsScreen(
    scrollBehavior: SharedScrollBehavior? = null,
    liquidGlassBackdrop: com.haooz.softglass.backdrop.GlassBackdrop? = null,
    /** 是否已授予定位权限（Android 宿主注入权限检查；桌面/iOS 恒 false） */
    hasLocationPermission: () -> Boolean = { false },
    /** 清空天气缓存（Android 宿主注入；桌面/iOS 空实现） */
    onInvalidateWeatherCache: () -> Unit = {},
    /** 隐藏最近任务卡片（Android 专有能力；宿主注入） */
    onSetTaskExcludedFromRecents: (Boolean) -> Unit = {},
    /** 是否展示「预测性返回动画」（仅 Android 有该能力） */
    showPredictiveBackAnimation: Boolean = true,
    /** 是否展示「隐藏后台」（仅 Android 有该能力） */
    showHideFromRecents: Boolean = true,
    /** 是否展示「莫奈取色」（仅 Android 支持动态取色） */
    showMonetColor: Boolean = true,
) {

    val eduPrefs = remember { AppStorage.store("edu_import_prefs") }
    var repoUrl by remember {
        mutableStateOf(ScriptRepository.getRepoUrl())
    }

    var holidaySource by remember { mutableStateOf(HolidayManager.holidaySource()) }

    val weatherPrefs = remember { AppStorage.store("weather_prefs") }
    // 旧值 "caiyun"/"itboy" 不再有对应实现，Source.from 会回落到融合源
    var weatherSource by remember { mutableStateOf(weatherPrefs.getString("weather_source", "fusion")) }
    // 天气定位摘要：有定位权限显示当前定位，否则回退显示上次定位
    val lastLocationName = weatherPrefs.getStringOrNull("last_location_name")
    val weatherHasPermission = hasLocationPermission()
    val weatherLocationSummary = when {
        weatherHasPermission ->
            if (lastLocationName != null) PreferenceStr.currentLocationS(lastLocationName)
            else PreferenceStr.currentLocationNone()
        lastLocationName != null -> PreferenceStr.lastLocationS(lastLocationName)
        else -> PreferenceStr.weatherNeedsLocation()
    }

    val themePrefs = remember { AppStorage.store("app_theme_prefs") }
    var themeMode by remember { mutableStateOf(themePrefs.getString("theme_mode", "system")) }
    var monetEnabled by remember { mutableStateOf(themePrefs.getBoolean(KEY_MONET_COLOR, false)) }
    // 自动（跟随系统）模式下，用系统当前主题决定高亮哪个色框
    val systemDark = LocalSystemDarkTheme.current ?: isSystemInDarkTheme()
    val effectiveDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }

    // SettingsViewModel 已去掉 Application（提醒时刻算法抠进 :core 后不再需要 Context），统一走 viewModel() 进 ViewModelStore
    val settingsViewModel = settingsViewModel()
    val defaultHomepage by settingsViewModel.defaultHomepage.collectAsState()
    val islandNotification by settingsViewModel.islandNotification.collectAsState()
    val reminderPrefs = remember { AppStorage.store("course_reminder_prefs") }
    // 默认值必须与 IslandNotificationHelper.DEFAULT_ISLAND_EXPAND_GLOW 保持一致
    var islandExpandGlowEnabled by remember {
        mutableStateOf(reminderPrefs.getBoolean("island_expand_glow_enabled", false))
    }
    val appPrefs = remember { AppStorage.store("app_preferences") }
    var hideBackground by remember {
        mutableStateOf(appPrefs.getBoolean("hide_background", false))
    }
    var hapticFeedbackEnabled by remember {
        mutableStateOf(
            appPrefs.getBoolean(com.haooz.chedule.ui.theme.KEY_HAPTIC_FEEDBACK, true)
        )
    }
    var appMaterialLevel by remember {
        mutableStateOf(
            appPrefs.getString(
                AppMaterialSettings.KEY_APP_MATERIAL,
                AppMaterialSettings.BEST
            )
        )
    }
    // 「真·渐进模糊」默认开；与档位同存 app_preferences，切换时同步全局状态
    var trueProgressiveBlurEnabled by remember {
        mutableStateOf(
            appPrefs.getBoolean(AppMaterialSettings.KEY_TRUE_PROGRESSIVE_BLUR, true)
        )
    }
    // 界面风格包（0.5.0）：读全局状态（组合期可观察，切档当场重组整页）。
    val minimalStyle = AppStyleSettings.isMinimal()
    // 统一限制：模糊能力不可用（Android API < 31）一律锁进无材质档；桌面 / iOS 恒支持不锁
    val materialLocked = !AppMaterialSettings.isMaterialSelectable()
    // 极简风格下材质强制无材质：展示口径与全局锁定一致（AppStyleSettings 已把
    // 内存档位压到 NONE，这里再兜一层，防本页 LaunchedEffect 把它顶回去）。
    // 存档档位本机不支持时显示降级后的实际档位（例如存档柔光的 API 31/32 机器）。
    val effectiveMaterialLevel = when {
        minimalStyle || materialLocked -> AppMaterialSettings.NONE
        AppMaterialSettings.isLevelCapable(appMaterialLevel) -> appMaterialLevel
        else -> AppMaterialSettings.level
    }
    // 启动时同步到全局，后续材质效果直接读 AppMaterialSettings.level；
    // 渐进模糊开关也在这里兜一次（未调 load() 的入口靠它对齐）。
    LaunchedEffect(Unit) {
        AppMaterialSettings.apply(effectiveMaterialLevel)
        AppMaterialSettings.applyTrueProgressiveBlur(trueProgressiveBlurEnabled)
    }

    val isTablet = isTabletWidth()
    val tabletHorizontalPadding = if (isTablet) 20.dp else 16.dp
    // 液态玻璃效果的透明下拉颜色（v0.6.1 ⑥）：
    // 玻璃/无材质档下条目底色本来就该让面板材质透上来，故容器色透明；
    // 但极简风格没有「面板材质」可透——面板是不透明纯黑/纯白，条目再用
    // 透明的 containerColor 就等于没有选中态，且文字色取 Nexio 的
    // onSurfaceContainer，跟 M3 面板底撞在一起后「极简深色」下几乎读不出。
    // 极简档改用极简配色自己的 surfaceContainerHigh 作条目底（深色 #111111、
    // 浅色近白），选中态用极简强调红 error（QdMinimalPalette.accent 同源）。
    val minimalTheme = NexioTheme.colorScheme
    val liquidGlassDropdownColors = if (minimalStyle) {
        DropdownDefaults.dropdownColors(
            containerColor = minimalTheme.surfaceContainerHigh,
            selectedContainerColor = minimalTheme.surfaceContainerHigh,
            selectedContentColor = minimalTheme.error,
            selectedSummaryColor = minimalTheme.error,
            selectedIndicatorColor = minimalTheme.error,
        )
    } else {
        DropdownDefaults.dropdownColors(
            containerColor = Color.Transparent,
            selectedContainerColor = Color.Transparent,
        )
    }

    Scaffold(
        topBar = {}
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical()
                    .scrollEndHaptic(
                        hapticFeedbackType = HapticFeedbackType.TextHandleMove
                    )
                    .collapsibleTopInset(scrollBehavior)
                    .then(
                        scrollBehavior?.let { Modifier.nestedScroll(it.nestedScrollConnection) } ?: Modifier
                    ),
                contentPadding = PaddingValues(
                    start = tabletHorizontalPadding,
                    end = tabletHorizontalPadding,
                    top = paddingValues.calculateTopPadding() + CollapsibleTopAppBarDefaults.CollapsedHeight +
                        pageTopExtra(isTablet, hasSmallTitle = false),
                    bottom = 60.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ThemeSelectionBox(
                            label = PreferenceStr.lightMode(),
                            drawableRes = Res.drawable.theme_preview_light,
                            selected = !effectiveDark,
                            onClick = onClick@ {
                                // 自动模式下点了与当前系统一致的框，保持自动
                                if (themeMode == "system" && !systemDark) return@onClick
                                themeMode = "light"
                                themePrefs.edit { putString("theme_mode", "light") }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeSelectionBox(
                            label = PreferenceStr.darkMode(),
                            drawableRes = Res.drawable.theme_preview_night,
                            selected = effectiveDark,
                            onClick = onClick@ {
                                // 自动模式下点了与当前系统一致的框，保持自动
                                if (themeMode == "system" && systemDark) return@onClick
                                themeMode = "dark"
                                themePrefs.edit { putString("theme_mode", "dark") }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // 界面风格包总开关（0.5.0）：玻璃 / 极简 / MD（灰置，
                            // 本版未实现）。切换即时全 app 生效并落盘；极简会连带
                            // 锁定材质为无材质、停用莫奈（见 AppStyleSettings）。
                            val styleEntry = DropdownEntry(
                                items = listOf(
                                    DropdownItem(
                                        text = PreferenceStr.styleGlass(),
                                        selected = AppStyleSettings.style == AppStyleSettings.GLASS,
                                        onClick = {
                                            FeatureLog.preference("app_style=glass")
                                            AppStyleSettings.apply(AppStyleSettings.GLASS)
                                            appPrefs.edit {
                                                putString(AppStyleSettings.KEY_APP_STYLE, AppStyleSettings.GLASS)
                                            }
                                        }
                                    ),
                                    DropdownItem(
                                        text = PreferenceStr.styleMinimal(),
                                        selected = AppStyleSettings.style == AppStyleSettings.MINIMAL,
                                        onClick = {
                                            FeatureLog.preference("app_style=minimal")
                                            AppStyleSettings.apply(AppStyleSettings.MINIMAL)
                                            appPrefs.edit {
                                                putString(AppStyleSettings.KEY_APP_STYLE, AppStyleSettings.MINIMAL)
                                            }
                                        }
                                    ),
                                    DropdownItem(
                                        text = PreferenceStr.styleMdComingSoon(),
                                        enabled = false,
                                        selected = false,
                                        onClick = {},
                                    ),
                                )
                            )
                            OverlayDropdownMenu(
                                title = PreferenceStr.appStylePack(),
                                entry = styleEntry,
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )
                            // 线框圆角（0.5.4）：极简线框控件的统一圆角令牌，
                            // 四档即时生效并落盘；非极简时置灰（同莫奈先例）。
                            val cornerLabels = mapOf(
                                AppStyleSettings.CORNER_SQUARE to PreferenceStr.cornerSquare(),
                                AppStyleSettings.CORNER_SLIGHT to PreferenceStr.cornerSlight(),
                                AppStyleSettings.CORNER_ROUND to PreferenceStr.cornerRound(),
                                AppStyleSettings.CORNER_LARGE to PreferenceStr.cornerLarge(),
                            )
                            val cornerEntry = DropdownEntry(
                                items = AppStyleSettings.cornerEntries.map { (tier, _) ->
                                    DropdownItem(
                                        text = cornerLabels[tier] ?: tier,
                                        selected = AppStyleSettings.cornerTier == tier,
                                        onClick = {
                                            FeatureLog.preference("minimal_corner=$tier")
                                            AppStyleSettings.applyCorner(tier)
                                            appPrefs.edit {
                                                putString(AppStyleSettings.KEY_MINIMAL_CORNER, tier)
                                            }
                                        }
                                    )
                                }
                            )
                            OverlayDropdownMenu(
                                title = PreferenceStr.minimalCorner(),
                                entry = cornerEntry,
                                summary = if (minimalStyle) null else PreferenceStr.cornerOnlyInMinimal(),
                                enabled = minimalStyle,
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )
                            // 导航栏圆角（0.5.5）：底栏独立一档（跟随线框圆角
                            // 为缺省、升级零变化；全圆 = 恢复胶囊观感），只
                            // 管辖底栏容器/圆钮/选中药丸；非极简置灰同上。
                            val navCornerLabels = mapOf(
                                AppStyleSettings.NAV_FOLLOW to PreferenceStr.navCornerFollow(),
                                AppStyleSettings.CORNER_SQUARE to PreferenceStr.cornerSquare(),
                                AppStyleSettings.CORNER_SLIGHT to PreferenceStr.cornerSlight(),
                                AppStyleSettings.CORNER_ROUND to PreferenceStr.cornerRound(),
                                AppStyleSettings.CORNER_LARGE to PreferenceStr.cornerLarge(),
                                AppStyleSettings.NAV_CAPSULE to PreferenceStr.navCornerCapsule(),
                            )
                            val navCornerEntry = DropdownEntry(
                                items = AppStyleSettings.navCornerEntries.map { (tier, _) ->
                                    DropdownItem(
                                        text = navCornerLabels[tier] ?: tier,
                                        selected = AppStyleSettings.navCornerTier == tier,
                                        onClick = {
                                            FeatureLog.preference("minimal_nav_corner=$tier")
                                            AppStyleSettings.applyNavCorner(tier)
                                            appPrefs.edit {
                                                putString(AppStyleSettings.KEY_MINIMAL_NAV_CORNER, tier)
                                            }
                                        }
                                    )
                                }
                            )
                            OverlayDropdownMenu(
                                title = PreferenceStr.minimalNavCorner(),
                                entry = navCornerEntry,
                                summary = if (minimalStyle) null else PreferenceStr.cornerOnlyInMinimal(),
                                enabled = minimalStyle,
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )
                            SwitchPreference(
                                title = PreferenceStr.autoDarkMode(),
                                checked = themeMode == "system",
                                onCheckedChange = { on ->
                                    if (on) {
                                        themeMode = "system"
                                        themePrefs.edit { putString("theme_mode", "system") }
                                    } else {
                                        themeMode = "light"
                                        themePrefs.edit { putString("theme_mode", "light") }
                                    }
                                }
                            )
                            if (showMonetColor) {
                                SwitchPreference(
                                    title = PreferenceStr.monetColor(),
                                    summary = when {
                                        // 极简风格下莫奈不生效：置灰并注明（0.5.0）。
                                        minimalStyle -> PreferenceStr.monetDisabledInMinimal()
                                        isMonetColorAvailable() -> PreferenceStr.monetColorSummary()
                                        else -> PreferenceStr.monetColorUnavailable()
                                    },
                                    checked = monetEnabled && isMonetColorAvailable() && !minimalStyle,
                                    enabled = isMonetColorAvailable() && !minimalStyle,
                                    onCheckedChange = {
                                        monetEnabled = it
                                        themePrefs.edit { putBoolean(KEY_MONET_COLOR, it) }
                                    }
                                )
                            }
                            var toolPanel by remember {
                                mutableStateOf(
                                    AppStorage.store("app_preferences")
                                        .getBoolean("campus_tool_panel_enabled", true)
                                )
                            }
                            SwitchPreference(
                                title = "常用工具面板",
                                summary = "底栏上方小把手，上滑或点按展开常用工具",
                                checked = toolPanel,
                                onCheckedChange = { on ->
                                    toolPanel = on
                                    AppStorage.store("app_preferences")
                                        .edit { putBoolean("campus_tool_panel_enabled", on) }
                                },
                            )
                            // ── 0.7.3 电费卡显示与缓存时长（四档循环切换）──
                            var powerMode by remember {
                                mutableStateOf(com.haooz.chedule.ui.components.PowerCardPrefs.mode())
                            }
                            OverlayDropdownMenu(
                                title = "电费卡显示",
                                entry = DropdownEntry(items = listOf(
                                            DropdownItem(
                                                text = "都显示",
                                                selected = powerMode == "both",
                                                onClick = {
                                                    powerMode = "both"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setMode("both")
                                                },
                                            ),
                                            DropdownItem(
                                                text = "只显示宿舍电费",
                                                selected = powerMode == "dorm",
                                                onClick = {
                                                    powerMode = "dorm"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setMode("dorm")
                                                },
                                            ),
                                            DropdownItem(
                                                text = "只显示空调电费",
                                                selected = powerMode == "ac",
                                                onClick = {
                                                    powerMode = "ac"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setMode("ac")
                                                },
                                            ),
                                            DropdownItem(
                                                text = "隐藏概览（保留服务入口）",
                                                selected = powerMode == "none",
                                                onClick = {
                                                    powerMode = "none"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setMode("none")
                                                },
                                            ),
                                )),
                                summary = com.haooz.chedule.ui.components.PowerCardPrefs.modeLabel(powerMode),
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )
                            var cacheTtlStr by remember {
                                mutableStateOf(com.haooz.chedule.ui.components.PowerCardPrefs.ttlMinutes().toString())
                            }
                            OverlayDropdownMenu(
                                title = "电费缓存时长",
                                entry = DropdownEntry(items = listOf(
                                            DropdownItem(
                                                text = "1 分钟",
                                                selected = cacheTtlStr == "1",
                                                onClick = {
                                                    cacheTtlStr = "1"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setTtlMinutes(1)
                                                },
                                            ),
                                            DropdownItem(
                                                text = "5 分钟",
                                                selected = cacheTtlStr == "5",
                                                onClick = {
                                                    cacheTtlStr = "5"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setTtlMinutes(5)
                                                },
                                            ),
                                            DropdownItem(
                                                text = "15 分钟",
                                                selected = cacheTtlStr == "15",
                                                onClick = {
                                                    cacheTtlStr = "15"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setTtlMinutes(15)
                                                },
                                            ),
                                            DropdownItem(
                                                text = "30 分钟",
                                                selected = cacheTtlStr == "30",
                                                onClick = {
                                                    cacheTtlStr = "30"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setTtlMinutes(30)
                                                },
                                            ),
                                )),
                                summary = "$cacheTtlStr 分钟（过期才拉新）",
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )
                            // ── 0.7.3 英雄卡迷你图：类型 + 数据源 ──
                            var heroChart by remember {
                                mutableStateOf(com.haooz.chedule.ui.components.PowerCardPrefs.heroChart())
                            }
                            OverlayDropdownMenu(
                                title = "英雄卡图形",
                                entry = DropdownEntry(items = listOf(
                                            DropdownItem(
                                                text = "平滑曲线",
                                                selected = heroChart == "smooth",
                                                onClick = {
                                                    heroChart = "smooth"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setHeroChart("smooth")
                                                },
                                            ),
                                            DropdownItem(
                                                text = "折线",
                                                selected = heroChart == "line",
                                                onClick = {
                                                    heroChart = "line"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setHeroChart("line")
                                                },
                                            ),
                                            DropdownItem(
                                                text = "柱状",
                                                selected = heroChart == "bar",
                                                onClick = {
                                                    heroChart = "bar"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setHeroChart("bar")
                                                },
                                            ),
                                            DropdownItem(
                                                text = "不显示",
                                                selected = heroChart == "none",
                                                onClick = {
                                                    heroChart = "none"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setHeroChart("none")
                                                },
                                            ),
                                )),
                                summary = com.haooz.chedule.ui.components.PowerCardPrefs.heroChartLabel(heroChart),
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )
                            var heroSource by remember {
                                mutableStateOf(com.haooz.chedule.ui.components.PowerCardPrefs.heroSource())
                            }
                            OverlayDropdownMenu(
                                title = "图形数据源",
                                entry = DropdownEntry(items = listOf(
                                            DropdownItem(
                                                text = "每日用电量",
                                                selected = heroSource == "usage",
                                                onClick = {
                                                    heroSource = "usage"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setHeroSource("usage")
                                                },
                                            ),
                                            DropdownItem(
                                                text = "余额采样",
                                                selected = heroSource == "balance",
                                                onClick = {
                                                    heroSource = "balance"
                                                    com.haooz.chedule.ui.components.PowerCardPrefs.setHeroSource("balance")
                                                },
                                            ),
                                )),
                                summary = com.haooz.chedule.ui.components.PowerCardPrefs.heroSourceLabel(heroSource),
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )
                        }
                    }
                }
                // 材质卡片：档位行在平台锁定时隐藏，真·渐进模糊与岛光开关按各自条件显示
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // 平台锁定档位时不给切换入口（鸿蒙：玻璃能力固定）
                            if (AppMaterialSettings.lockedLevel == null) {
                                val appMaterialEntry = DropdownEntry(
                                    items = (if (materialLocked) {
                                        // 锁定态只留无材质一项，其余档位点不到
                                        listOf(
                                            AppMaterialSettings.NONE to
                                                AppMaterialSettings.labelOf(AppMaterialSettings.NONE)
                                        )
                                    } else {
                                        // 本机能力只到清透磨砂时，柔光 / 液态项置灰不可选
                                        AppMaterialSettings.entries
                                    }).map { (value, label) ->
                                        DropdownItem(
                                            text = label,
                                            // 极简风格下材质被风格包锁定；本机能力不够的档位也置灰。
                                            enabled = !minimalStyle &&
                                                AppMaterialSettings.isLevelCapable(value),
                                            selected = effectiveMaterialLevel == value,
                                            onClick = {
                                                FeatureLog.preference("app_material=$value")
                                                appMaterialLevel = value
                                                AppMaterialSettings.apply(value)
                                                appPrefs.edit {
                                                    putString(AppMaterialSettings.KEY_APP_MATERIAL, value)
                                                }
                                            }
                                        )
                                    }
                                )
                                OverlayDropdownMenu(
                                    title = PreferenceStr.appMaterialEffect(),
                                    // summary 为空时自动显示当前选中档位；锁定态给出原因
                                    summary = when {
                                        minimalStyle -> PreferenceStr.materialLockedInMinimal()
                                        materialLocked -> PreferenceStr.materialLockedSummary()
                                        else -> null
                                    },
                                    entry = appMaterialEntry,
                                    collapseOnSelection = true,
                                    liquidGlassBackdrop = liquidGlassBackdrop,
                                    dropdownColors = liquidGlassDropdownColors,
                                )
                            }
                            // 与「应用材质效果」同一张卡片：默认开启，无材质档（含能力锁定）时禁用
                            SwitchPreference(
                                title = PreferenceStr.trueProgressiveBlur(),
                                summary = if (effectiveMaterialLevel == AppMaterialSettings.NONE) {
                                    PreferenceStr.trueProgressiveBlurDisabled()
                                } else { null },
                                checked = trueProgressiveBlurEnabled,
                                enabled = effectiveMaterialLevel != AppMaterialSettings.NONE,
                                onCheckedChange = { enabled ->
                                    FeatureLog.preference("true_progressive_blur=$enabled")
                                    trueProgressiveBlurEnabled = enabled
                                    AppMaterialSettings.applyTrueProgressiveBlur(enabled)
                                    appPrefs.edit {
                                        putBoolean(AppMaterialSettings.KEY_TRUE_PROGRESSIVE_BLUR, enabled)
                                    }
                                }
                            )
                            CardExpand(visible = islandNotification) {
                                SwitchPreference(
                                    title = PreferenceStr.superIslandGlow(),
                                    summary = PreferenceStr.superIslandGlowSummary(),
                                    checked = islandExpandGlowEnabled,
                                    onCheckedChange = {
                                        islandExpandGlowEnabled = it
                                        reminderPrefs.edit { putBoolean("island_expand_glow_enabled", it) }
                                    }
                                )
                            }
                        }
                    }
                }

                // 今日页「课程卡自动收起」（0.8.x 派活清单 §四 首页新增）：
                // 当日无课、或全部课已结束满 N 分钟 → 课程区收起；设置里可关、延迟 10/20/30。
                item {
                    SmallTitle(text = "今日页")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            var collapseOn by remember {
                                mutableStateOf(
                                    com.haooz.chedule.ui.activities.today.TodayCourseCollapseSettings.enabled
                                )
                            }
                            SwitchPreference(
                                title = "课程卡自动收起",
                                summary = "当日无课、或全部课程结束一段时间后收起给下方腾位置",
                                checked = collapseOn,
                                onCheckedChange = {
                                    collapseOn = it
                                    com.haooz.chedule.ui.activities.today.TodayCourseCollapseSettings.updateEnabled(it)
                                }
                            )
                            var collapseDelay by remember {
                                mutableStateOf(
                                    com.haooz.chedule.ui.activities.today.TodayCourseCollapseSettings.delayMinutes
                                )
                            }
                            val delayEntry = DropdownEntry(
                                items = com.haooz.chedule.ui.activities.today.TodayCourseCollapseSettings.delayOptions
                                    .map { d ->
                                        DropdownItem(
                                            text = "$d 分钟",
                                            selected = collapseDelay == d,
                                            onClick = {
                                                collapseDelay = d
                                                com.haooz.chedule.ui.activities.today.TodayCourseCollapseSettings
                                                    .updateDelayMinutes(d)
                                            }
                                        )
                                    }
                            )
                            OverlayDropdownMenu(
                                title = "收起延迟",
                                summary = "全部课程结束后再过多久收起",
                                entry = delayEntry,
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )
                        }
                    }
                }

                item {
                    SmallTitle(
                        text = PreferenceStr.appSettings(),
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val homepageEntry = DropdownEntry(
                                items = listOf(
                                    DropdownItem(
                                        text = CommonStr.today(),
                                        selected = defaultHomepage == "今日",
                                        onClick = {
                                            FeatureLog.preference("default_homepage=今日")
                                            settingsViewModel.setDefaultHomepage("今日")
                                        }
                                    ),
                                    DropdownItem(
                                        text = PreferenceStr.schedule(),
                                        selected = defaultHomepage == "课程表",
                                        onClick = {
                                            FeatureLog.preference("default_homepage=课程表")
                                            settingsViewModel.setDefaultHomepage("课程表")
                                        }
                                    ),
                                )
                            )

                            OverlayDropdownMenu(
                                title = PreferenceStr.defaultHomepage(),
                                summary = PreferenceStr.defaultHomepageSummary(),
                                entry = homepageEntry,
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            var predictiveBackEnabled by remember {
                                mutableStateOf(
                                    appPrefs.getBoolean(
                                        PredictiveBackSettings.KEY_PREDICTIVE_BACK_ANIMATION,
                                        true
                                    )
                                )
                            }
                            if (showPredictiveBackAnimation) {
                                SwitchPreference(
                                    title = PreferenceStr.predictiveBack(),
                                    summary = PreferenceStr.predictiveBackSummary(),
                                    checked = predictiveBackEnabled,
                                    onCheckedChange = {
                                        predictiveBackEnabled = it
                                        PredictiveBackSettings.enabled = it
                                        appPrefs.edit {
                                            putBoolean(
                                                PredictiveBackSettings.KEY_PREDICTIVE_BACK_ANIMATION,
                                                it
                                            )
                                        }
                                    }
                                )
                            }
                            val weatherVisible = rememberWeatherVisible()
                            SwitchPreference(
                                title = PreferenceStr.showWeather(),
                                summary = PreferenceStr.showWeatherSummary(),
                                checked = weatherVisible,
                                onCheckedChange = {
                                    appPrefs.edit { putBoolean(KEY_TODAY_INFO_CARDS, it) }
                                }
                            )
                            SwitchPreference(
                                title = PreferenceStr.hapticFeedback(),
                                summary = PreferenceStr.hapticFeedbackSummary(),
                                checked = hapticFeedbackEnabled,
                                onCheckedChange = {
                                    hapticFeedbackEnabled = it
                                    appPrefs.edit {
                                        putBoolean(
                                            com.haooz.chedule.ui.theme.KEY_HAPTIC_FEEDBACK,
                                            it
                                        )
                                    }
                                }
                            )
                            if (showHideFromRecents) {
                                SwitchPreference(
                                    title = PreferenceStr.hideFromRecents(),
                                    summary = PreferenceStr.hideFromRecentsSummary(),
                                    checked = hideBackground,
                                    onCheckedChange = {
                                        hideBackground = it
                                        appPrefs.edit { putBoolean("hide_background", it) }
                                        onSetTaskExcludedFromRecents(it)
                                    }
                                )
                            }
                        }
                    }
                }

                item {
                    SmallTitle(
                        text = PreferenceStr.dataSources(),
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val repoEntry = DropdownEntry(
                                items = listOf(
                                    DropdownItem(
                                        text = "Gitee",
                                        selected = repoUrl == ScriptRepository.GITEE_REPO_URL,
                                        onClick = {
                                            repoUrl = ScriptRepository.GITEE_REPO_URL
                                            eduPrefs.edit { putString("repo_url", repoUrl) }
                                        }
                                    ),
                                    DropdownItem(
                                        text = "GitHub",
                                        selected = repoUrl == ScriptRepository.GITHUB_REPO_URL,
                                        onClick = {
                                            repoUrl = ScriptRepository.GITHUB_REPO_URL
                                            eduPrefs.edit { putString("repo_url", repoUrl) }
                                        }
                                    ),
                                )
                            )

                            OverlayDropdownMenu(
                                title = PreferenceStr.eduRepoSource(),
                                summary = PreferenceStr.eduRepoSourceSummary(),
                                entry = repoEntry,
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )

                            val weatherSourceEntry = DropdownEntry(
                                items = listOf(
                                    "fusion" to WeatherStr.sourceFusion(),
                                    "xiaomi" to WeatherStr.sourceXiaomi(),
                                    "weathercn" to WeatherStr.sourceWeatherCn(),
                                    "openmeteo" to WeatherStr.sourceOpenMeteo(),
                                ).map { (key, label) ->
                                    DropdownItem(
                                        text = label,
                                        selected = weatherSource == key,
                                        onClick = {
                                            weatherSource = key
                                            weatherPrefs.edit { putString("weather_source", key) }
                                            onInvalidateWeatherCache()
                                        }
                                    )
                                }
                            )

                            OverlayDropdownMenu(
                                title = PreferenceStr.weatherDataSource(),
                                summary = weatherLocationSummary,
                                entry = weatherSourceEntry,
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )

                            val holidaySourceEntry = DropdownEntry(
                                items = listOf(
                                    DropdownItem(
                                        text = PreferenceStr.stateCouncil(),
                                        selected = holidaySource == HolidayManager.SOURCE_HOLIDAY_CALENDAR,
                                        onClick = {
                                            holidaySource = HolidayManager.SOURCE_HOLIDAY_CALENDAR
                                            HolidayManager.setHolidaySource(holidaySource)
                                        }
                                    ),
                                    DropdownItem(
                                        text = "APIHubs",
                                        selected = holidaySource == HolidayManager.SOURCE_APIHUBS,
                                        onClick = {
                                            holidaySource = HolidayManager.SOURCE_APIHUBS
                                            HolidayManager.setHolidaySource(holidaySource)
                                        }
                                    ),
                                )
                            )

                            OverlayDropdownMenu(
                                title = PreferenceStr.holidayDataSource(),
                                summary = PreferenceStr.holidayDataSourceSummary(),
                                entry = holidaySourceEntry,
                                collapseOnSelection = true,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                dropdownColors = liquidGlassDropdownColors,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 深浅色选择框：内嵌图片，点击手动切换 */
@Composable
private fun ThemeSelectionBox(
    label: String,
    drawableRes: DrawableResource,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 选中态：沿图片外圈空出 6dp，绘制一圈蓝色描边（G2 超椭圆圆角）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .continuousBorder(
                    width = 3.dp,
                    color = if (selected) NexioTheme.colorScheme.primary else Color.Transparent,
                    cornerRadius = 26.dp
                )
                .padding(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .continuousClip(20.dp)
            ) {
                Image(
                    painter = painterResource(drawableRes),
                    contentDescription = label,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            color = if (selected) NexioTheme.colorScheme.primary
            else NexioTheme.colorScheme.onSurfaceSecondary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

package com.haooz.chedule.ui.utils

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.data.storage.AppStorage

/**
 * 界面风格包总开关（0.5.0）：玻璃（现状）/ 极简（线框）/ MD（未实现，设置里灰置）。
 *
 * 一个风格是打包切换的五件套——色板、形状刻度、材质档、图标变体、动效语言：
 * - 色板/形状/图标/动效：主题与各控件读 [style]（组合期状态，即时生效）或
 *   nexioui 的 `LocalNexioMinimalStyle` 分支；
 * - 材质档：极简强制锁无材质——切入极简时把 [AppMaterialSettings] 的内存
 *   档位压到 NONE，切出时按用户持久化的材质偏好恢复。持久化键
 *   [AppMaterialSettings.KEY_APP_MATERIAL] 始终只存用户在玻璃包下选的档位，
 *   极简的锁定不落盘、不污染用户选择。
 *
 * 落盘：`app_preferences` 文件 [KEY_APP_STYLE] 键（与材质同文件）。
 */
object AppStyleSettings {

    const val KEY_APP_STYLE = "app_style_pack"

    /** 线框圆角档位键（0.5.4），与风格键同文件。 */
    const val KEY_MINIMAL_CORNER = "minimal_corner_tier"

    /** 导航栏圆角档位键（0.5.5），与风格键同文件。 */
    const val KEY_MINIMAL_NAV_CORNER = "minimal_nav_corner"
    private const val PREFS_NAME = "app_preferences"

    const val GLASS = "glass"
    const val MINIMAL = "minimal"
    const val MD = "md"

    /** 当前风格；组合期可读，写入走 [apply]。 */
    var style: String by mutableStateOf(MINIMAL)
        private set

    fun isMinimal(): Boolean = style == MINIMAL

    /** 设置页三档展示（MD 本版未实现，设置侧灰置、点击不生效）。 */
    val entries: List<Pair<String, String>>
        get() = listOf(
            GLASS to "玻璃",
            MINIMAL to "极简",
            MD to "MD（即将推出）",
        )

    fun labelOf(style: String): String =
        entries.firstOrNull { it.first == style }?.second ?: "玻璃"

    // —— 线框圆角（0.5.4）：极简线框控件的统一圆角令牌，四档 ——
    // 直角 0 / 微圆 4 / 圆润 8 / 大圆 16dp。缺省微圆 = 0.5.0 写死刻度，
    // 老用户升级无感。经 Theme 提供的 LocalNexioMinimalCorner 下发到
    // nexioui 控件；清单侧代码可直接读 [minimalCornerDp]。

    const val CORNER_SQUARE = "square"
    const val CORNER_SLIGHT = "slight"
    const val CORNER_ROUND = "round"
    const val CORNER_LARGE = "large"

    /** 当前圆角档位；组合期可读，写入走 [applyCorner]（落盘由调用方负责）。 */
    var cornerTier: String by mutableStateOf(CORNER_SLIGHT)
        private set

    val cornerEntries: List<Pair<String, String>>
        get() = listOf(
            CORNER_SQUARE to "直角",
            CORNER_SLIGHT to "微圆",
            CORNER_ROUND to "圆润",
            CORNER_LARGE to "大圆",
        )

    fun cornerLabelOf(tier: String): String =
        cornerEntries.firstOrNull { it.first == tier }?.second ?: "微圆"

    /** 档位 → dp 数值（形状令牌的唯一定义处）。 */
    fun cornerDpOf(tier: String): Float = when (tier) {
        CORNER_SQUARE -> 0f
        CORNER_ROUND -> 8f
        CORNER_LARGE -> 16f
        else -> 4f
    }

    val minimalCornerDp: Float
        get() = cornerDpOf(cornerTier)

    fun applyCorner(tier: String) {
        cornerTier = normalizeCorner(tier)
    }

    private fun normalizeCorner(tier: String): String = when (tier) {
        CORNER_SQUARE, CORNER_SLIGHT, CORNER_ROUND, CORNER_LARGE -> tier
        else -> CORNER_SLIGHT
    }

    // —— 导航栏圆角（0.5.5）：底栏独立于线框圆角的一档 ——
    // 用户要求底栏圆角与其他线框控件分开设置。六档：跟随线框圆角
    // （缺省，升级零变化）/ 直角 / 微圆 / 圆润 / 大圆 / 全圆（胶囊，
    // 恢复 0.5.4 之前的底栏观感）。管辖只有底栏：手机底栏胶囊容器、
    // 「我的」圆钮、选中药丸裁剪；卡片/弹层/回到今天钮仍归线框圆角。
    // 经 Theme 解析后由 LocalNexioMinimalNavCorner 下发（跟随档在
    // 下发前解析成与线框圆角同值，全圆档下发胶囊哨兵）。

    const val NAV_FOLLOW = "follow"
    const val NAV_CAPSULE = "capsule"

    /** 当前导航栏圆角档位；组合期可读，写入走 [applyNavCorner]。 */
    var navCornerTier: String by mutableStateOf(NAV_FOLLOW)
        private set

    val navCornerEntries: List<Pair<String, String>>
        get() = listOf(
            NAV_FOLLOW to "跟随线框圆角",
            CORNER_SQUARE to "直角",
            CORNER_SLIGHT to "微圆",
            CORNER_ROUND to "圆润",
            CORNER_LARGE to "大圆",
            NAV_CAPSULE to "全圆",
        )

    fun navCornerLabelOf(tier: String): String =
        navCornerEntries.firstOrNull { it.first == tier }?.second ?: "跟随线框圆角"

    fun applyNavCorner(tier: String) {
        navCornerTier = normalizeNavCorner(tier)
    }

    private fun normalizeNavCorner(tier: String): String = when (tier) {
        NAV_FOLLOW, CORNER_SQUARE, CORNER_SLIGHT, CORNER_ROUND, CORNER_LARGE, NAV_CAPSULE -> tier
        else -> NAV_FOLLOW
    }

    /**
     * 切换风格：更新全局状态 + 同步材质锁定。持久化由调用方写
     * （与材质档位同一口径：设置页负责落盘）。
     */
    fun apply(style: String) {
        this.style = normalize(style)
        applyMaterialLock()
    }

    /** 启动时从偏好载入（须在 [AppMaterialSettings.load] 之后调用，锁定才压得住）。 */
    fun load() {
        val store = AppStorage.store(PREFS_NAME)
        style = normalize(store.getString(KEY_APP_STYLE, MINIMAL))
        cornerTier = normalizeCorner(store.getString(KEY_MINIMAL_CORNER, CORNER_SLIGHT))
        navCornerTier = normalizeNavCorner(store.getString(KEY_MINIMAL_NAV_CORNER, NAV_FOLLOW))
        applyMaterialLock()
    }

    /**
     * 极简 → 材质内存档位强制 NONE；其余风格 → 恢复用户持久化的材质档位。
     * 只动 [AppMaterialSettings] 的内存状态，不写偏好文件。
     */
    private fun applyMaterialLock() {
        if (style == MINIMAL) {
            AppMaterialSettings.apply(AppMaterialSettings.NONE)
        } else {
            val userLevel = AppStorage.store(PREFS_NAME)
                .getString(AppMaterialSettings.KEY_APP_MATERIAL, AppMaterialSettings.BEST)
            AppMaterialSettings.apply(userLevel)
        }
    }

    /** 非法值回落玻璃；MD 本版未实现，落盘值是 md 时也回落玻璃（防外部写入卡死在未实现风格）。 */
    private fun normalize(style: String): String = when (style) {
        GLASS, MINIMAL -> style
        else -> GLASS
    }
}

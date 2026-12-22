package com.haooz.chedule.ui.utils

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.i18n.MiscStr
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.GlassFill
import com.haooz.softglass.glass.GlassTone
import com.haooz.softglass.glass.SoftGlassStyle
import com.haooz.softglass.glass.ThemeFill
import com.haooz.softglass.GlassMaterialLevel
import com.haooz.softglass.surfaceAlpha
import com.haooz.softglass.tuning
import com.haooz.softglass.platform.isRenderEffectSupported
import com.haooz.softglass.platform.isSoftGlassShaderAvailable
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.material.NexioMaterialLevel

/**
 * 应用材质质量档（柔光玻璃 / 液态玻璃 / 清透磨砂 / 无材质），玻璃模糊、折射、边光都读它；默认柔光玻璃。
 * 顶栏「真·渐进模糊」是独立开关 [trueProgressiveBlur]，不占用档位。
 *
 * 液态玻璃与柔光共用几何 / 边光 / 底色，折射换成液态位移场、调色换成清透口径
 * （见 `SoftGlassStyle.liquidClear`）；模糊压低一档（小控件 4dp、面板与对话框 8dp），
 * 见 [GlassMaterialLevel.LIQUID]。
 *
 * 玻璃由「模糊」与「着色」两段能力组成：RenderEffect 负责模糊（API ≥ 31），softglass 运行时
 * AGSL shader 负责着色 / 折射（API ≥ 33）。门槛按档判定，不做一刀切：
 *
 * - 柔光 / 液态：折射、边光、玻璃体都靠 AGSL → 两段能力缺一不可（[isGlassCapable]）；
 * - 清透磨砂：折射与边光已关（见 `GlassMaterialLevel.FROSTED`），只剩「模糊 + 磨砂膜」，
 *   缺着色时 blur 照常合成、底色由组件自己的表面色块顶住 → 只要模糊（[isFrostedCapable]）；
 * - 课程卡：壁纸采样面恒由 AGSL 绘制，缺着色直接没有玻璃 → 单独判 [isCardGlassAvailable]。
 *
 * [normalize] 按档降级：柔光 / 液态缺着色落到清透磨砂，连模糊都没有才落到无材质。
 */
object AppMaterialSettings {

    const val KEY_APP_MATERIAL = "app_material"
    /** 顶栏「真·渐进模糊」开关的持久化键（默认开启）。 */
    const val KEY_TRUE_PROGRESSIVE_BLUR = "true_progressive_blur"
    private const val PREFS_NAME = "app_preferences"

    const val BEST = "best"
    const val LIQUID = "liquid"
    const val BALANCED = "balanced"
    const val NONE = "none"

    /** 液态档课卡白膜的额外降幅（pp）。 */
    private const val LIQUID_CARD_SURFACE_ALPHA_DROP = 0.04f

    private fun materialLevel(): GlassMaterialLevel = when (level) {
        BEST -> GlassMaterialLevel.SOFT
        LIQUID -> GlassMaterialLevel.LIQUID
        NONE -> GlassMaterialLevel.NONE
        else -> GlassMaterialLevel.FROSTED
    }

    /** 当前档位对应的 softglass 材质档，供主题一次下发。 */
    fun glassLevel(): GlassMaterialLevel = materialLevel()

    /**
     * 柔光 / 液态两档的玻璃渲染能力：模糊（RenderEffect，Android API ≥ 31）与
     * 着色 / 折射（softglass 运行时 AGSL shader，Android API ≥ 33）缺一不可。
     *
     * 这两档的折射、边光、玻璃体都由着色器画；缺着色会只剩一块没有折射的膜，
     * 与档位名不符，所以按不完整处理。清透磨砂的门槛见 [isFrostedCapable]。
     */
    fun isGlassCapable(): Boolean = isFrostedCapable() && isSoftGlassShaderAvailable()

    /**
     * 清透磨砂档的能力门槛：只要 RenderEffect 模糊（Android API ≥ 31）。
     *
     * 磨砂档已关闭折射与边光，着色器缺席时浮层的 blur 照常合成、底色由组件自己的表面色块顶住，
     * 观感就是「模糊 + 磨砂膜」；唯一退让是课程卡没有壁纸采样面（见 [isCardGlassAvailable]）。
     */
    fun isFrostedCapable(): Boolean = isRenderEffectSupported()

    /**
     * 课程卡能否挂玻璃：卡片的壁纸采样面由 AGSL 绘制，需要 API ≥ 33；无材质档自然不可用。
     *
     * 缺着色时卡片退回纯色（[com.haooz.chedule.ui.components.rememberSoftGlassSurface] 返回 null），
     * 外观页的卡片模糊 / 折射滑杆据此置灰。
     */
    fun isCardGlassAvailable(): Boolean = level != NONE && isSoftGlassShaderAvailable()

    /** 某一档在当前机器上是否可用（无材质恒可用），供设置页按档展示。 */
    fun isLevelCapable(level: String): Boolean = when (level) {
        NONE -> true
        BALANCED -> isFrostedCapable()
        BEST, LIQUID -> isGlassCapable()
        else -> false
    }

    /** 档位是否可切换：平台未锁定且本机至少支持清透磨砂。 */
    fun isMaterialSelectable(): Boolean = lockedLevel == null && isFrostedCapable()

    // Pair.first 是持久化数据键（BEST/LIQUID/BALANCED/...），Pair.second 是展示名；按当前语言取值，不缓存
    val entries: List<Pair<String, String>>
        get() = listOf(
            BEST to MiscStr.materialBest(),
            LIQUID to MiscStr.materialLiquid(),
            BALANCED to MiscStr.materialBalanced(),
            NONE to MiscStr.materialNone(),
        )

    /** 当前档位；组合期可读，写入走 [apply]。 */
    var level: String by mutableStateOf(BEST)
        private set

    /**
     * 把已归一化的档位同步给 nexioui 的门面（按钮 / 底栏 / 弹窗等库内控件读它）。
     * 存盘 / 载入 / 平台锁定都从这里走，保证库内控件在首帧前拿到同一档位。
     */
    private fun syncGlassConsumers() {
        NexioMaterial.level = when (materialLevel()) {
            GlassMaterialLevel.SOFT -> NexioMaterialLevel.Soft
            GlassMaterialLevel.LIQUID -> NexioMaterialLevel.Liquid
            GlassMaterialLevel.FROSTED -> NexioMaterialLevel.Frosted
            GlassMaterialLevel.NONE -> NexioMaterialLevel.None
        }
    }

    /**
     * 顶栏「真·渐进模糊」开关（默认开启）。
     * 开 → AGSL 逐像素半径渐变的真渐进；关 → 等值 blur + alpha 淡出的轻量假渐进。
     * 无材质档走渐变遮罩，此开关对它无效（设置页会置灰）。
     * 组合期可读：Theme 下发 `progressiveBlurUseFake()` 时读它，切开关要当场重算。
     */
    var trueProgressiveBlur: Boolean by mutableStateOf(true)
        private set

    /**
     * 平台锁定的档位（null = 用户可选）。锁定后 [normalize] 一律返回它，
     * 设置页也不展示切换入口。鸿蒙锁 [BEST]：那边玻璃能力固定，不暴露档位。
     */
    var lockedLevel: String? = null
        private set

    fun lockTo(level: String) {
        lockedLevel = level
        this.level = level
        syncGlassConsumers()
    }

    fun labelOf(level: String): String =
        entries.firstOrNull { it.first == level }?.second ?: MiscStr.materialBest()

    /** 按钮 / 低栏背景板折射：柔光玻璃与液态玻璃档保留，其余档关闭。 */
    fun chromeLensEnabled(): Boolean = level == BEST || level == LIQUID

    /** 是否柔光玻璃档（折射 + 低模糊那一档）。 */
    fun isBestTier(): Boolean = level == BEST

    /** 是否液态玻璃档：折射换位移场，调色走清透口径，模糊比柔光档低一档。 */
    fun isLiquidTier(): Boolean = level == LIQUID

    /**
     * 悬浮控件（顶栏按钮、胶囊这类）的玻璃样式：直接复用 nexioui 的唯一实现，避免两套档位规则漂移。
     *
     * 磨砂档无折射且关方向光；柔光 / 液态两者都留，液态把折射换位移场、调色走清透口径。
     */
    fun chromeGlassStyle(
        base: SoftGlassStyle,
        isDark: Boolean,
        fill: GlassFill = ThemeFill,
        tone: GlassTone = BrightTone,
    ): SoftGlassStyle = NexioMaterial.chromeGlassStyle(
        base = base,
        isDark = isDark,
        fill = fill,
        tone = tone,
    )

    /** 是否无材质档：玻璃模糊 / 折射 / vibrancy 全关，渐进模糊降级为渐变遮罩。 */
    fun isNoneTier(): Boolean = level == NONE

    /** 玻璃材质总开关（无材质档 false）：玻璃件的 vibrancy / 硬编码模糊与折射一并关闭。 */
    fun glassEffectsEnabled(): Boolean = level != NONE

    /** 玻璃件采样模糊半径（dp），档位口径由 :softglass 提供。 */
    fun glassBlurDp(): Float = materialLevel().tuning().blurDp

    /** 弹出面板展开态采样模糊半径（dp）。 */
    fun glassPanelBlurDp(): Float = materialLevel().tuning().panelBlurDp

    /** 对话框 / 贴底弹窗玻璃的采样模糊半径（dp）。 */
    fun glassDialogBlurDp(): Float = materialLevel().tuning().dialogBlurDp

    /** 玻璃底色 alpha，无材质档改实色。 */
    fun glassSurfaceAlpha(milledAlpha: Float, isLight: Boolean): Float =
        materialLevel().surfaceAlpha(milledAlpha, isLight)

    /** 无材质档玻璃面实色化：半透明底色换成不透明（[baseAlpha] 其余档原样返回）。 */
    fun solidSurfaceAlpha(baseAlpha: Float): Float = if (level == NONE) 1f else baseAlpha

    /**
     * 课卡表面白膜：液态档再降一档，让折射位移透出来。
     *
     * 白膜盖在玻璃之上，是「雾感」最直接的来源；液态档靠位移场立通透，
     * 白膜不降下来就又把位移压平了。
     */
    fun cardSurfaceAlpha(base: Float): Float =
        if (isLiquidTier()) (base - LIQUID_CARD_SURFACE_ALPHA_DROP).coerceAtLeast(0f) else base

    /** 柔光玻璃档的底色 alpha 降幅，[glassSurfaceAlpha] 与 :miuix 下发都用它。 */
    fun glassSurfaceAlphaDrop(isLight: Boolean): Float {
        val tuning = materialLevel().tuning()
        return if (isLight) tuning.surfaceAlphaDropLight else tuning.surfaceAlphaDropDark
    }

    /**
     * 顶栏是否走「假渐进模糊」（等值 blur + alpha 淡出，不跑 AGSL 多重采样）。
     * 由「真·渐进模糊」开关决定，与材质档位无关；无材质档另有渐变遮罩优先。
     */
    fun progressiveBlurUseFake(): Boolean = !trueProgressiveBlur



    fun apply(level: String) {
        this.level = normalize(level)
        syncGlassConsumers()
    }

    /** 切换「真·渐进模糊」：全局状态立即更新，Theme 的 CompositionLocal 随重组下发。 */
    fun applyTrueProgressiveBlur(enabled: Boolean) {
        trueProgressiveBlur = enabled
    }

    /**
     * 启动时从偏好载入到全局状态，走 [AppStorage] 按名字取（Android 仍是同一个
     * `app_preferences` 文件，存量数据不受影响）。旧「性能优先」档值由 [normalize] 回落到柔光玻璃。
     */
    fun load() {
        if (loaded) return
        loaded = true
        val store = AppStorage.store(PREFS_NAME)
        level = normalize(store.getString(KEY_APP_MATERIAL, BEST))
        trueProgressiveBlur = store.getBoolean(KEY_TRUE_PROGRESSIVE_BLUR, true)
        syncGlassConsumers()
    }

    private var loaded = false

    /** 旧值 / 非法值（含已下线的 "performance"）落到柔光玻璃档；之后按档降级，不做一票否决。 */
    private fun normalize(level: String): String {
        lockedLevel?.let { return it }
        val resolved = when (level) {
            BEST, LIQUID, BALANCED, NONE -> level
            else -> BEST
        }
        // 柔光 / 液态缺 AGSL 着色时落到清透磨砂（磨砂只要模糊）；连模糊都没有才落到无材质。
        return when {
            isLevelCapable(resolved) -> resolved
            isFrostedCapable() -> BALANCED
            else -> NONE
        }
    }
}

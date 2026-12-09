/**
 * 初始化向导的步骤层：六步中的第 2~6 步（协议 / 基础设置 / 教务登录 / 生活服务 / 完成），
 * 以及步间转场、顶部段条进度、隐私政策覆盖层。
 *
 * 第 1 步欢迎页由 [OnboardingFlow] 负责；欢迎 → 协议保留自带的「箭头按钮长成整页」形变。
 * 段条 6 段（含欢迎页），步间转场与平板主 tab 同一套参数（[TabletTabTransitionSpec]）。
 */
package com.haooz.chedule.ui.activities.oobe

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.haooz.chedule.data.platform.PrivacyConsent
import com.haooz.chedule.data.repo.CourseRepository
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.i18n.CommonStr
import com.haooz.chedule.i18n.L
import com.haooz.chedule.i18n.L10n
import com.haooz.chedule.i18n.MiscStr
import com.haooz.chedule.i18n.OnboardingStr
import com.haooz.chedule.i18n.PreferenceStr
import com.haooz.chedule.ui.activities.PrivacyPolicyScreen
import com.haooz.chedule.ui.activities.main.TabletTabTransitionSpec
import com.haooz.chedule.ui.basic.OverlayDropdownMenu
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.chedule.ui.navigation.NAV_BG_DIM
import com.haooz.chedule.ui.navigation.NAV_ENTER_DURATION
import com.haooz.chedule.ui.navigation.NAV_ENTER_EASING
import com.haooz.chedule.ui.navigation.NAV_EXIT_DURATION
import com.haooz.chedule.ui.navigation.NAV_EXIT_EASING
import com.haooz.chedule.ui.navigation.NAV_PARALLAX
import com.haooz.chedule.ui.navigation.rememberNavTransitionState
import com.haooz.chedule.ui.utils.AppMaterialSettings
import com.haooz.chedule.ui.utils.AppStyleSettings
import com.haooz.chedule.ui.utils.ScreenCornerRadiiPx
import com.haooz.chedule.ui.utils.clipDuringTransition
import com.haooz.chedule.ui.utils.rememberScreenCornerRadiiPx
import com.haooz.chedule.ui.utils.screenWidthDp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.checkbox.Checkbox
import com.haooz.nexioui.checkbox.CheckboxDefaults
import com.haooz.nexioui.dropdown.DropdownDefaults
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.navigationback.NavigationBackHandlerFor
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.nexioui.window.isTabletWidth
import com.haooz.nexioui.window.toShape
import com.haooz.chedule.uishared.resources.Res
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.platform.isRenderEffectSupported
import io.github.alexzhirkevich.compottie.Lottie
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** 与设置页共用的偏好文件名。 */
private const val PREFS_APP = "app_preferences"

/** 默认首页的持久化取值，与设置页保持一致。 */
private const val HOMEPAGE_TODAY = "今日"
private const val HOMEPAGE_SCHEDULE = "课程表"

/** 追加两个开关的持久化键（与校园页一致）。 */
private const val KEY_HERO_AUTOPLAY = "campus_hero_autoplay"
private const val KEY_TOOL_PANEL = "campus_tool_panel_enabled"

/** 引导页正文配色：浅色渐变底，固定黑字。 */
private val TitleColor = Color(0xFF000000)
private val SummaryColor = Color(0x66000000)

/** 引导页底色；协议覆盖层与形变层要原样重铺，故提为 public-internal。 */
internal val OobeBackgroundBrush = Brush.verticalGradient(
    listOf(Color(0xFFE3EEFF), Color(0xFFEFF6FF), Color(0xFFF8FBFF)),
)

/** 底色对应的实色（渐变中间档），玻璃按钮采样需要它垫底。 */
private val OobeBackgroundBase = Color(0xFFEFF6FF)

/**
 * OOBE 左右留白：手机沿用各元素原值，平板按屏宽渐进加大（与课程详情同口径）。
 */
@Composable
internal fun oobeHorizontalPadding(base: Dp): Dp {
    if (!isTabletWidth()) return base
    val extra = ((screenWidthDp() - 600).coerceIn(0, 600) / 600f * 108).dp
    return base + extra
}

/** 六步总段数（欢迎 1 + 设置页 5）。 */
internal const val OOBE_TOTAL_STEPS = 6

/** 单页形态。 */
private enum class OobeKind { Terms, Basic, Edu, Life, Finish }

/** 引导中的一步。 */
private class OobeStep(
    /** `files/lottie` 下的素材名（不含扩展名）；空串表示无插图。 */
    val asset: String,
    val title: L10n,
    val desc: L10n,
    val kind: OobeKind,
)

/** 设置页的五步（第 1 步欢迎页在 [OnboardingFlow]，不计入此表）。 */
private val OobeSteps = listOf(
    OobeStep("", OnboardingStr.termsTitle, OnboardingStr.termsDesc, OobeKind.Terms),
    OobeStep("basic_settings", OnboardingStr.basicTitle, OnboardingStr.basicDesc, OobeKind.Basic),
    OobeStep("", L("教务登录", "Edu login"), L("登录教务后，成绩、考试与学业分析会自动可用。", "Sign in to unlock grades, exams and academic analysis."), OobeKind.Edu),
    OobeStep("", L("生活服务", "Life services"), L("绑定洗澡账号，查看余额与用水状态；电费服务即将推出。", "Bind your shower account to check balance and usage; utility bills coming soon."), OobeKind.Life),
    OobeStep("", OnboardingStr.finishTitle, OnboardingStr.finishDesc, OobeKind.Finish),
)

/**
 * 设置页自身的状态，与欢迎页互不影响。
 *
 * 偏好开关初值直接读当前偏好，进向导看到的就是实际生效值；改动即时落盘。
 *
 * @param initialStep 断点续跑时的本地步（0 = 协议）。
 */
internal class OobeSetupState(initialStep: Int = 0) {

    private val appPrefs = AppStorage.store(PREFS_APP)
    private val repository = CourseRepository.getInstance()

    var step by mutableIntStateOf(initialStep.coerceIn(0, OobeSteps.lastIndex))
    var agreed by mutableStateOf(false)

    var defaultHomepage by mutableStateOf(repository.getDefaultHomepage())
    var materialLevel by mutableStateOf(AppMaterialSettings.level)
    var styleLevel by mutableStateOf(AppStyleSettings.style)
    var heroAutoplay by mutableStateOf(appPrefs.getBoolean(KEY_HERO_AUTOPLAY, false))
    var toolPanelEnabled by mutableStateOf(appPrefs.getBoolean(KEY_TOOL_PANEL, true))

    /** 教务步骤结果（`loggedIn` 决定「继续」是否放行）。 */
    var eduLoggedIn by mutableStateOf(false)
    var eduSkipped by mutableStateOf(false)

    /** 生活服务步骤结果。 */
    var lifeBoundCount by mutableIntStateOf(0)
    var lifeSkipped by mutableStateOf(false)

    /** 进入向导时本机课程数，完成页小结用。 */
    val scheduleCount: Int = runCatching { repository.getAllCourses().size }.getOrDefault(0)

    /** 默认首页立刻落盘：选择结果要在向导结束后仍然生效。 */
    fun selectDefaultHomepage(value: String) {
        defaultHomepage = value
        repository.setDefaultHomepage(value)
    }
}

/** 当前是否停在最后的「完成」页。 */
internal fun OobeSetupState.isFinishStep(): Boolean =
    OobeSteps[step.coerceIn(0, OobeSteps.lastIndex)].kind == OobeKind.Finish

/** 全局段条当前段（0 欢迎 / 1 协议 / 2 基础 / 3 教务 / 4 生活 / 5 完成）。 */
internal fun OobeSetupState.globalStep(): Int = step + 1

/**
 * 设置页：协议 → 基础设置 → 教务登录 → 生活服务 → 完成。
 *
 * 页内切换与平板端主 tab 同一套参数：新旧两页共存，按进度交叉缩放、淡变、模糊。
 *
 * @param onFinishRequest 点击「开始使用」或「跳过教务」后请求退场，退场动画由宿主统一处理
 * @param onReachedFinishPage 完成页入场结束后回调，宿主据此开始加载主界面
 * @param settled 形变是否已落定；未落定时不录玻璃层、底部按钮也不出现
 * @param mainContentLoaded 主界面是否已加载完成，完成页的「开始使用」等它加载完才出现
 */
@Composable
internal fun OnboardingSetupScreen(
    state: OobeSetupState,
    onBack: () -> Unit,
    onFinishRequest: () -> Unit,
    onReachedFinishPage: () -> Unit = {},
    settled: Boolean = true,
    mainContentLoaded: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val steps = OobeSteps
    val lastStep = steps.lastIndex
    val stepIndex = state.step.coerceIn(0, lastStep)
    val current = steps[stepIndex]

    // 切页进度：0 = 完全是旧页，1 = 完全是新页。shownStep 是正在显示的那一页，
    // fromStep 只在过渡期间有值，过渡结束即清空。
    var shownStep by remember { mutableIntStateOf(stepIndex) }
    var fromStep by remember { mutableIntStateOf(-1) }
    val initialShownStep = remember { shownStep }
    val stepProgress = remember(shownStep) {
        Animatable(if (shownStep == initialShownStep) 1f else 0f)
    }
    LaunchedEffect(stepIndex) {
        if (stepIndex == shownStep) return@LaunchedEffect
        fromStep = shownStep
        shownStep = stepIndex
    }
    LaunchedEffect(stepProgress) {
        stepProgress.animateTo(
            1f,
            tween(TabletTabTransitionSpec.DURATION_MS, easing = FastOutSlowInEasing),
        )
        fromStep = -1
    }

    // 断点：每次换步都写一次（首次组合也写，保证中途退出能续跑）
    LaunchedEffect(state.step) { OobeBookmark.saveStep(state.globalStep()) }

    val shown = steps[shownStep.coerceIn(0, lastStep)]

    val blurSupported = remember { isRenderEffectSupported() }
    val slots = LocalOobeHostSlots.current

    // 完成页的按钮要等主界面加载完；其它页只看形变是否落定
    val buttonVisible = settled && (current.kind != OobeKind.Finish || mainContentLoaded)
    val buttonAlpha by animateFloatAsState(
        targetValue = if (buttonVisible) 1f else 0f,
        animationSpec = tween(320),
        label = "oobePrimaryButtonAlpha",
    )

    // 完成页入场结束再通知宿主加载主界面，避免两套动画抢同一段帧
    LaunchedEffect(current.kind) {
        if (current.kind == OobeKind.Finish) {
            delay(FINISH_ANNOUNCE_DELAY_MILLIS.toLong().milliseconds)
            onReachedFinishPage()
        }
    }

    // 隐私政策在本层内就地展开，不走宿主路由，避免返回键被两处处理。
    var policyPresent by remember { mutableStateOf(false) }
    var policyOpen by remember { mutableStateOf(false) }
    val policyProgress = rememberNavTransitionState(initialValue = 0f)
    val policyInFlight = remember(policyProgress) {
        { policyProgress.value > 0f && policyProgress.value < 1f }
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenCorners = rememberScreenCornerRadiiPx()
    val policyClipShape = remember(screenCorners, density) {
        if (screenCorners.maxRadius > 0f) screenCorners.toShape(density) else null
    }

    fun openPolicy() {
        policyPresent = true
        policyOpen = true
        policyProgress.snapTo(0f)
        scope.launch {
            policyProgress.animateTo(1f, tween(NAV_ENTER_DURATION, easing = NAV_ENTER_EASING))
        }
    }

    fun closePolicy() {
        policyOpen = false
        scope.launch {
            val finished =
                policyProgress.animateTo(0f, tween(NAV_EXIT_DURATION, easing = NAV_EXIT_EASING))
            if (finished) policyPresent = false
        }
    }

    fun goNext() {
        when (current.kind) {
            OobeKind.Finish -> onFinishRequest()
            OobeKind.Terms -> {
                PrivacyConsent.setConsented()
                state.step = (stepIndex + 1).coerceAtMost(lastStep)
            }
            else -> state.step = (stepIndex + 1).coerceAtMost(lastStep)
        }
    }

    fun skipStep() {
        when (current.kind) {
            // 教务「跳过」= 直接结束向导并标记完成
            OobeKind.Edu -> {
                state.eduSkipped = true
                onFinishRequest()
            }
            OobeKind.Life -> {
                state.lifeSkipped = true
                state.step = (stepIndex + 1).coerceAtMost(lastStep)
            }
            else -> state.step = (stepIndex + 1).coerceAtMost(lastStep)
        }
    }

    // 页内返回：先回上一页；第一页的系统返回交给外层形变层跟手处理。
    NavigationBackHandlerFor(
        enabled = !policyOpen && current.kind != OobeKind.Finish && state.step > 0,
        onBackCompleted = { state.step-- },
        onBackCancelled = {},
    )
    NavigationBackHandlerFor(
        enabled = policyOpen,
        onBackCompleted = { closePolicy() },
        onBackCancelled = {},
    )

    // 下拉菜单的采样源：录下引导层自身（渐变底 + 卡片），弹窗按这层做玻璃
    val dropdownBackdrop = rememberLayerBackdrop()

    // 透明 Scaffold 只为给基础设置里的下拉菜单提供本地弹窗宿主
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            // 下层：引导页本身，随转场向左让出
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithContent { if (policyProgress.value < 0.999f) drawContent() }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            placeable.place(
                                (-NAV_PARALLAX * policyProgress.value * placeable.width).roundToInt(),
                                0,
                            )
                        }
                    },
            ) {
                Box(
                    Modifier.fillMaxSize().then(
                        if (settled) Modifier.layerBackdrop(dropdownBackdrop) else Modifier,
                    ),
                ) {
                    // 实色垫底：底部玻璃按钮采样的是这一层
                    Box(Modifier.fillMaxSize().background(OobeBackgroundBase))
                    Box(Modifier.fillMaxSize().background(OobeBackgroundBrush))

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        OobeActionBar(
                            showBack = current.kind != OobeKind.Finish,
                            onBack = {
                                if (stepIndex == 0) onBack() else state.step = stepIndex - 1
                            },
                        )
                        OobeProgressBar(globalStep = state.globalStep())

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            val from = fromStep
                            if (from in steps.indices) {
                                OobeStepPage(
                                    step = steps[from],
                                    state = state,
                                    backdrop = dropdownBackdrop,
                                    slots = slots,
                                    old = true,
                                    progress = { stepProgress.value },
                                    blurSupported = blurSupported,
                                    onOpenPrivacyPolicy = { openPolicy() },
                                    onFinishRequest = onFinishRequest,
                                )
                            }
                            OobeStepPage(
                                step = shown,
                                state = state,
                                backdrop = dropdownBackdrop,
                                slots = slots,
                                old = false,
                                progress = { stepProgress.value },
                                blurSupported = blurSupported,
                                onOpenPrivacyPolicy = { openPolicy() },
                                onFinishRequest = onFinishRequest,
                            )

                            // 同意行叠在本页最下方：属于页面内部，但不占滚动布局
                            if (shown.kind == OobeKind.Terms) {
                                TermsAgreeRow(
                                    agreed = state.agreed,
                                    onAgreedChange = { state.agreed = it },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .zIndex(2f)
                                        .padding(bottom = 16.dp),
                                )
                            }
                        }

                        // 给悬浮在底部的按钮留出高度，避免遮住内容
                        Spacer(Modifier.height(50.dp + 38.dp))
                    }
                }

                // 底部按钮：跳过的次要动作 + 玻璃主按钮
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val skippable = current.kind == OobeKind.Basic ||
                        current.kind == OobeKind.Edu ||
                        current.kind == OobeKind.Life
                    if (skippable) {
                        Text(
                            text = "跳过",
                            fontSize = 13.sp,
                            color = SummaryColor,
                            modifier = Modifier
                                .clickable { skipStep() }
                                .padding(bottom = 6.dp),
                        )
                    }
                    OobePrimaryButton(
                        text = if (current.kind == OobeKind.Finish) {
                            OnboardingStr.start()
                        } else {
                            OnboardingStr.next()
                        },
                        backdrop = dropdownBackdrop,
                        enabled = buttonVisible && when (current.kind) {
                            OobeKind.Terms -> state.agreed
                            OobeKind.Edu -> state.eduLoggedIn
                            else -> true
                        },
                        modifier = Modifier.graphicsLayer {
                            alpha = buttonAlpha
                            translationY = (1f - buttonAlpha) * 10.dp.toPx()
                        },
                        onClick = { goNext() },
                    )
                }
            }

            if (policyPresent) {
                // 黑幕只压暗下层，不压当前页
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        val a = if (policyProgress.value < 0.999f) {
                            NAV_BG_DIM * policyProgress.value
                        } else {
                            0f
                        }
                        if (a > 0.001f) drawRect(Color.Black.copy(alpha = a))
                    },
                )
                // 上层：隐私政策全文，转场期间裁屏幕圆角
                Box(
                    Modifier
                        .fillMaxSize()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                placeable.place(
                                    ((1f - policyProgress.value) * placeable.width).roundToInt(),
                                    0,
                                )
                            }
                        }
                        .clipDuringTransition(policyClipShape, policyInFlight),
                ) {
                    PolicyOverlay(onClose = { closePolicy() })
                }
            }
        }
    }
}

/** 完成页入场到「通知宿主加载主界面」之间的等待（毫秒）。 */
private const val FINISH_ANNOUNCE_DELAY_MILLIS = 420

/** 应用内《隐私政策》全文页，盖在引导之上；返回只关这一层。 */
@Composable
internal fun PolicyOverlay(onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                }
            },
    ) {
        DocumentPageScaffold(
            title = com.haooz.chedule.i18n.ChromeStr.privacyPolicy(),
            onBack = onClose,
        ) { scrollBehavior, _ ->
            PrivacyPolicyScreen(scrollBehavior = scrollBehavior)
        }
    }
}

/** 切页中的一页：与平板端主 tab 转场同参数（旧页缩到 0.98、模糊升起、淡出）。 */
@Composable
private fun OobeStepPage(
    step: OobeStep,
    state: OobeSetupState,
    backdrop: GlassBackdrop,
    slots: OobeHostSlots,
    old: Boolean,
    progress: () -> Float,
    blurSupported: Boolean,
    onOpenPrivacyPolicy: () -> Unit,
    onFinishRequest: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (old) 0f else 1f)
            .graphicsLayer {
                val p = progress()
                val min = TabletTabTransitionSpec.SCALE_MIN
                alpha = if (old) 1f - p else p
                val scale = if (old) 1f + (min - 1f) * p else min + (1f - min) * p
                scaleX = scale
                scaleY = scale
                val blurDp = TabletTabTransitionSpec.MAX_BLUR_DP * if (old) p else (1f - p)
                renderEffect = if (blurSupported && blurDp > 0.01f) {
                    val blurPx = blurDp.dp.toPx()
                    BlurEffect(null, blurPx, blurPx, TileMode.Clamp)
                } else {
                    null
                }
            },
    ) {
        OobeStepBody(step, state, backdrop, slots, onOpenPrivacyPolicy, onFinishRequest)
    }
}

/** 设置页里单页的正文。 */
@Composable
private fun OobeStepBody(
    step: OobeStep,
    state: OobeSetupState,
    backdrop: GlassBackdrop,
    slots: OobeHostSlots,
    onOpenPrivacyPolicy: () -> Unit,
    onFinishRequest: () -> Unit,
) {
    when (step.kind) {
        OobeKind.Terms -> StandardPage(step) {
            TermsCard(onOpenPrivacyPolicy = onOpenPrivacyPolicy)
        }
        OobeKind.Basic -> StandardPage(step) {
            BasicSettingsCard(state, backdrop)
        }
        OobeKind.Edu -> StandardPage(step) {
            EduStepBody(state, slots, onFinishRequest)
        }
        OobeKind.Life -> StandardPage(step) {
            LifeStepBody(state, slots)
        }
        OobeKind.Finish -> FinishStepContent(state)
    }
}

// ── 教务登录步 ───────────────────────────────────────────────────────────────

@Composable
private fun EduStepBody(
    state: OobeSetupState,
    slots: OobeHostSlots,
    onFinishRequest: () -> Unit,
) {
    val edu = slots.eduLoginStep
    if (edu != null) {
        edu(
            { state.eduLoggedIn = true },
            {
                state.eduSkipped = true
                onFinishRequest()
            },
        )
    } else {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = "当前平台不支持在向导内登录教务，可跳过此步。",
                    fontSize = 14.sp,
                    color = SummaryColor,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
                ArrowPreference(
                    title = "跳过教务登录",
                    summary = "稍后可在「校园 → 教务」登录",
                    onClick = {
                        state.eduSkipped = true
                        onFinishRequest()
                    },
                )
            }
        }
    }
}

// ── 生活服务步 ───────────────────────────────────────────────────────────────

@Composable
private fun LifeStepBody(state: OobeSetupState, slots: OobeHostSlots) {
    val life = slots.lifeStep
    if (life != null) {
        life(
            { count -> state.lifeBoundCount = count },
            { state.lifeSkipped = true },
        )
    } else {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = "当前平台不支持在向导内绑定洗澡账号，可在校园页绑定。",
                    fontSize = 14.sp,
                    color = SummaryColor,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            ArrowPreference(title = "宿舍电费", summary = "即将推出", enabled = false)
            ArrowPreference(title = "空调电费", summary = "即将推出", enabled = false)
        }
    }
}

// ── 完成步：状态小结 ─────────────────────────────────────────────────────────

@Composable
private fun FinishStepContent(state: OobeSetupState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(28.dp))
        OobeAppIcon()
        Spacer(Modifier.height(12.dp))
        WelcomeWordmark(alpha = { 1f }, scale = { 1f }, shimmer = true)
        Spacer(Modifier.height(8.dp))
        Text(
            text = OnboardingStr.finishDesc(),
            modifier = Modifier.padding(horizontal = 32.dp),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            color = SummaryColor,
        )
        Spacer(Modifier.height(20.dp))
        FinishSummaryCard(
            edu = if (state.eduLoggedIn) "已登录" else if (state.eduSkipped) "跳过" else "未登录",
            schedule = if (state.scheduleCount > 0) "${state.scheduleCount} 门课" else "未导入",
            shower = if (state.lifeBoundCount > 0) {
                "已绑定 ${state.lifeBoundCount} 台"
            } else if (state.lifeSkipped) {
                "跳过"
            } else {
                "未绑定"
            },
            preference = "${AppStyleSettings.labelOf(state.styleLevel)} · 自动轮播" +
                if (state.heroAutoplay) "开" else "关",
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun FinishSummaryCard(
    edu: String,
    schedule: String,
    shower: String,
    preference: String,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = oobeHorizontalPadding(16.dp)),
    ) {
        Column(Modifier.fillMaxWidth()) {
            SummaryRow("教务", edu)
            SummaryRow("课表", schedule)
            SummaryRow("洗澡", shower)
            SummaryRow("偏好", preference)
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, fontSize = 16.sp, color = TitleColor, modifier = Modifier.weight(1f))
        Text(text = value, fontSize = 15.sp, color = SummaryColor)
    }
}

// ── 协议步 ──────────────────────────────────────────────────────────────────

@Composable
private fun TermsCard(onOpenPrivacyPolicy: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            OobeRow(
                label = MiscStr.privacyPolicyLink(),
                onClick = onOpenPrivacyPolicy,
                trailing = {
                    Icon(
                        imageVector = NexioIcons.ChevronForward,
                        contentDescription = null,
                        tint = Color(0x33000000),
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
            OobeRow(
                label = "用户协议",
                onClick = onOpenPrivacyPolicy,
                trailing = {
                    Icon(
                        imageVector = NexioIcons.ChevronForward,
                        contentDescription = null,
                        tint = Color(0x33000000),
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
        }
    }
}

/** 协议页底部的同意行：复选框 + 文案整体居中，贴在「继续」按钮上方。 */
@Composable
private fun TermsAgreeRow(
    agreed: Boolean,
    onAgreedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = oobeHorizontalPadding(18.dp)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            state = if (agreed) ToggleableState.On else ToggleableState.Off,
            onClick = { onAgreedChange(!agreed) },
            colors = CheckboxDefaults.colors(
                uncheckedBackgroundColor = Color(0xFFF2F2F2),
                uncheckedForegroundColor = SummaryColor,
            ),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = OnboardingStr.agreeTerms(),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = TitleColor,
        )
    }
}

// ── 基础设置步 ───────────────────────────────────────────────────────────────

/**
 * 基础设置卡片：界面风格（三选）/ 应用材质 / 默认首页 + 两个首页开关。
 *
 * 所有开关立即写盘——引导里改的就是真实偏好，不是草稿。
 */
@Composable
private fun BasicSettingsCard(
    state: OobeSetupState,
    backdrop: GlassBackdrop,
) {
    val appPrefs = remember { AppStorage.store(PREFS_APP) }
    val glassDropdownColors = DropdownDefaults.dropdownColors(
        containerColor = Color.Transparent,
        selectedContainerColor = Color.Transparent,
    )

    Card(modifier = Modifier.fillMaxWidth()) {
        // 界面风格（玻璃 / 极简 / MD 即将推出）
        OverlayDropdownMenu(
            title = PreferenceStr.appStylePack(),
            entry = DropdownEntry(
                items = AppStyleSettings.entries.map { (value, label) ->
                    DropdownItem(
                        text = label,
                        enabled = value != AppStyleSettings.MD,
                        selected = state.styleLevel == value,
                        onClick = {
                            if (value != AppStyleSettings.MD) {
                                AppStyleSettings.apply(value)
                                state.styleLevel = AppStyleSettings.style
                                appPrefs.edit {
                                    putString(AppStyleSettings.KEY_APP_STYLE, state.styleLevel)
                                }
                            }
                        },
                    )
                }
            ),
            collapseOnSelection = true,
            renderInRootScaffold = false,
            liquidGlassBackdrop = backdrop,
            dropdownColors = glassDropdownColors,
        )
        // 应用材质档
        OverlayDropdownMenu(
            title = PreferenceStr.appMaterialEffect(),
            entry = DropdownEntry(
                items = AppMaterialSettings.entries.map { (value, label) ->
                    DropdownItem(
                        text = label,
                        selected = state.materialLevel == value,
                        onClick = {
                            AppMaterialSettings.apply(value)
                            state.materialLevel = AppMaterialSettings.level
                            appPrefs.edit {
                                putString(AppMaterialSettings.KEY_APP_MATERIAL, state.materialLevel)
                            }
                        },
                    )
                }
            ),
            enabled = AppMaterialSettings.lockedLevel == null,
            collapseOnSelection = true,
            renderInRootScaffold = false,
            liquidGlassBackdrop = backdrop,
            dropdownColors = glassDropdownColors,
        )
        // 默认首页
        OverlayDropdownMenu(
            title = PreferenceStr.defaultHomepage(),
            summary = PreferenceStr.defaultHomepageSummary(),
            entry = DropdownEntry(
                items = listOf(
                    DropdownItem(
                        text = CommonStr.today(),
                        selected = state.defaultHomepage == HOMEPAGE_TODAY,
                        onClick = { state.selectDefaultHomepage(HOMEPAGE_TODAY) },
                    ),
                    DropdownItem(
                        text = PreferenceStr.schedule(),
                        selected = state.defaultHomepage == HOMEPAGE_SCHEDULE,
                        onClick = { state.selectDefaultHomepage(HOMEPAGE_SCHEDULE) },
                    ),
                )
            ),
            collapseOnSelection = true,
            renderInRootScaffold = false,
            liquidGlassBackdrop = backdrop,
            dropdownColors = glassDropdownColors,
        )
        SwitchPreference(
            title = "英雄卡自动轮播",
            summary = "校园页顶部卡片自动翻页（默认关）",
            checked = state.heroAutoplay,
            onCheckedChange = {
                state.heroAutoplay = it
                appPrefs.edit { putBoolean(KEY_HERO_AUTOPLAY, it) }
            },
        )
        SwitchPreference(
            title = "常用工具面板",
            summary = "首页底部工具入口（默认开）",
            checked = state.toolPanelEnabled,
            onCheckedChange = {
                state.toolPanelEnabled = it
                appPrefs.edit { putBoolean(KEY_TOOL_PANEL, it) }
            },
        )
    }
}

// ── 通用骨架 ────────────────────────────────────────────────────────────────

/** 顶栏：44dp 返回热区，其余留空。 */
@Composable
private fun OobeActionBar(
    showBack: Boolean,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = oobeHorizontalPadding(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(enabled = showBack, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            if (showBack) {
                Icon(
                    imageVector = NexioIcons.ChevronBackward,
                    contentDescription = OnboardingStr.back(),
                    tint = TitleColor,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * 顶部段条进度：6 段，当前段随切步 300ms 横向填充（tween + FastOutSlowIn）。
 *
 * @param globalStep 0 欢迎 / 1 协议 / … / 5 完成
 */
@Composable
private fun OobeProgressBar(globalStep: Int) {
    // 已完成的段数（欢迎页也计一段：进入时即点亮第 1 段）
    val target = (globalStep + 1).toFloat()
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "oobeProgressSegments",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = oobeHorizontalPadding(16.dp))
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (i in 0 until OOBE_TOTAL_STEPS) {
            val fill = (animated - i).coerceIn(0f, 1f)
            Box(
                Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0x1F000000)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fill)
                        .height(3.dp)
                        .background(TitleColor),
                )
            }
        }
    }
}

/** 底部按钮：复用应用的玻璃文字按钮，左右 18dp、距底 38dp。 */
@Composable
private fun OobePrimaryButton(
    text: String,
    backdrop: GlassBackdrop,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    TextButton(
        text = text,
        enabled = enabled,
        backdrop = backdrop,
        minHeight = 50.dp,
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = oobeHorizontalPadding(18.dp))
            .padding(bottom = 38.dp),
    )
}

/** 普通页骨架：48dp 留白 → 70dp 插图 → 标题块 → 内容区。 */
@Composable
private fun StandardPage(step: OobeStep, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Box(Modifier.size(70.dp)) {
            if (step.asset.isNotEmpty()) {
                HyperLottie(asset = step.asset, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = oobeHorizontalPadding(12.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = step.title(),
                fontSize = 32.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                color = TitleColor,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = step.desc(),
                modifier = Modifier.padding(horizontal = 16.dp),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                color = SummaryColor,
            )
            Spacer(Modifier.height(9.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = oobeHorizontalPadding(16.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(20.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 最小 60dp 的卡片行：17sp 文案 + 可选副标题 + 右侧控件。 */
@Composable
private fun OobeRow(
    label: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, fontSize = 17.sp, color = TitleColor)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(text = subtitle, fontSize = 14.sp, color = SummaryColor)
            }
        }
        trailing?.invoke()
    }
}

/** Lottie JSON 文本缓存：切页回来不重复读资源。 */
private object LottieJson {
    private val cache = mutableMapOf<String, String>()

    suspend fun load(asset: String): String {
        cache[asset]?.let { return it }
        val text = Res.readBytes("files/lottie/$asset.json").decodeToString()
        cache[asset] = text
        return text
    }
}

/** 原样播放 APK 里的 Lottie 素材，只播一次并停在末帧。 */
@Composable
private fun HyperLottie(asset: String, modifier: Modifier = Modifier) {
    val json by produceState<String?>(initialValue = null, asset) {
        value = runCatching { LottieJson.load(asset) }.getOrNull()
    }
    val text = json ?: return

    val composition by rememberLottieComposition(LottieCompositionSpec.JsonString(text))
    val painter = rememberLottiePainter(
        composition = composition,
        iterations = 1,
        useCompositionFrameRate = true,
        clipToCompositionBounds = false,
    )
    Lottie(
        painter = painter,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Fit,
    )
}

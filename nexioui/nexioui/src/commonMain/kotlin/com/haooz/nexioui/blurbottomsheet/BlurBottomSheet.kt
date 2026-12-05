package com.haooz.nexioui.blurbottomsheet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.overlaydialog.DialogLayout
import com.haooz.nexioui.theme.LocalNexioMinimalCorner
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberCanvasBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 顶栏材质动画值载体：由 [BlurBottomSheet] 下发，供标题栏动作按钮读取，
 * 让玻璃背景与阴影随内容滚动渐变。
 *
 * 持有 [Animatable] 而非快照值，使 provider 下发稳定实例，动画期间不会逐帧重组整个弹窗。
 */
@Stable
class SheetTopBarMaterial internal constructor(
    internal val backdropAlphaAnimatable: Animatable<Float, AnimationVector1D>,
    internal val shadowAlphaAnimatable: Animatable<Float, AnimationVector1D>,
) {
    val backdropAlpha: Float get() = backdropAlphaAnimatable.value
    val shadowAlpha: Float get() = shadowAlphaAnimatable.value
}

/** 顶栏材质入口，标题栏动作按钮从这里读取动画值。 */
val LocalSheetTopBarMaterial = compositionLocalOf {
    SheetTopBarMaterial(Animatable(1f), Animatable(1f))
}

/** 弹窗内容自身的采样层，玻璃组件应从这里读取。 */
val LocalSheetContentBackdrop = compositionLocalOf<GlassBackdrop?> { null }

/**
 * 非快照的采样层持有者，配合 `onSheetContentBackdropCreated` 使用。
 *
 * 供弹窗外部、读不到 [LocalSheetContentBackdrop] 的二级弹层采样弹窗内容。
 */
class BackdropHolder {
    var value: GlassBackdrop? = null
}

/**
 * 底部弹层：打开时高度贴合内容，拖动顶部把手可拉满全屏，下拉关闭。
 *
 * @param show 是否显示
 * @param title 标题文字
 * @param dimBackground 是否压暗背景
 * @param sheetBackgroundColor 弹窗背景颜色，null 则使用主题色
 * @param sheetMaxWidth 弹窗最大宽度，未指定时铺满窗口
 * @param predictiveBackEnabled 是否让返回手势进度跟手驱动弹窗位移/遮罩；
 *   false 时返回只触发关闭回调、走常规开关动画，不跟手（默认 true，保持原行为）
 * @param onDismissRequest 关闭回调
 * @param startAction 标题栏左侧操作按钮
 * @param endAction 标题栏右侧操作按钮
 * @param onSheetContentBackdropCreated 内容采样层创建回调
 * @param expandedControl 展开档位外部控制（opt-in，默认 null = 不启用、
 *   行为与旧版逐字一致）：非空时与 detent 双向同步——外部置 true/false
 *   驱动 detent 落到展开/收起档；把手拖动等内部变化在落位后回写。
 *   0.5.8 由清单任务编辑页用于「浮窗 ⇄ 整页」双态，其他弹层不传。
 * @param content 内容区域
 */
@Composable
fun BlurBottomSheet(
    show: Boolean,
    title: String,
    dimBackground: Boolean = false,
    sheetBackgroundColor: Color? = null,
    sheetMaxWidth: Dp = Dp.Unspecified,
    predictiveBackEnabled: Boolean = true,
    onDismissRequest: () -> Unit,
    startAction: @Composable (() -> Unit)? = null,
    endAction: @Composable (() -> Unit)? = null,
    onSheetContentBackdropCreated: ((GlassBackdrop?) -> Unit)? = null,
    expandedControl: MutableState<Boolean>? = null,
    content: @Composable () -> Unit,
) {
    val visibleState = remember { mutableStateOf(show) }
    // 显示时立即可见，隐藏时等退出动画播完再移除。
    LaunchedEffect(show) {
        if (show) {
            visibleState.value = true
        }
    }

    DialogLayout(
        visible = visibleState.value,
        renderInRootScaffold = true,
    ) {
        BlurBottomSheetContent(
            show = show,
            visibleState = visibleState,
            title = title,
            dimBackground = dimBackground,
            sheetBackgroundColor = sheetBackgroundColor,
            predictiveBackEnabled = predictiveBackEnabled,
            onDismissRequest = onDismissRequest,
            startAction = startAction,
            endAction = endAction,
            onSheetContentBackdropCreated = onSheetContentBackdropCreated,
            sheetMaxWidth = sheetMaxWidth,
            expandedControl = expandedControl,
            content = content,
        )
    }
}

@Composable
private fun BlurBottomSheetContent(
    show: Boolean,
    visibleState: MutableState<Boolean>,
    title: String,
    dimBackground: Boolean = false,
    sheetBackgroundColor: Color? = null,
    sheetMaxWidth: Dp = Dp.Unspecified,
    predictiveBackEnabled: Boolean = true,
    onDismissRequest: () -> Unit,
    startAction: @Composable (() -> Unit)? = null,
    endAction: @Composable (() -> Unit)? = null,
    onSheetContentBackdropCreated: ((GlassBackdrop?) -> Unit)? = null,
    expandedControl: MutableState<Boolean>? = null,
    content: @Composable () -> Unit,
) {
    val animationProgress = remember { Animatable(0f) }
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val sheetHeightPx = remember { mutableIntStateOf(0) }
    val imeInsets = WindowInsets.ime
    // 键盘高度（组合期读，键盘升降逐帧重组跟随）：0.3.2 前本容器只有卡片内侧
    // 一处 imePadding——它只把内容在卡内垫高，既不抬卡片底边也不缩卡片高度；
    // 而宿主 targetSdk 35+ 后 adjustResize 不再缩窗，窗口/容器高度恒为全屏，
    // 于是键盘弹起时面板下半截（工具栏/子任务）落在键盘之后够不着（清单 fork
    // 编辑面板真机实测）。修法见根层 imePadding + 卡片 heightIn 两处。
    val imeBottomPx = imeInsets.getBottom(density)
    val backState = rememberBlurBottomSheetBackState()
    val backProgress = remember { Animatable(0f) }
    val detentState = remember { BlurBottomSheetDetentState() }
    val isDetentExpanded by remember(detentState) {
        derivedStateOf { detentState.expansionFraction > 0.001f }
    }

    val isDark = NexioTheme.isDark
    // 极简风格包（0.5.0，规格 §3.10）：面板底 = 页面纯色 bg、顶角收敛到
    // 8dp、遮罩按极简 scrim（浅 32% / 深 60%）、边光换成顶部 1dp 强线。
    val minimal = LocalNexioMinimalStyle.current
    // sheet 底色：莫奈取色跟随 surfaceContainer；非莫奈保持硬编码（暗 #1E1E1E / 亮 #F2F2F2）。
    val sheetBgColor = sheetBackgroundColor ?: if (minimal) {
        NexioTheme.colorScheme.background
    } else if (NexioTheme.isDynamicColor) {
        NexioTheme.colorScheme.surfaceContainer
    } else if (isDark) {
        Color(0xFF1E1E1E)
    } else {
        Color(0xFFF2F2F2)
    }
    val dismissThresholdPx = with(density) { 150.dp.toPx() }
    val velocityThresholdPx = with(density) { 800.dp.toPx() }

    // 圆角固定，不跟随屏幕物理圆角。0.5.4：极简顶角改读线框圆角令牌 ×2
    // （缺省档 4dp → 8dp，与 0.5.0 写死值一致；上限 32dp 防大圆档过分）。
    val minimalCorner = LocalNexioMinimalCorner.current
    val sheetShape = remember(minimal, minimalCorner) {
        ContinuousRoundedRectangle(if (minimal) minOf(minimalCorner * 2, 32.dp) else 36.dp)
    }
    val windowWidth = with(density) { windowInfo.containerSize.width.toDp() }
    val horizontalGap = if (sheetMaxWidth != Dp.Unspecified) {
        ((windowWidth - minOf(sheetMaxWidth, windowWidth)) / 2).coerceAtLeast(0.dp)
    } else {
        0.dp
    }

    // 显示 / 隐藏动画同时驱动位移与遮罩透明度。
    LaunchedEffect(show) {
        if (show) {
            detentState.reset()
            backProgress.snapTo(0f)
            animationProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 480,
                    easing = CubicBezierEasing(0.34f, 1.12f, 0.3f, 1f),
                ),
            )
        } else {
            animationProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(320, easing = CubicBezierEasing(0.34f, 1f, 0.3f, 1f)),
            )
            visibleState.value = false
        }
    }

    val dimModifier = if (dimBackground) {
        // 极简 scrim（规格 §2.1）：浅 32% / 深 60% 纯色压暗，无模糊。
        val dimBase = if (minimal) (if (isDark) 0.60f else 0.32f) else 0.2f
        Modifier.drawBehind {
            drawRect(Color.Black.copy(alpha = dimBase * animationProgress.value * (1f - backProgress.value)))
        }
    } else {
        Modifier
    }

    // 回调身份不稳定，不能作为手势协程的 key。
    val currentOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val coroutineScope = rememberCoroutineScope()

    backState.handler(
        enabled = show,
        onBackCancelled = {
            coroutineScope.launch {
                backProgress.animateTo(0f, animationSpec = tween(150))
            }
        },
        onBackCompleted = {
            currentOnDismissRequest()
        },
    )

    // predictiveBackEnabled=false 时不收集手势进度：backProgress 恒为 0，
    // 位移与遮罩都不跟手，返回完成直接走 onDismissRequest 的常规关闭动画。
    LaunchedEffect(predictiveBackEnabled) {
        if (!predictiveBackEnabled) return@LaunchedEffect
        snapshotFlow { backState.backProgress() }
            .collect { progress ->
                if (progress != null) {
                    backProgress.snapTo(progress)
                }
            }
    }

    // 展开档位外部控制（opt-in，0.5.8）：expandedControl == null 时整段
    // 不挂载，detent 行为与旧版逐字一致。双向同步都只认「已落位」档位
    // （fraction 到达 0/1 两端），避免把手拖动中途的中间值被误读成
    // 一次外部翻转、反过来再驱动 detent 打架：
    // - 外部 → detent：控制值变化时先等当前动画落位，再按速度 settle
    //   到目标档（速度口径与把手松手同源，落点判定走 resolve 既有规则）；
    // - detent → 外部：fraction 落到两端时回写控制值（把手拖满/拖回、
    //   外部驱动完成都走这一条）。
    if (expandedControl != null) {
        LaunchedEffect(expandedControl.value) {
            val want = expandedControl.value
            val settledFraction = snapshotFlow { detentState.expansionFraction }
                .first { it <= 0.001f || it >= 0.999f }
            val settledExpanded = settledFraction >= 0.999f
            if (settledExpanded != want) {
                detentState.beginDrag()
                detentState.settle(
                    velocityY = if (want) {
                        -(velocityThresholdPx + 1f)
                    } else {
                        velocityThresholdPx + 1f
                    },
                    velocityThresholdPx = velocityThresholdPx,
                    dismissThresholdPx = dismissThresholdPx,
                    onDismiss = {},
                )
            }
        }
        LaunchedEffect(detentState) {
            snapshotFlow { detentState.expansionFraction }.collect { fraction ->
                if (fraction <= 0.001f) {
                    expandedControl.value = false
                } else if (fraction >= 0.999f) {
                    expandedControl.value = true
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 键盘弹起时整层底部内缩：BottomCenter 的卡片底边随之落在键盘顶边
            .imePadding()
            .then(dimModifier)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { currentOnDismissRequest() })
            },
    ) {
        val windowHeightPx = with(density) { windowInfo.containerSize.height.toFloat() }
        val sheetModifier = Modifier
            .graphicsLayer {
                val progress = animationProgress.value
                val currentHeight = sheetHeightPx.intValue.toFloat()
                val baseOffset = if (currentHeight > 0) currentHeight else windowHeightPx
                translationY = baseOffset * (1f - progress) +
                    backProgress.value * currentHeight +
                    detentState.dismissOffsetPx
            }
            // 水平系统栏避让加在外壳上，让整张卡片一起内缩。
            .then(
                if (sheetMaxWidth == Dp.Unspecified) {
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                } else {
                    Modifier
                },
            )

        // 卡片整体下移：全屏态时上沿落在状态栏下方，半屏态靠这段位移把底边溢出屏幕。
        val sheetOffsetDpValue = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 5.dp

        // v0.6.10（修「键盘收起后工具栏两段下落」）：旧版把下移量做成独立的
        // 160ms 补间（animateDpAsState），与键盘自身的升降动画——根层
        // imePadding 逐帧跟随 WindowInsets.ime——是两条不同时间轴。真机
        // 录屏逐帧实测工具栏：先随键盘平滑下落到 y≈2632，随后向上回弹约
        // 157px（正好≈状态栏高 + 5dp = sheetOffset），再二次下落到 2633，
        // 即用户说的「两段才归位」。
        // 现改为：下移量随键盘 inset 连续缩放 = sheetOffset × (1 − ime/imeMax)，
        // 与 imePadding 同一动画源、同一时间轴，键盘收起时是一次单调下落，
        // 不再回弹。imeMax 取「本次会话见过的最大键盘高度」，只在变大时更新，
        // 避免把动画中途的逐帧值当基线（那样比例恒为 1、下移量恒为 0）。
        val imeMaxHolder = remember { FloatArray(1) }
        if (imeBottomPx > imeMaxHolder[0]) imeMaxHolder[0] = imeBottomPx.toFloat()
        val imeFraction = if (imeMaxHolder[0] > 0f) {
            (imeBottomPx / imeMaxHolder[0]).coerceIn(0f, 1f)
        } else {
            0f
        }
        val sheetOffsetNow = sheetOffsetDpValue * (1f - imeFraction)
        Box(
            modifier = sheetModifier
                // 键盘弹起时下移量按比例收到 0，卡片底边正好落在键盘顶边；
                // 与 imePadding 同步收放，不再出现二次下落
                .offset(y = sheetOffsetNow)
                .align(Alignment.BottomCenter)
                .then(
                    if (sheetMaxWidth != Dp.Unspecified) {
                        Modifier.width(sheetMaxWidth).fillMaxWidth()
                    } else {
                        Modifier.fillMaxWidth()
                    },
                )
                // 最大高度 = 窗口高 − 键盘高：键盘弹起时卡片随之收缩、内部滚动区
                // 变矮但全部够得着；收起时恢复原高度（detent 的展开范围同源收缩）
                .heightIn(max = with(density) { (windowInfo.containerSize.height - imeBottomPx).toDp() })
                .blurBottomSheetDetentHeight(detentState)
                .onGloballyPositioned { coordinates ->
                    if (imeInsets.getBottom(density) == 0) {
                        val newHeight = coordinates.size.height
                        if (sheetHeightPx.intValue != newHeight) {
                            sheetHeightPx.intValue = newHeight
                        }
                        detentState.updateCollapsedHeight(newHeight)
                    }
                }
                // 原此处 imePadding 已上移到根层（整卡抬升）；卡内再垫会双重内缩
                .clip(sheetShape)
                .background(sheetBgColor)
                .then(
                    if (minimal) {
                        // 极简：不用边光 shader，描「⊓」形框（0.5.0 只有顶边
                        // 1dp 强线；0.5.5 按用户真机反馈补左右两侧）——顶边 +
                        // 左右各 1dp 强线全高，与顶角圆角衔接；底边贴屏幕底
                        // 不画线。侧线画在卡片实际左右沿（本 Box 已按
                        // sheetMaxWidth/安全区内缩定位，宽度即卡片宽度），
                        // 不满宽的弹层同样跟随卡片边缘，不画到屏幕边上。
                        val frameColor = NexioTheme.colorScheme.outline
                        Modifier.drawWithContent {
                            drawContent()
                            val stroke = 1.dp.toPx()
                            drawLine(
                                color = frameColor,
                                start = Offset(0f, stroke / 2f),
                                end = Offset(size.width, stroke / 2f),
                                strokeWidth = stroke,
                            )
                            drawLine(
                                color = frameColor,
                                start = Offset(stroke / 2f, 0f),
                                end = Offset(stroke / 2f, size.height),
                                strokeWidth = stroke,
                            )
                            drawLine(
                                color = frameColor,
                                start = Offset(size.width - stroke / 2f, 0f),
                                end = Offset(size.width - stroke / 2f, size.height),
                                strokeWidth = stroke,
                            )
                        }
                    } else {
                        Modifier.sheetRimHighlight(isDark, 36.dp)
                    },
                )
                .consumeWindowInsets(PaddingValues(horizontal = horizontalGap))
                .pointerInput(Unit) {
                    // 消费空白处点击，防止穿透到背景层触发关闭。
                    detectTapGestures(onTap = {})
                }
                .semantics {
                    onClick(label = "关闭") {
                        onDismissRequest()
                        true
                    }
                },
            content = {
                val scrollState = rememberSheetScrollState()
                val showButtonShadow by remember(scrollState) {
                    derivedStateOf { scrollState.showTopBarMaterial }
                }
                val shadowAlpha = remember { Animatable(0f) }
                val backdropAlpha = remember { Animatable(0f) }
                val topBarMaterial = remember { SheetTopBarMaterial(backdropAlpha, shadowAlpha) }
                LaunchedEffect(showButtonShadow) {
                    val target = if (showButtonShadow) 1f else 0f
                    val spec: AnimationSpec<Float> = if (showButtonShadow) {
                        spring(dampingRatio = 1f, stiffness = 110f)
                    } else {
                        spring(dampingRatio = 1f, stiffness = 250f)
                    }
                    launch { shadowAlpha.animateTo(target, spec) }
                    launch { backdropAlpha.animateTo(target, spec) }
                }

                // 录制时先铺弹窗底色，使渐进模糊底边与外壳颜色对齐。
                val sheetContentBackdrop = rememberLayerBackdrop(
                    onDraw = remember(sheetBgColor) {
                        {
                            drawRect(sheetBgColor)
                            drawContent()
                        }
                    },
                )
                LaunchedEffect(sheetContentBackdrop) {
                    onSheetContentBackdropCreated?.invoke(sheetContentBackdrop)
                }

                // 进入动画早期挂载采样层，避开动画结束后才编译带来的卡顿。
                val materialNone = NexioMaterial.isNone()
                var sheetBackdropMounted by remember { mutableStateOf(false) }
                LaunchedEffect(show, materialNone) {
                    if (show && !materialNone) {
                        delay(80.milliseconds)
                        sheetBackdropMounted = true
                    }
                }

                val placeholderOnDraw: DrawScope.() -> Unit = remember(sheetBgColor) {
                    {
                        drawRect(
                            color = sheetBgColor,
                            topLeft = Offset(-size.width, -size.height),
                            size = Size(size.width * 3f, size.height * 3f),
                        )
                    }
                }
                val placeholderBackdrop = rememberCanvasBackdrop(placeholderOnDraw)

                CompositionLocalProvider(
                    LocalSheetTopBarMaterial provides topBarMaterial,
                    LocalSheetContentBackdrop provides
                        if (sheetBackdropMounted) sheetContentBackdrop else placeholderBackdrop,
                    LocalBlurBottomSheetContentExpanded provides isDetentExpanded,
                ) {
                    BlurBottomSheetDragHandle(
                        onDrag = detentState::dragBy,
                        onDragStarted = { detentState.beginDrag() },
                        onDragStopped = { velocity ->
                            detentState.settle(
                                velocityY = velocity,
                                velocityThresholdPx = velocityThresholdPx,
                                dismissThresholdPx = dismissThresholdPx,
                                onDismiss = currentOnDismissRequest,
                            )
                        },
                    )

                    // 内容区域：采样层捕获「底色 + 内容」。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isDetentExpanded) {
                                    Modifier.fillMaxHeight()
                                } else {
                                    Modifier.wrapContentHeight()
                                },
                            )
                            .nestedScroll(scrollState.nestedScrollConnection)
                            .sheetTopOpacityMask(84.dp) { shadowAlpha.value }
                            .then(
                                if (sheetBackdropMounted) {
                                    Modifier.layerBackdrop(sheetContentBackdrop)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        content()
                    }

                    BlurBottomSheetHeader(
                        title = title,
                        sheetBgColor = sheetBgColor,
                        titleBarHeight = 76.dp,
                        startAction = startAction,
                        endAction = endAction,
                    )
                }
            },
        )
    }
}

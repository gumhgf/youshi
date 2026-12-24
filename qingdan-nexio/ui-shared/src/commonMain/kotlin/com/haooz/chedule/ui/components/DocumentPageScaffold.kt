package com.haooz.chedule.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.haooz.chedule.i18n.CommonStr
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.chedule.ui.activities.setting.LocalTabletSettingsPaneChrome
import com.haooz.chedule.ui.utils.AppMaterialSettings
import com.haooz.chedule.ui.utils.LocalNativeDocumentChrome
import com.haooz.chedule.ui.utils.hostVerticalBarEdge
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.platform.isRenderEffectSupported
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.overscroll.LocalOverScrollState
import com.haooz.nexioui.scrolledge.LocalScrollEdgeState
import com.haooz.nexioui.overscroll.OverScrollState

/** 默认采样指纹：静态键，只随折叠/滚动判据重录（上游口径）。 */
private object StaticPageRecordKey

/** 顶部糊带基准高度（不含状态栏）。 */
internal val PageBlurBaseHeight: Dp = 72.dp

/**
 * 页内坐标系：不包含外层卡片形变和路由转场的缩放、平移。
 *
 * 空态垂直定锚读它拿页面根的窗口位置，首帧即可算好落点，不必等动画结束再居中。
 */
internal class DocumentPageLayout(val scrollBehavior: SharedScrollBehavior) {
    var root: LayoutCoordinates? = null
}

/** 当前页的 [DocumentPageLayout]；不在脚手架内为 null。 */
internal val LocalDocumentPageLayout = compositionLocalOf<DocumentPageLayout?> { null }

/** 存在头部组件（搜索框、分段控件）时，顶部糊带的额外高度。 */
internal val HeaderComponentBlurExtra: Dp = 72.dp

/**
 * 标题下方的固定头部内容（分段控件、搜索框等）。
 *
 * 统一把内容顶到折叠标题之下，并跟随标题一起让出高度；调用方不要再自行计算这段偏移。
 */
@Composable
fun PageHeaderContent(
    paddingValues: PaddingValues,
    scrollBehavior: SharedScrollBehavior?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .padding(
                top = paddingValues.calculateTopPadding() +
                    CollapsibleTopAppBarDefaults.CollapsedHeight,
            )
            .collapsibleTopInset(scrollBehavior)
            .fillMaxWidth(),
        content = content,
    )
}

/**
 * 全屏文档页脚手架：折叠大标题顶栏、玻璃返回按钮与内容采样层。
 *
 * 页面内容会被录制进采样层 [GlassBackdrop]，顶栏按钮和页面浮层都以它作为玻璃折射的来源。
 *
 * @param recordKey 采样层的结构指纹。null 表示每帧重录；传入稳定的键（如数据版本）可在内容
 *   静止时跳过重录。键必须覆盖所有会改变被采样像素的因素，否则玻璃会采到旧帧。
 * @param pageBlurDp 页面级模糊半径（dp，绘制期取值），0 表示不模糊。内容层、顶栏层与浮层
 *   各自成层，因此不会把页内浮层（如翻面卡片）一起糊掉。
 * @param chromeBlocked 页面浮层是否接管顶栏。为 true 时顶栏区域拦下点击并转给 [onChromeBlockedTap]。
 * @param endAction 顶栏右侧动作；第三个参数是采样层，供玻璃按钮折射页面内容。
 * @param overlay 覆盖整页的浮层（下拉菜单等），绘制在顶栏之上，同样跟随页面级模糊。
 * @param headerOverlay 标题下方的固定头部内容，与顶栏按钮共用同一份材质状态。
 */
@Composable
fun DocumentPageScaffold(
    title: String,
    onBack: () -> Unit,
    recordKey: Any? = StaticPageRecordKey,
    pageBlurDp: (() -> Float)? = null,
    chromeBlocked: Boolean = false,
    onChromeBlockedTap: () -> Unit = {},
    endAction: (@Composable (backdropAlpha: Float, shadowAlpha: Float, backdrop: GlassBackdrop) -> Unit)? = null,
    overlay: (@Composable BoxScope.(liquidGlassBackdrop: GlassBackdrop) -> Unit)? = null,
    headerOverlay: (@Composable (backdrop: GlassBackdrop, scrollBehavior: SharedScrollBehavior) -> Unit)? = null,
    content: @Composable (scrollBehavior: SharedScrollBehavior, liquidGlassBackdrop: GlassBackdrop) -> Unit,
) {
    val nativeChrome = LocalNativeDocumentChrome.current
    val nativeBarInset = (nativeChrome?.barInset ?: 0.0).dp
    val showNavigationActions = nativeChrome == null
    val paneChrome = LocalTabletSettingsPaneChrome.current
    // 平板右栏不在屏幕左缘，宿主已按窗口避让过：页内再套一层 safeDrawing 会在左边多出
    // 一个状态栏高度的留白（右边没有），左右不对称。
    val horizontalSafeInsets = if (paneChrome.hostHandlesHorizontalInsets) {
        Modifier
    } else {
        Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    }
    val backgroundColor = NexioTheme.colorScheme.surface
    val primaryColor = NexioTheme.colorScheme.primary
    val tintArgb = remember(primaryColor) { primaryColor.toArgb().toLong() }

    SideEffect {
        nativeChrome?.title = title
        nativeChrome?.tintArgb = tintArgb
    }

    val liquidGlassBackdrop = rememberLayerBackdrop()
    val scrollBehavior = rememberSharedScrollBehavior()
    val pageLayout = remember(scrollBehavior) { DocumentPageLayout(scrollBehavior) }
    // 每页独立的 overscroll 作用域：内容与顶栏必须读同一个实例，否则越界回弹无法驱动顶栏材质。
    val pageOverScrollState = remember { OverScrollState() }
    // 上游口径：recordKey 默认静态键，只随折叠/滚动/越界变化重录，
    // 静止不录；传 null 才每帧重录。旧库时代的节流补丁已随升库撤掉。
    val docMustRecord: () -> Boolean = remember(scrollBehavior, pageOverScrollState) {
        var lastHeightOffset = Float.NaN
        var lastScrolled = Float.NaN
        var lastOverScroll = Float.NaN
        var lastForkOverScroll = Float.NaN
        // 入场窗口持续重录：静态键下首帧录到的可能是数据未就绪的旧画面
        // （如个人页头像/昵称异步加载、蓝色卡片残影停在顶栏模糊里），
        // 滑动才消失。入场 900ms 内每帧重录覆盖转场与异步数据落定。
        var entryFrames = 0
        {
            val heightOffset = scrollBehavior.state.heightOffset
            val scrolled = scrollBehavior.edge.scrolledPx
            val overScroll = scrollBehavior.edge.overScrollPx
            // fork 页内滚动容器走 OverScrollState 接线，一并纳入判据。
            val forkOverScroll = pageOverScrollState.offset
            val moved = heightOffset != lastHeightOffset ||
                scrolled != lastScrolled ||
                overScroll != lastOverScroll ||
                forkOverScroll != lastForkOverScroll
            lastHeightOffset = heightOffset
            lastScrolled = scrolled
            lastOverScroll = overScroll
            lastForkOverScroll = forkOverScroll
            moved || entryFrames++ < 60
        }
    }
    // 两个模糊图层各自持有一份 RenderEffect 缓存，半径不变时复用同一实例。
    val topBarBlur = rememberPageBlurModifier(pageBlurDp)
    val overlayBlur = rememberPageBlurModifier(pageBlurDp)

    CompositionLocalProvider(
        LocalOverScrollState provides pageOverScrollState,
        LocalScrollEdgeState provides scrollBehavior.edge,
        LocalDocumentPageLayout provides pageLayout,
    ) {
        // 全站统一的材质判据：按钮玻璃与阴影都从这里取值。
        val material = rememberTopBarMaterialState(scrollBehavior)
        Scaffold(
            modifier = Modifier
                .background(backgroundColor)
                .then(horizontalSafeInsets)
                .consumeWindowInsets(PaddingValues(top = nativeBarInset)),
            topBar = {},
        ) { paddingValues ->
            Box(modifier = Modifier.fillMaxSize().onPlaced { pageLayout.root = it }) {
                val pageScope = this

                // 采样层只包内容：顶栏按钮与浮层在层外，避免玻璃采样到自身。
                Box(
                    modifier = if (LocalNexioMinimalStyle.current) {
                        // 0.5.5 性能：极简下材质锁 NONE、没有 layerBackdrop
                        // 录制层，页面绘制树在进页转场（宿主 600ms 平移）
                        // 期间逐帧重录整页，是「我的」页等页面进页掉帧的
                        // 结构性原因（玻璃有录制层、静止时一帧只贴图）。
                        // 补一层视觉中性的 graphicsLayer 把内容录成一层：
                        // 转场平移只搬运图层、不重录内容，行为对齐玻璃。
                        // 只挂极简分支——玻璃的无材质档保持原口径不动。
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer()
                    } else if (AppMaterialSettings.isNoneTier()) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .layerBackdrop(
                                liquidGlassBackdrop,
                                recordKey = recordKey,
                                mustRecord = docMustRecord,
                            )
                    }
                ) {
                    content(scrollBehavior, liquidGlassBackdrop)
                }

                // 顶栏独立成层：页面级模糊糊不到标题，而整页共用一个模糊层又会把页内浮层一起糊掉。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(topBarBlur)
                ) {
                    ProgressiveBlurTopBar(
                        backdrop = liquidGlassBackdrop,
                        // 有头部组件时加高糊带，先盖住组件再淡出。
                        height = if (headerOverlay == null) {
                            Dp.Unspecified
                        } else {
                            PageBlurBaseHeight +
                                (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() -
                                    nativeBarInset).coerceAtLeast(0.dp) +
                                HeaderComponentBlurExtra
                        },
                        topInsetAdjustment = nativeBarInset,
                        noTopStatusBar = hostVerticalBarEdge(),
                    ) {
                        CollapsibleTopAppBar(
                            title = title,
                            largeTitle = title,
                            // 平板右栏的标题锁定为折叠态。
                            showLargeTitle = if (paneChrome.forceCollapsedTitle) false else null,
                            modifier = Modifier,
                            scrollBehavior = scrollBehavior,
                            materialState = material,
                            contentPadding = {},
                            startAction = if (showNavigationActions && paneChrome.showBackButton) {
                                { backdropAlpha, shadowAlpha ->
                                    IconButton(
                                        onClick = onBack,
                                        backdrop = liquidGlassBackdrop,
                                        icon = NexioIcons.ChevronBackward,
                                        contentDescription = CommonStr.back(),
                                        performHapticFeedback = false,
                                        iconSize = 25.dp,
                                        iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                                        backdropAlpha = backdropAlpha,
                                        shadowAlpha = shadowAlpha,
                                    )
                                }
                            } else null,
                            endAction = if (showNavigationActions) {
                                endAction?.let { action ->
                                    { backdropAlpha, shadowAlpha ->
                                        action(backdropAlpha, shadowAlpha, liquidGlassBackdrop)
                                    }
                                }
                            } else null,
                        )
                    }

                    // 页面浮层接管顶栏时，拦下糊带内的返回 / 更多，点击交给浮层退出。
                    if (chromeBlocked) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onChromeBlockedTap,
                                )
                        )
                    }
                }

                if (headerOverlay != null) {
                    PageHeaderContent(
                        paddingValues = paddingValues,
                        scrollBehavior = scrollBehavior,
                    ) {
                        // 头部组件与顶栏按钮共用材质状态，保证同一帧出现。
                        CompositionLocalProvider(LocalTopBarMaterial provides material) {
                            headerOverlay(liquidGlassBackdrop, scrollBehavior)
                        }
                    }
                }

                if (overlay != null) {
                    // 浮层叠在整页之上，同样吃页面级模糊，避免糊掉的页面上突兀地留一块清晰区域。
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(overlayBlur)
                    ) {
                        overlay.invoke(pageScope, liquidGlassBackdrop)
                    }
                }
            }
        }
    }
}

/**
 * 页面级模糊修饰符：把整块内容渲染进独立图层后整体模糊。
 *
 * 半径在绘制期读取，动画期间逐帧生效但不触发重组；半径不变时复用同一个 [BlurEffect]，
 * 避免每次绘制都重建 RenderEffect 连带触发图层重绘。
 */
@Composable
private fun rememberPageBlurModifier(blurDp: (() -> Float)?): Modifier {
    if (blurDp == null) return Modifier
    val supported = remember { isRenderEffectSupported() }
    val cache = remember { BlurEffectCache() }
    val currentBlurDp = rememberUpdatedState(blurDp)
    return remember(cache) {
        Modifier.graphicsLayer {
            val blurDpValue = currentBlurDp.value?.invoke() ?: 0f
            val radiusPx = if (supported && blurDpValue > 0.01f) blurDpValue.dp.toPx() else 0f
            val effect = cache.get(radiusPx)
            if (renderEffect !== effect) renderEffect = effect
        }
    }
}

/** 按半径缓存 [BlurEffect]：半径未变化时返回同一实例，避免重复设置图层效果。 */
private class BlurEffectCache {
    private var radiusPx = Float.NaN
    private var effect: BlurEffect? = null

    fun get(radiusPx: Float): BlurEffect? {
        if (radiusPx != this.radiusPx) {
            this.radiusPx = radiusPx
            effect = if (radiusPx > 0f) {
                BlurEffect(null, radiusPx, radiusPx, TileMode.Clamp)
            } else {
                null
            }
        }
        return effect
    }
}

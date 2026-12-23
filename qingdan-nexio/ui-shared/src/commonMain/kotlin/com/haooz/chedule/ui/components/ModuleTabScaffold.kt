// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.bottombar.BottomBar
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.navigationback.NavigationBackHandlerFor
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.LocalNexioMotionScale
import com.haooz.chedule.ui.utils.AppMaterialSettings
import com.haooz.softglass.backdrop.backdrops.LayerBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop

/** 模块内底栏的一个页签。 */
data class ModuleTab(
    val label: String,
    val icon: ImageVector,
)

/**
 * 模块二级界面需要为悬浮底栏预留的底部高度（内容 `contentPadding.bottom` 用它）。
 *
 * **与一级导航同一口径**：底栏是**悬浮覆盖层**，内容滚到它下方，
 * 不为它整块让位（那会在底栏后面留一条永远空着的白条，与一级导航不一致）。
 *
 * 计算：胶囊高 56dp + 浮动留白（`bottomFloatingPadding` 的口径，这里内联同样算法）。
 */
@Composable
fun moduleTabBottomInset(): Dp {
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val floating = maxOf(navInset + 2.dp, 22.dp)
    return 56.dp + floating + 8.dp
}

/** 供内容区读取「该留多少底部内边距」（避免各页面各算一遍）。 */
val LocalModuleTabBottomInset = staticCompositionLocalOf { 86.dp }

/**
 * 模块二级界面的通用外壳。
 *
 * 与一级导航**同构**：
 * - 底栏**悬浮**在内容之上（`Box` 叠层 + `align(BottomCenter)`），内容不被截断；
 * - 内容区只通过 `contentPadding.bottom`（见 [LocalModuleTabBottomInset]）留出滚动余量；
 * - 模块内按返回一律退出整个模块；
 * - 切换交叉淡入 + 轻横移，时长乘 `LocalNexioMotionScale`。
 *
 * @param backdrop 模块采样层：内容区录进它、悬浮底栏玻璃采它（与一级导航
 *   「内容层录制 + 底栏在层外采样」同构）。此前只把 backdrop 传给底栏却从不
 *   录制，玻璃档下底栏采到透明层、没有模糊背景（真机反馈看不清）。
 *   ⚠ 内容区内不得再有采这层的玻璃件（自引用成环）；页内玻璃件采各自
 *   DocumentPageScaffold 的内容层。
 * @param bottomBarHeight 底栏胶囊高度（与一级导航一致，默认 56dp）
 */
@Composable
fun ModuleTabScaffold(
    tabs: List<ModuleTab>,
    initialIndex: Int,
    onExit: () -> Unit,
    backdrop: LayerBackdrop,
    modifier: Modifier = Modifier,
    bottomBarHeight: Dp = 56.dp,
    content: @Composable (index: Int) -> Unit,
) {
    var tab by remember { mutableIntStateOf(initialIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))) }
    val motion = LocalNexioMotionScale.current
    val dur = if (motion <= 0f) 0 else (220 * motion).toInt().coerceAtLeast(1)
    // 采样录制键只跟「已落定页签」走：切页动画期冻结采样（旧键不变、不重录），
    // 动画播完 settledTab 追上才补录一帧。此前 recordKey=null 每帧全屏录制，
    // 与页内 DocumentPageScaffold 的录制层叠加，进二级页/切页签都掉帧。
    var settledTab by remember { mutableIntStateOf(tab) }
    LaunchedEffect(tab, dur) {
        if (settledTab == tab) return@LaunchedEffect
        if (dur > 0) kotlinx.coroutines.delay(dur.toLong())
        settledTab = tab
    }
    // 页内滚动/数据变化时底栏采样不能长期停在旧帧：mustRecord 节流到
    // 最多约 11fps 重录（draw 发生时才求值，静止不录），观感是磨砂跟随、
    // 开销约为逐帧录制的五分之一。单调时钟避免系统时间跳变影响节流。
    val moduleMustRecord: () -> Boolean = remember {
        val origin = kotlin.time.TimeSource.Monotonic.markNow()
        var lastRecordMs = -90L
        {
            val nowMs = origin.elapsedNow().inWholeMilliseconds
            val due = nowMs - lastRecordMs >= 90L
            if (due) lastRecordMs = nowMs
            due
        }
    }

    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val floating = maxOf(navInset + 2.dp, 22.dp)
    // 内容需要留出的底部高度：胶囊 + 浮动留白 + 一点呼吸
    val contentBottomInset = bottomBarHeight + floating + 8.dp

    NavigationBackHandlerFor(
        enabled = true,
        onBackCompleted = onExit,
        onBackCancelled = {},
    )

    CompositionLocalProvider(LocalModuleTabBottomInset provides contentBottomInset) {
        Box(modifier.fillMaxSize()) {
            // 内容铺满整屏（底栏是覆盖层，不占布局位置）
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val forward = targetState > initialState
                    (fadeIn(tween(dur)) +
                        slideInHorizontally(tween(dur)) { w -> if (forward) w / 14 else -w / 14 })
                        .togetherWith(
                            fadeOut(tween((dur * 0.7f).toInt().coerceAtLeast(1))) +
                                slideOutHorizontally(tween(dur)) { w -> if (forward) -w / 18 else w / 18 },
                        )
                },
                // 内容录进模块采样层供底栏玻璃模糊。稳定键 settledTab +
                // 节流 mustRecord（见上）；backdrop 由调用方以 recordScale=0.5
                // 创建（纯采样降采样，离屏面积四分之一，上屏内容全分辨率）。
                // 极简/无材质档底栏走实色面、不采样，跳过录制省一遍离屏绘制。
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (LocalNexioMinimalStyle.current || AppMaterialSettings.isNoneTier()) {
                            Modifier
                        } else {
                            Modifier.layerBackdrop(
                                backdrop,
                                recordKey = settledTab,
                                mustRecord = moduleMustRecord,
                            )
                        },
                    ),
                label = "module-tab",
            ) { index ->
                content(index)
            }

            // 悬浮底栏：与一级导航同样的贴底口径（inset + 2dp，下限 22dp）
            BottomBar(
                items = tabs.map { BottomBarItem(icon = it.icon, label = it.label) },
                selectedIndex = tab,
                onSelect = { tab = it },
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = floating),
            )
        }
    }
}
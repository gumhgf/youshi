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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.bottombar.BottomBar
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.navigationback.NavigationBackHandlerFor
import com.haooz.nexioui.theme.LocalNexioMotionScale
import com.haooz.softglass.backdrop.GlassBackdrop

/** 模块内底栏的一个页签。 */
data class ModuleTab(
    val label: String,
    val icon: ImageVector,
)

/**
 * 模块二级界面的通用外壳（0.8.0）。
 *
 * 快递与洗澡（后续还有别的模块）共用这一套导航语义，避免每个模块各写一份：
 * - **进入模块时底栏切换为模块自己的页签**，退出恢复主导航；
 * - **模块内按返回一律退出整个模块**（不逐页签回退）；
 * - 切换用交叉淡入 + 轻微横移，时长乘 `LocalNexioMotionScale`（减动效 → 即时）；
 * - 底栏复用宿主传入的 [backdrop]，与主底栏同一材质。
 *
 * @param tabs 页签列表（顺序即底栏顺序）
 * @param initialIndex 初始页签（快递默认落「包裹」，洗澡默认落「用水」）
 * @param onExit 退出模块（宿主 pop 回上一级）
 * @param backdrop 宿主采样层
 * @param bottomInset 内容底部为底栏预留的高度
 * @param content 按页签下标渲染内容
 */
@Composable
fun ModuleTabScaffold(
    tabs: List<ModuleTab>,
    initialIndex: Int,
    onExit: () -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    bottomInset: androidx.compose.ui.unit.Dp = 88.dp,
    content: @Composable (index: Int) -> Unit,
) {
    var tab by remember { mutableIntStateOf(initialIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))) }
    val motion = LocalNexioMotionScale.current
    val dur = if (motion <= 0f) 0 else (220 * motion).toInt().coerceAtLeast(1)

    // 模块内返回：直接退出整个模块（不逐页签回退）。
    NavigationBackHandlerFor(
        enabled = true,
        onBackCompleted = onExit,
        onBackCancelled = {},
    )

    Box(modifier.fillMaxSize()) {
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
            modifier = Modifier.fillMaxSize().padding(bottom = bottomInset),
            label = "module-tab",
        ) { index ->
            content(index)
        }

        BottomBar(
            items = tabs.map { BottomBarItem(icon = it.icon, label = it.label) },
            selectedIndex = tab,
            onSelect = { tab = it },
            backdrop = backdrop,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
        )
    }
}
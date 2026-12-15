// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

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
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.bottombar.BottomBar
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.BankCards
import com.haooz.nexioui.icon.extended.FileDownloads
import com.haooz.nexioui.icon.extended.Contacts
import com.haooz.nexioui.navigationback.NavigationBackHandlerFor
import com.haooz.nexioui.theme.LocalNexioMotionScale
import com.haooz.softglass.backdrop.GlassBackdrop

/**
 * 快递模块的二级界面（自带底部导航三页签：身份码 / 包裹 / 我的）。
 *
 * 导航口径（与校园页协调，0.8.0 定案）：
 * - 进入时底栏切换为**模块自己的**三页签，退出恢复主导航；
 * - **模块内按返回一律退出整个模块**，不逐页签回退（`onExit`）；
 * - 默认落「包裹」页（第 1 个），通知深链同样落这里；
 * - 切换用交叉淡入 + 轻微横移，时长乘 `LocalNexioMotionScale`（减动效 → 0 即时）。
 *
 * 骨架节点：三页先给可用的空壳（真实空态文案），数据链路后续节点往里填。
 *
 * @param backdrop 宿主采样层，底栏玻璃复用它（与主底栏同一材质）。
 * @param onExit 退出模块，由宿主 pop 回校园页。
 */
@Composable
fun ExpressScreen(
    backdrop: GlassBackdrop,
    onExit: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(ExpressTab.PARCEL.ordinal) }
    val motion = LocalNexioMotionScale.current
    val dur = if (motion <= 0f) 0 else (220 * motion).toInt().coerceAtLeast(1)

    // 模块内返回：直接退出模块（不逐页签回退），与校园页返回优先级规则协调。
    NavigationBackHandlerFor(
        enabled = true,
        onBackCompleted = onExit,
        onBackCancelled = {},
    )

    Box(Modifier.fillMaxSize()) {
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
            modifier = Modifier.fillMaxSize().padding(bottom = 88.dp),
            label = "express-tab",
        ) { t ->
            when (ExpressTab.entries[t]) {
                ExpressTab.CODE -> ExpressCodePage(onExit = onExit)
                ExpressTab.PARCEL -> ExpressParcelPage(backdrop = backdrop, onExit = onExit)
                ExpressTab.MINE -> ExpressMinePage(onExit = onExit)
            }
        }

        BottomBar(
            items = ExpressTab.entries.map {
                BottomBarItem(
                    icon = it.icon(),
                    label = it.label,
                )
            },
            selectedIndex = tab,
            onSelect = { tab = it },
            backdrop = backdrop,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
        )
    }
}

/** 模块三页签（顺序即底栏顺序，与 SchedR 一致：身份码 / 包裹 / 我的）。 */
enum class ExpressTab(val label: String) {
    CODE("身份码"),
    PARCEL("包裹"),
    MINE("我的"),
    ;

    fun icon() = when (this) {
        CODE -> NexioIcons.BankCards
        PARCEL -> NexioIcons.FileDownloads
        MINE -> NexioIcons.Contacts
    }
}
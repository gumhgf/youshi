// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.BankCards
import com.haooz.nexioui.icon.extended.FileDownloads
import com.haooz.nexioui.icon.extended.Contacts
import com.haooz.chedule.ui.components.ModuleTab
import com.haooz.chedule.ui.components.ModuleTabScaffold
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.ui.components.text.miuix.Text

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
    // 控制器挂在这一层：切换页签时**不重建**（登录态、身份码都活在它身上）。
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val ctrl = remember { ExpressController(context, scope) }

    // 包裹详情状态提升到这一层：面板宿主挂在 ModuleTabScaffold 之后绘制，
    // 打开时遮罩盖住模块底栏、页签点不到（挂在包裹页内容槽里会被底栏压住）。
    var detailParcel by remember { mutableStateOf<ExpressParcel?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
        // 导航壳统一走组件层的 ModuleTabScaffold（与洗澡等模块共用同一套语义）。
        ModuleTabScaffold(
            tabs = ExpressTab.entries.map { ModuleTab(label = it.label, icon = it.icon()) },
            initialIndex = ExpressTab.PARCEL.ordinal,
            onExit = onExit,
            backdrop = backdrop,
        ) { index ->
            when (ExpressTab.entries[index]) {
                ExpressTab.CODE -> ExpressCodePage(ctrl = ctrl, onExit = onExit)
                ExpressTab.PARCEL -> ExpressParcelPage(
                    ctrl = ctrl,
                    backdrop = backdrop,
                    onExit = onExit,
                    onOpenDetail = { detailParcel = it },
                )
                ExpressTab.MINE -> ExpressMinePage(ctrl = ctrl, onExit = onExit)
            }
        }

        // 面板始终留在组合里、只切 parcel（内部留快照），关闭走退场动画。
        ExpressDetailSheet(
            parcel = detailParcel,
            ctrl = ctrl,
            onDismiss = { detailParcel = null },
            onCopy = { toast = "已复制 $it" },
        )

        toast?.let {
            LaunchedEffect(it) {
                kotlinx.coroutines.delay(1800)
                toast = null
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Card(
                    modifier = Modifier.padding(bottom = 120.dp),
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(it, fontSize = 12.sp, color = NexioTheme.colorScheme.onSurface)
                }
            }
        }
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
package com.haooz.chedule.qingdan

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.window.isTabletWidth
import com.haooz.chedule.ui.components.pageTopExtra

/**
 * 清单自研整页的统一骨架口径（0.4.2 修复「顶部没距离/标题重叠」）。
 *
 * 背景：宿主的 [com.haooz.chedule.ui.components.DocumentPageScaffold] 把折叠
 * 大标题顶栏浮画在内容之上，内容必须自己让位——原版页面（设置/偏好/开源
 * 协议等）的统一做法是三件套：
 * 1. 静态顶距 = 状态栏 + [CollapsibleTopAppBarDefaults.CollapsedHeight] +
 *    [pageTopExtra]（见 ui-shared PageTopSpacing 的设计规范）；
 * 2. [collapsibleTopInset] 在布局期补齐大标题展开比折叠多出的高度差，
 *    内容随标题折叠/展开跟随；
 * 3. nestedScroll 接上顶栏的 scrollBehavior，滚动驱动标题折叠。
 *
 * 0.4.0 的工具页（垃圾桶/习惯/统计/模板/三视图）只给了 top = 8.dp、三件套
 * 一件没接，于是首卡直接顶到状态栏下、与大标题重叠（用户 2026-11-30
 * 真机截图）。本文件把三件套收成两个函数，所有 Qingdan 路由整页统一调用，
 * 不再逐页手算。此前 Mine/Lists/Focus 用的 84.dp 魔数（PAGE_TOP_PADDING，
 * 旧壳顶栏时代的估值）也由本口径取代（仅路由整页形态，页签内嵌形态仍走
 * 旧 pageContentPadding，不在此列）。
 */

/**
 * 可滚动内容的顶栏让位链（顺序与原版页面一致：越界回弹 → 滚动触感 →
 * 折叠让位 → 采样连接）。scrollBehavior 为空（内嵌/旧壳调用）时只保留
 * 回弹与触感两段，不接折叠链。
 */
fun Modifier.qingdanDocScroll(scrollBehavior: SharedScrollBehavior?): Modifier {
    var result = this
        .overScrollVertical()
        .scrollEndHaptic(hapticFeedbackType = HapticFeedbackType.TextHandleMove)
    if (scrollBehavior != null) {
        result = result
            .collapsibleTopInset(scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    }
    return result
}

/**
 * 路由整页的内容内边距（原版文档页口径）：顶 = 状态栏 + 折叠栏高 +
 * [pageTopExtra]；横向手机 16 / 平板 20；底 60。
 * [hasSmallTitle]：页面首项是分组小标题（SmallTitle）时传 true。
 */
@Composable
fun qingdanDocPadding(hasSmallTitle: Boolean = false): PaddingValues {
    val isTablet = isTabletWidth()
    val horizontal = if (isTablet) 20.dp else 16.dp
    return PaddingValues(
        start = horizontal,
        end = horizontal,
        top = qingdanDocTopPadding(hasSmallTitle),
        bottom = 60.dp,
    )
}

/** 非滚动整页（固定 Column）的静态顶距：状态栏 + 折叠栏高 + pageTopExtra。 */
@Composable
fun qingdanDocTopPadding(hasSmallTitle: Boolean = false): Dp {
    val density = LocalDensity.current
    val statusBar = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    return statusBar +
        CollapsibleTopAppBarDefaults.CollapsedHeight +
        pageTopExtra(isTabletWidth(), hasSmallTitle)
}

/**
 * 二级模块页面（快递 / 洗澡）的内容内边距：与 [qingdanDocPadding] 同口径，
 * **只把底部换成悬浮底栏的 inset**（`LocalModuleTabBottomInset`）。
 *
 * 为什么不能直接用 [qingdanDocPadding]：
 * - 它的 bottom 是 60dp（路由整页口径），二级页面底栏是悬浮胶囊，需要 ~86dp；
 * - 它的横向是 16/20（手机/平板），二级页面沿用同一横向，不要自己写 0。
 */
@Composable
fun moduleDocPadding(hasSmallTitle: Boolean = true): PaddingValues {
    val isTablet = isTabletWidth()
    val horizontal = if (isTablet) 20.dp else 16.dp
    return PaddingValues(
        start = horizontal,
        end = horizontal,
        top = qingdanDocTopPadding(hasSmallTitle),
        bottom = com.haooz.chedule.ui.components.LocalModuleTabBottomInset.current,
    )
}

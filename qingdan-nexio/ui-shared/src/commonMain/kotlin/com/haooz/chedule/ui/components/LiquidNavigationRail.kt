package com.haooz.chedule.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.haooz.chedule.i18n.ChromeStr
import com.haooz.chedule.i18n.CommonStr
import com.haooz.chedule.ui.qingdan.QingdanRailEntry
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ContactsBook
import com.haooz.nexioui.icon.extended.Album
import com.haooz.nexioui.icon.extended.All
import com.haooz.nexioui.icon.extended.Backup
import com.haooz.nexioui.icon.extended.ConvertFile
import com.haooz.nexioui.icon.extended.Edit
import com.haooz.nexioui.icon.extended.Folder
import com.haooz.nexioui.icon.extended.ListView
import com.haooz.nexioui.icon.extended.Months
import com.haooz.nexioui.icon.extended.Recent
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.tabletnav.TabletNavDefaults
import com.haooz.nexioui.tabletnav.TabletNavItem
import com.haooz.nexioui.tabletnav.TabletNavigation
import com.haooz.softglass.backdrop.GlassBackdrop

/** rail 条目 ↔ pager 页号的映射（与 items 同步构建）。 */
private class RailNavModel(
    val items: List<TabletNavItem>,
    /** 每个条目对应的 pager 页号。 */
    val pageOfItem: List<Int>,
    /** pager 页号 → 条目下标。 */
    val itemIndexOfPage: Map<Int, Int>,
)

/** 清单二级条目的图标语义键 → 图标（键的约定见 QingdanRailEntry；飞出面板共用）。 */
internal fun qingdanEntryIcon(key: String): ImageVector = when (key) {
    "inbox" -> NexioIcons.Folder
    "all" -> NexioIcons.All
    "today" -> NexioIcons.Album
    "tomorrow" -> NexioIcons.Months
    "week" -> NexioIcons.Recent
    "manage" -> NexioIcons.Edit
    else -> NexioIcons.ListView
}

/**
 * 平板导航：侧栏与顶栏胶囊由 nexioui 的 [TabletNavigation] 统一绘制。
 *
 * 应用只负责提供导航项、文案与「回到今天」插槽；展开、形变、吸附与点选都在库内完成。
 *
 * 清单 fork 0.3.3：非排班页序与手机统一（今日 0 / 清单 1 / 课表 2 / 设置 3 /
 * 课程管理 4 / 切换课表 5）。
 *
 * 0.5.6：清单二级导航改「向右展开」。0.3.3 时把二级条目（智能视图 + 全部
 * 清单 + 管理入口，条目由清单侧经 QingdanMenuBridge 发布）插入 rail 内部
 * 向下展开，清单一多就展开不全、遮挡挤压栏内其他项；本版撤出栏内插入，
 * 改为 [QingdanRailFlyoutPanel] 从侧栏右沿飞出：触发条件与旧版一致（侧栏
 * 展开态、清单为当前页、非顶栏形态），点选条目即收起，再点一次 rail 的
 * 清单主条目可重新打开；切页 / 收起侧栏 / 顶栏形变时自动消失。rail 本体
 * 条目恢复为恒定六个主页。收起（图标轨）时不显示面板。平板不做长按二级
 * 菜单，rail 无挂载点，保持没有。
 */
@Composable
fun LiquidNavigationRail(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    backdrop: GlassBackdrop,
    isShiftMode: Boolean,
    /** 屏幕圆角（px）；宿主注入，0 = 取不到 */
    screenCornerRadiusPx: Float = 0f,
    modifier: Modifier = Modifier,
    onSidebarExpandedChange: ((Boolean) -> Unit)? = null,
    showBackToNow: Boolean = false,
    onBackToNow: () -> Unit = {},
    /** 清单页的 pager 页号（页序契约恒为 1，见 CourseScheduleAppState.qingdanTabIndex）。 */
    qingdanPageIndex: Int = 1,
    /** 清单二级条目（桥发布）；空 = 飞出面板不显示。 */
    qingdanEntries: List<QingdanRailEntry> = emptyList(),
    /** 当前过滤值（桥），用于飞出面板条目的选中高亮。 */
    qingdanFilter: String? = null,
    /** 二级条目点选回调（过滤写入 / 管理入口都在宿主侧落桥）。 */
    onQingdanEntrySelected: (QingdanRailEntry) -> Unit = {},
) {
    // 读展开态：展开/收起会重组本组件（飞出面板的显隐跟随它）。
    val sidebarExpanded = TabletNavSideState.expanded
    val topBarMode = TabletNavSideState.topBarMode

    val navModel = remember(isShiftMode, qingdanPageIndex) {
        if (isShiftMode) {
            RailNavModel(
                items = listOf(
                    TabletNavItem(
                        icon = NexioIcons.Months,
                        label = ChromeStr.shiftSchedule(),
                        inTopBar = true,
                    ),
                    TabletNavItem(
                        icon = NexioIcons.Demibold.Settings,
                        label = CommonStr.settings(),
                        inTopBar = true,
                    ),
                ),
                pageOfItem = listOf(0, 1),
                itemIndexOfPage = mapOf(0 to 0, 1 to 1),
            )
        } else {
            val items = mutableListOf<TabletNavItem>()
            val pageOfItem = mutableListOf<Int>()
            val itemIndexOfPage = mutableMapOf<Int, Int>()
            fun addPage(icon: ImageVector, label: String, page: Int, sectionTitle: String? = null) {
                itemIndexOfPage[page] = items.size
                items += TabletNavItem(
                    icon = icon,
                    label = label,
                    inTopBar = true,
                    sectionTitle = sectionTitle,
                )
                pageOfItem += page
            }
            addPage(NexioIcons.Album, CommonStr.today(), 0)
            addPage(NexioIcons.ListView, CommonStr.tasks(), qingdanPageIndex)
            // 0.6.33：校园插入第 2 页，课表与后续设置类页整体顺延一位
            // （课表 2→3、设置 3→4、课程管理 4→5、切换课表 5→6），
            // 与手机底栏共用同一套页号语义。
            addPage(NexioIcons.ContactsBook, CommonStr.campus(), 2)
            addPage(NexioIcons.Months, ChromeStr.schedule(), 3)
            addPage(NexioIcons.Demibold.Settings, CommonStr.settings(), 4)
            // 「数据管理」分组照原版机制：分组标题挂在分组首项上。
            addPage(NexioIcons.Backup, ChromeStr.courseManage(), 5, ChromeStr.dataManagement())
            addPage(NexioIcons.ConvertFile, ChromeStr.switchSchedule(), 6)
            RailNavModel(
                items = items,
                pageOfItem = pageOfItem,
                itemIndexOfPage = itemIndexOfPage,
            )
        }
    }

    val selectedItemIndex = navModel.itemIndexOfPage[selectedTab] ?: 0

    // 飞出面板显隐：基础条件与 0.3.3 栏内二级条目的触发完全一致（展开态 +
    // 清单为当前页），另加顶栏形态排除与「点选即收起」的一次性关闭标记；
    // 基础条件失效时标记自动复位，下次进入清单页照常打开。
    val flyoutBase = !isShiftMode && qingdanPageIndex >= 0 &&
            selectedTab == qingdanPageIndex && sidebarExpanded && !topBarMode &&
            qingdanEntries.isNotEmpty()
    var flyoutDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(flyoutBase) {
        if (!flyoutBase) flyoutDismissed = false
    }
    val flyoutVisible = flyoutBase && !flyoutDismissed

    LaunchedEffect(TabletNavSideState.expanded) {
        onSidebarExpandedChange?.invoke(TabletNavSideState.expanded)
    }

    Box(modifier = modifier) {
        TabletNavigation(
            items = navModel.items,
            selectedIndex = selectedItemIndex,
            onSelect = { itemIndex ->
                val page = navModel.pageOfItem.getOrNull(itemIndex) ?: return@TabletNavigation
                if (page == qingdanPageIndex && selectedTab == qingdanPageIndex) {
                    // 已在清单页时再点清单主条目：重新打开飞出面板（点选即
                    // 收起的对称出口）。
                    flyoutDismissed = false
                }
                onTabSelected(page)
            },
            backdrop = backdrop,
            state = TabletNavSideState,
            modifier = Modifier.fillMaxSize(),
            screenCornerRadiusPx = screenCornerRadiusPx,
            navigationLabel = ChromeStr.navigationLabel(),
            backToNow = if (showBackToNow) {
                {
                    BackToNowFloatingButton(
                        onClick = onBackToNow,
                        backdrop = backdrop,
                        label = ChromeStr.todayBadge(),
                        adaptiveToSidebarExpand = true,
                    )
                }
            } else {
                null
            },
        )

        AnimatedVisibility(
            visible = flyoutVisible,
            enter = fadeIn(tween(160)) + slideInHorizontally(tween(240)) { -it / 6 },
            exit = fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { -it / 6 },
            modifier = Modifier.fillMaxSize(),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // 侧栏面板右沿与 TabletNavigation 内部同公式：左缘 SideInset +
                // 面板宽（宿主宽 × 比例，下限 ExpandedMinWidth + SideInset）。
                val panelRightEdge = maxOf(
                    maxWidth * TabletNavDefaults.ExpandedWidthFraction,
                    TabletNavDefaults.ExpandedMinWidth + TabletNavDefaults.SideInset,
                )
                val flyoutWidth = minOf(
                    264.dp,
                    (maxWidth - panelRightEdge - 22.dp).coerceAtLeast(0.dp),
                )
                if (flyoutWidth > 0.dp) {
                    // 纵向与侧栏面板对齐：顶 = 状态栏 + 2dp，底留 BottomInset。
                    val statusBarPadding =
                        WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                    val flyoutTop = (if (statusBarPadding > 0.dp) statusBarPadding else 36.dp) + 2.dp
                    Box(
                        Modifier
                            .offset(x = panelRightEdge + 10.dp)
                            .width(flyoutWidth)
                            .fillMaxHeight()
                            .padding(top = flyoutTop, bottom = TabletNavDefaults.BottomInset),
                    ) {
                        QingdanRailFlyoutPanel(
                            entries = qingdanEntries,
                            currentFilter = qingdanFilter,
                            backdrop = backdrop,
                            onEntrySelected = { entry ->
                                flyoutDismissed = true
                                onQingdanEntrySelected(entry)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

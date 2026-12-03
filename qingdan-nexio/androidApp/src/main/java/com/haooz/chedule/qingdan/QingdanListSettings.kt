package com.haooz.chedule.qingdan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.checkboxpreference.CheckboxLocation
import com.haooz.nexioui.checkboxpreference.CheckboxPreference
import com.haooz.nexioui.dropdown.DropdownDefaults
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.ui.basic.OverlayDropdownMenu
import com.haooz.chedule.ui.components.text.material.Text

/**
 * 「清单设置」页（0.4.2 设置融合）：清单独有、原版没有的设置项收进这里，
 * 页面由原版设置主页（SettingsScreen）新增的「清单设置」入口进入，骨架与
 * 控件全部用原版口径——DocumentPageScaffold + qingdanDocScroll/
 * qingdanDocPadding + SmallTitle/Card/SwitchPreference/CheckboxPreference/
 * OverlayDropdownMenu，与原版「偏好设置」页同款。
 *
 * 收纳的五组（都只读写清单自己的设置存储，改完即时生效）：
 * - 任务提醒：总开关（QdReminderSettings）+ 精确闹钟授权行；
 * - 快捷添加：通知栏常驻快捷添加开关（QdQuickAddSettings，0.4.7）+ 磁贴提示；
 * - 任务滑动操作：左右滑动作多选（QingdanSwipeSettings）；
 * - 底栏手势：三个页签上滑动作单选下拉（QingdanBarGestureSettings）；
 * - 快捷菜单：按住滑动选择（QingdanMenuSettings）；
 * - 课程关联：单节课节关联的截止默认（QdSessionDueSettings，0.6.0）。
 *
 * 主题/材质/莫奈/触感不在这里——它们与原版「偏好设置」同键同存储，
 * 0.4.2 起只保留原版一处（自研外观页已下线）。
 */
@Composable
fun QingdanListSettingsPage(
    scrollBehavior: SharedScrollBehavior? = null,
    liquidGlassBackdrop: GlassBackdrop? = null,
    reminderEnabled: Boolean = true,
    onToggleReminder: (Boolean) -> Unit = {},
    exactAlarmAllowed: Boolean = true,
    onOpenExactAlarmSettings: () -> Unit = {},
    /** 通知栏快捷添加（0.4.7）：常驻通知开关，默认关。 */
    quickAddEnabled: Boolean = false,
    onToggleQuickAdd: (Boolean) -> Unit = {},
) {
    val scheme = NexioTheme.colorScheme
    // 与原版偏好页同款的液态玻璃下拉配色
    val dropdownColors = DropdownDefaults.dropdownColors(
        containerColor = Color.Transparent,
        selectedContainerColor = Color.Transparent,
    )
    LazyColumn(
        Modifier.fillMaxSize().qingdanDocScroll(scrollBehavior),
        contentPadding = qingdanDocPadding(hasSmallTitle = true),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ── 任务提醒 ──
        item {
            SmallTitle(text = "任务提醒")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "任务提醒",
                        summary = "到点弹通知（完成 / 稍后 / 忽略 / 专注）",
                        checked = reminderEnabled,
                        onCheckedChange = onToggleReminder,
                    )
                    if (reminderEnabled && !exactAlarmAllowed) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenExactAlarmSettings)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("精确闹钟未授权", fontSize = 16.sp, color = scheme.onSurface)
                                Text(
                                    "提醒可能延后，去系统设置里开启",
                                    fontSize = 13.sp,
                                    color = scheme.error,
                                )
                            }
                            Text("›", fontSize = 18.sp, color = scheme.onSurfaceVariantSummary)
                        }
                    }
                }
            }
        }

        // ── 快捷添加（0.4.7）──
        item {
            SmallTitle(text = "快捷添加")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "通知栏快捷添加",
                        summary = "常驻一条通知：点开直达新建任务，另带「语音添加」按钮",
                        checked = quickAddEnabled,
                        onCheckedChange = onToggleQuickAdd,
                    )
                    Text(
                        "另有一枚快捷设置磁贴：下拉打开快捷设置面板 → 点编辑（铅笔）→ 把「添加任务」磁贴拖进来，之后在面板里点一下就能新建任务（磁贴需手动添加，是系统规则）。",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
                    )
                }
            }
        }

        // ── 课程关联（0.6.0）──
        item {
            SmallTitle(text = "课程关联")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    OverlayDropdownMenu(
                        title = "关联单节课程时，截止默认为",
                        summary = if (QdSessionDueSettings.useSessionStart) {
                            "课程开始时间"
                        } else {
                            "不自动设置"
                        },
                        entry = DropdownEntry(
                            items = listOf(
                                DropdownItem(
                                    text = "课程开始时间",
                                    selected = QdSessionDueSettings.useSessionStart,
                                    onClick = {
                                        QdSessionDueSettings.applyMode(
                                            QdSessionDueSettings.MODE_START,
                                        )
                                    },
                                ),
                                DropdownItem(
                                    text = "不自动设置",
                                    selected = !QdSessionDueSettings.useSessionStart,
                                    onClick = {
                                        QdSessionDueSettings.applyMode(
                                            QdSessionDueSettings.MODE_NONE,
                                        )
                                    },
                                ),
                            ),
                        ),
                        collapseOnSelection = true,
                        liquidGlassBackdrop = liquidGlassBackdrop,
                        dropdownColors = dropdownColors,
                    )
                    Text(
                        "从课程详情页新建关联任务、或在编辑页关联到某一节课时，若还没手动设过日期时间，截止自动设为那节课的上课时间；已手动改过的不覆盖。整课关联（没有具体课节）不适用。",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                    )
                }
            }
        }

        // ── 任务滑动操作 ──
        item {
            SmallTitle(text = "任务滑动操作")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        "右滑动作（最多 ${QingdanSwipeSettings.MAX_RIGHT} 个）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp),
                    )
                    QingdanSwipeSettings.pool.forEach { (key, label) ->
                        CheckboxPreference(
                            title = label,
                            checked = key in QingdanSwipeSettings.rightActions,
                            onCheckedChange = { QingdanSwipeSettings.toggleRight(key) },
                            checkboxLocation = CheckboxLocation.End,
                        )
                    }
                    Text(
                        "左滑动作（最多 ${QingdanSwipeSettings.MAX_LEFT} 个）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp),
                    )
                    QingdanSwipeSettings.pool.forEach { (key, label) ->
                        CheckboxPreference(
                            title = label,
                            checked = key in QingdanSwipeSettings.leftActions,
                            onCheckedChange = { QingdanSwipeSettings.toggleLeft(key) },
                            checkboxLocation = CheckboxLocation.End,
                        )
                    }
                    Text(
                        "同一动作不能同时放在两侧，选到一侧会自动从另一侧移除；改完即时生效。",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                    )
                }
            }
        }

        // ── 底栏手势 ──
        item {
            SmallTitle(text = "底栏手势")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    QingdanBarGestureSettings.tabNames.forEachIndexed { tab, tabName ->
                        val current = QingdanBarGestureSettings.actions[tab]
                        OverlayDropdownMenu(
                            title = "「$tabName」页签上滑",
                            summary = QingdanBarGestureSettings.pool
                                .firstOrNull { it.first == current }?.second,
                            entry = DropdownEntry(
                                items = QingdanBarGestureSettings.pool.map { (key, label) ->
                                    DropdownItem(
                                        text = label,
                                        selected = key == current,
                                        onClick = { QingdanBarGestureSettings.apply(tab, key) },
                                    )
                                },
                            ),
                            collapseOnSelection = true,
                            liquidGlassBackdrop = liquidGlassBackdrop,
                            dropdownColors = dropdownColors,
                        )
                    }
                    Text(
                        "在底栏页签上快速上滑触发所选动作；点按切页、长按快捷菜单不受影响。「我的」圆钮暂不支持上滑。",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                    )
                }
            }
        }

        // ── 快捷菜单 ──
        item {
            SmallTitle(text = "快捷菜单")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "按住滑动选择",
                        summary = "长按页签呼出快捷菜单后手指不离屏，滑到目标胶囊松手即打开（滑出菜单松手取消）；关掉则呼出后点按选择。",
                        checked = QingdanMenuSettings.slideSelect,
                        onCheckedChange = { QingdanMenuSettings.apply(it) },
                    )
                    SwitchPreference(
                        title = "单击页签打开快捷菜单",
                        summary = "开启后，再点一次当前页签也会弹出快捷菜单（旧行为，玻璃材质下切页时偶有误弹）；关闭时只有长按能打开。",
                        checked = QingdanMenuSettings.tapOpenMenu,
                        onCheckedChange = { QingdanMenuSettings.applyTapOpen(it) },
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(2.dp))
            Text(
                "主题、材质、莫奈取色与触感反馈在原版「偏好设置」里调整（设置主页 → 应用偏好）。",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

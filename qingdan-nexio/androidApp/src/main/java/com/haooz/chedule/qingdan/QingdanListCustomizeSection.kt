package com.haooz.chedule.qingdan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference

/** 清单页个性化开关（IA：清单页个性化）。存 AppStorage；`revision` 供清单页订阅重组。 */
object QdListStyle {
    private const val NS = "qingdan_list_style"
    val revision = mutableStateOf(0)
    private fun store() = AppStorage.store(NS)

    fun bool(key: String, def: Boolean): Boolean = store().getBoolean(key, def)

    fun set(key: String, value: Boolean) {
        store().edit { putBoolean(key, value) }
        revision.value++
    }
}

/**
 * 注入到「外观设置 → 当前页设置（预览页=清单）」的分区。按 [tab]（0外观/1功能）渲染：
 * 外观=布局与视觉；功能=任务行字段与完成/隐藏。写法与设置页一致。
 */
@Composable
fun QingdanListCustomizeSection(tab: Int) {
    if (tab == 0) {
        // ── 外观：布局 / 视觉 ──
        var cardRounded by remember { mutableStateOf(QdListStyle.bool("cardRounded", true)) }
        var compact by remember { mutableStateOf(QdListStyle.bool("compact", false)) }
        var tagColor by remember { mutableStateOf(QdListStyle.bool("tagColor", true)) }
        var overdue by remember { mutableStateOf(QdListStyle.bool("overdueHighlight", true)) }
        var circleCheck by remember { mutableStateOf(QdListStyle.bool("circleCheck", true)) }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth()) {
                SmallTitle(text = "布局")
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                    Column(Modifier.fillMaxWidth()) {
                        SwitchPreference(title = "圆角卡片", checked = cardRounded, onCheckedChange = { cardRounded = it; QdListStyle.set("cardRounded", it) })
                        SwitchPreference(title = "紧凑行高", summary = "行更矮，一屏看更多", checked = compact, onCheckedChange = { compact = it; QdListStyle.set("compact", it) })
                    }
                }
            }
            Column(Modifier.fillMaxWidth()) {
                SmallTitle(text = "视觉")
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                    Column(Modifier.fillMaxWidth()) {
                        SwitchPreference(title = "标签彩色", checked = tagColor, onCheckedChange = { tagColor = it; QdListStyle.set("tagColor", it) })
                        SwitchPreference(title = "过期任务高亮", checked = overdue, onCheckedChange = { overdue = it; QdListStyle.set("overdueHighlight", it) })
                        SwitchPreference(title = "圆形勾选", summary = "勾选圈用圆形（关=方框）", checked = circleCheck, onCheckedChange = { circleCheck = it; QdListStyle.set("circleCheck", it) })
                    }
                }
            }
        }
    } else {
        // ── 功能：任务行字段 / 完成与隐藏 ──
        var showTags by remember { mutableStateOf(QdListStyle.bool("showTags", true)) }
        var showPriority by remember { mutableStateOf(QdListStyle.bool("showPriority", true)) }
        var showSubtask by remember { mutableStateOf(QdListStyle.bool("showSubtaskProgress", true)) }
        var showDue by remember { mutableStateOf(QdListStyle.bool("showDueDate", true)) }
        var collapseDone by remember { mutableStateOf(QdListStyle.bool("collapseDone", false)) }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth()) {
                SmallTitle(text = "任务行显示")
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                    Column(Modifier.fillMaxWidth()) {
                        SwitchPreference(title = "显示标签", checked = showTags, onCheckedChange = { showTags = it; QdListStyle.set("showTags", it) })
                        SwitchPreference(title = "显示优先级", checked = showPriority, onCheckedChange = { showPriority = it; QdListStyle.set("showPriority", it) })
                        SwitchPreference(title = "显示子任务进度", checked = showSubtask, onCheckedChange = { showSubtask = it; QdListStyle.set("showSubtaskProgress", it) })
                        SwitchPreference(title = "显示截止日期", checked = showDue, onCheckedChange = { showDue = it; QdListStyle.set("showDueDate", it) })
                    }
                }
            }
            Column(Modifier.fillMaxWidth()) {
                SmallTitle(text = "完成与隐藏")
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                    Column(Modifier.fillMaxWidth()) {
                        SwitchPreference(title = "已完成折叠", summary = "把已完成任务收进折叠区", checked = collapseDone, onCheckedChange = { collapseDone = it; QdListStyle.set("collapseDone", it) })
                    }
                }
            }
        }
    }
}

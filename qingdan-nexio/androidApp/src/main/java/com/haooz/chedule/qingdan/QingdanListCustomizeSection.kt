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

    // 默认值：显示标签/优先级/子任务进度/截止日期 都开；已完成折叠 关。
    fun showTags(): Boolean = store().getBoolean("showTags", true)
    fun showPriority(): Boolean = store().getBoolean("showPriority", true)
    fun showSubtaskProgress(): Boolean = store().getBoolean("showSubtaskProgress", true)
    fun showDueDate(): Boolean = store().getBoolean("showDueDate", true)
    fun collapseDone(): Boolean = store().getBoolean("collapseDone", false)

    fun set(key: String, value: Boolean) {
        store().edit { putBoolean(key, value) }
        revision.value++
    }
}

/**
 * 注入到「外观设置 → 当前页设置（预览页=清单）」的分区：清单页个性化。
 * 写法与设置页一致（SmallTitle 分组 + Card + SwitchPreference）。
 */
@Composable
fun QingdanListCustomizeSection() {
    var showTags by remember { mutableStateOf(QdListStyle.showTags()) }
    var showPriority by remember { mutableStateOf(QdListStyle.showPriority()) }
    var showSubtask by remember { mutableStateOf(QdListStyle.showSubtaskProgress()) }
    var showDue by remember { mutableStateOf(QdListStyle.showDueDate()) }
    var collapseDone by remember { mutableStateOf(QdListStyle.collapseDone()) }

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

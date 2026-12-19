package com.haooz.chedule.qingdan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.data.storage.AppStorage

/**
 * 清单页「分组 × 排序」与标签过滤逻辑设置（0.4.4 补完批）。
 * 全局一份，存 app_preferences；TasksPage 直接读这里的快照状态，
 * 「视图与筛选」面板里改完即时生效（Compose 状态驱动重组）。
 *
 * 口径：
 * - groupMode 默认 date = 0.4.3 以来的日期分桶行为；
 * - sortMode 默认 manual = 现行手动拖动序（pinned → sortOrder）；
 *   非 manual 时长按拖动自动停用（TasksPage 在拖动入口处门控，
 *   手势状态机零改动），切回 manual 即恢复；
 * - tagLogic 默认 or（任一命中，0.4.3 旧行为）；and = 同时满足。
 */
object QingdanViewSettings {
    const val GROUP_NONE = "none"
    const val GROUP_DATE = "date"
    const val GROUP_PRIORITY = "priority"
    const val GROUP_LIST = "list"
    const val GROUP_TAG = "tag"

    const val SORT_MANUAL = "manual"
    const val SORT_DUE = "due"
    const val SORT_PRIORITY = "priority"
    const val SORT_CREATED = "created"
    const val SORT_TITLE = "title"

    const val TAG_OR = "or"
    const val TAG_AND = "and"

    var groupMode by mutableStateOf(GROUP_DATE)
        private set
    var sortMode by mutableStateOf(SORT_MANUAL)
        private set
    var tagLogic by mutableStateOf(TAG_OR)
        private set

    private fun prefs() = AppStorage.store("app_preferences")

    fun load() {
        val store = prefs()
        groupMode = store.getString("qingdan_group_mode", GROUP_DATE) ?: GROUP_DATE
        sortMode = store.getString("qingdan_sort_mode", SORT_MANUAL) ?: SORT_MANUAL
        tagLogic = store.getString("qingdan_tag_logic", TAG_OR) ?: TAG_OR
        doneExpanded = store.getBoolean("qingdan_done_expanded", false)
    }

    fun updateGroupMode(value: String) {
        groupMode = value
        prefs().edit { putString("qingdan_group_mode", value) }
    }

    fun updateSortMode(value: String) {
        sortMode = value
        prefs().edit { putString("qingdan_sort_mode", value) }
    }

    fun updateTagLogic(value: String) {
        tagLogic = value
        prefs().edit { putString("qingdan_tag_logic", value) }
    }

    // ── 已完成区展开态（0.8.x 派活清单 §三）────────────────────────
    // 默认**收起**成一行「已完成 · 数量」+ 展开入口，点展开才渲染列表；
    // 展开状态**持久化**（下次进还是展开的）。

    /** 已完成区是否展开（默认 false = 收起）。 */
    var doneExpanded by mutableStateOf(false)
        private set

    fun loadDoneExpanded() {
        doneExpanded = prefs().getBoolean("qingdan_done_expanded", false)
    }

    fun toggleDoneExpanded() {
        doneExpanded = !doneExpanded
        prefs().edit { putBoolean("qingdan_done_expanded", doneExpanded) }
    }
}

package com.haooz.chedule.qingdan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.data.storage.AppStorage

/**
 * 底栏页签上滑动作自定义（0.4.1）：手机底栏三个页签各自配一个上滑动作。
 * 存 app_preferences（键 qingdan_bar_swipe_<页签下标>，动作键字符串），
 * 与 ui-shared 侧 QingdanBarGesturePrefs 同存储同键互通——手势触发时
 * ui-shared 现读现用，本对象只负责设置页的呈现状态与写入，改完即时生效。
 * 默认值：清单页签 = 新建任务（用户原话举的例子），今日 / 课表 = 无。
 * 「我的」圆钮本版不支持上滑（原因见 ui-shared QingdanBarGesture 文件头）。
 */
object QingdanBarGestureSettings {

    const val ACTION_NONE = "none"
    const val ACTION_NEW_TASK = "new_task"
    const val ACTION_SEARCH = "search"
    const val ACTION_FILTER = "filter"
    const val ACTION_FOCUS = "focus"
    const val ACTION_NEW_COURSE = "new_course"
    const val ACTION_CALENDAR = "calendar"

    /** 动作池（固定呈现顺序）：键 → 展示名。 */
    val pool: List<Pair<String, String>> = listOf(
        ACTION_NONE to "无",
        ACTION_NEW_TASK to "新建任务",
        ACTION_SEARCH to "打开搜索",
        ACTION_FILTER to "视图与筛选",
        ACTION_FOCUS to "开始专注",
        ACTION_NEW_COURSE to "新建课程",
        ACTION_CALENDAR to "打开月历",
    )

    /** 页签下标 → 展示名（与手机底栏页序一致：今日 / 清单 / 课表）。 */
    val tabNames: List<String> = listOf("今日", "清单", "课表")

    private const val PREFS_NAME = "app_preferences"

    private fun key(tab: Int): String = "qingdan_bar_swipe_$tab"

    fun defaultFor(tab: Int): String = if (tab == 1) ACTION_NEW_TASK else ACTION_NONE

    /** 三个页签当前配置的动作（下标 = 页签下标）。组合期可读，写入走 [apply]。 */
    var actions: List<String> by mutableStateOf(tabNames.indices.map { defaultFor(it) })
        private set

    fun load() {
        val store = AppStorage.store(PREFS_NAME)
        actions = tabNames.indices.map { tab ->
            val raw = store.getString(key(tab), defaultFor(tab))
            if (pool.any { it.first == raw }) raw else defaultFor(tab)
        }
    }

    /** 点选某页签的动作：单选，写入即落库，ui-shared 手势侧下次触发即按新值走。 */
    fun apply(tab: Int, action: String) {
        if (tab !in tabNames.indices || pool.none { it.first == action }) return
        actions = actions.toMutableList().also { it[tab] = action }
        AppStorage.store(PREFS_NAME).edit { putString(key(tab), action) }
    }
}

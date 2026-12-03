package com.haooz.chedule.qingdan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.data.storage.AppStorage

/**
 * 二级菜单（长按页签的胶囊簇）行为设置（0.2.3 新增）。
 *
 * 「按住滑动选择」默认开启：长按页签呼出胶囊簇后手指不离屏，继续滑动时
 * 指尖命中的胶囊高亮，松手即执行该项并关闭（划出簇外松手 = 取消）；
 * 关闭时保持点按行为（呼出后抬手，再点按目标胶囊）。
 * 存 app_preferences，启动时由 NexioApplication 调 [load]。
 */
object QingdanMenuSettings {

    private const val PREFS_NAME = "app_preferences"
    private const val KEY_SLIDE_SELECT = "qingdan_menu_slide_select"
    private const val KEY_TAP_OPEN = "qingdan_menu_tap_open"

    var slideSelect: Boolean by mutableStateOf(true)
        private set

    /**
     * 「单击页签打开快捷菜单」（0.5.0，默认关）：关时单击页签只切页、
     * 长按是唯一菜单触发；开时恢复旧行为（再点一次当前页签也开菜单）。
     * ui-shared 的 QingdanMenuPrefs.tapOpen 读同一键现读现用。
     */
    var tapOpenMenu: Boolean by mutableStateOf(false)
        private set

    fun load() {
        slideSelect = AppStorage.store(PREFS_NAME).getBoolean(KEY_SLIDE_SELECT, true)
        tapOpenMenu = AppStorage.store(PREFS_NAME).getBoolean(KEY_TAP_OPEN, false)
    }

    fun apply(value: Boolean) {
        slideSelect = value
        AppStorage.store(PREFS_NAME).edit { putBoolean(KEY_SLIDE_SELECT, value) }
    }

    fun applyTapOpen(value: Boolean) {
        tapOpenMenu = value
        AppStorage.store(PREFS_NAME).edit { putBoolean(KEY_TAP_OPEN, value) }
    }
}

package com.haooz.chedule.qingdan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.data.storage.AppStorage

/**
 * 任务页左右滑动作自定义：动作池 5 个，右滑最多 2 个、左滑最多 3 个，
 * 同一动作不同时出现在两侧（选中一侧时自动从另一侧移除）。
 * 存 app_preferences（逗号拼接的动作键列表），Compose 状态承载，改完当帧生效。
 * 默认保持滴答式映射：右 = 完成 + 置顶，左 = 设置日期 + 移动到清单 + 删除。
 */
object QingdanSwipeSettings {

    const val ACTION_DONE = "done"
    const val ACTION_PIN = "pin"
    const val ACTION_DATE = "date"
    const val ACTION_MOVE = "move"
    const val ACTION_DELETE = "delete"

    const val MAX_RIGHT = 2
    const val MAX_LEFT = 3

    private const val PREFS_NAME = "app_preferences"
    private const val KEY_RIGHT = "qingdan_swipe_right"
    private const val KEY_LEFT = "qingdan_swipe_left"

    /** 动作池（固定呈现顺序）：键 → 展示名。 */
    val pool: List<Pair<String, String>> = listOf(
        ACTION_DONE to "完成",
        ACTION_PIN to "置顶",
        ACTION_DATE to "设置日期",
        ACTION_MOVE to "移动到清单",
        ACTION_DELETE to "删除",
    )

    val defaultRight: List<String> = listOf(ACTION_DONE, ACTION_PIN)
    val defaultLeft: List<String> = listOf(ACTION_DATE, ACTION_MOVE, ACTION_DELETE)

    /** 右滑后左侧露出的动作（按动作池顺序）。组合期可读，写入走 [toggleRight]。 */
    var rightActions: List<String> by mutableStateOf(defaultRight)
        private set

    /** 左滑后右侧露出的动作（按动作池顺序）。组合期可读，写入走 [toggleLeft]。 */
    var leftActions: List<String> by mutableStateOf(defaultLeft)
        private set

    fun load() {
        val store = AppStorage.store(PREFS_NAME)
        var right = parse(store.getString(KEY_RIGHT, ""), defaultRight, MAX_RIGHT)
        var left = parse(store.getString(KEY_LEFT, ""), defaultLeft, MAX_LEFT)
        // 存量数据若有交叠（旧版本写入），以右侧优先、从左侧剔除，保证互斥不变量
        left = left.filter { it !in right }
        rightActions = right
        leftActions = left
    }

    /** 点选/取消右滑动作：加入时自动从左侧移除；超过上限不加入。 */
    fun toggleRight(action: String) {
        rightActions = if (action in rightActions) {
            rightActions - action
        } else {
            if (rightActions.size >= MAX_RIGHT) return
            leftActions = leftActions - action
            persistLeft()
            poolOrder(rightActions + action)
        }
        persistRight()
    }

    /** 点选/取消左滑动作：加入时自动从右侧移除；超过上限不加入。 */
    fun toggleLeft(action: String) {
        leftActions = if (action in leftActions) {
            leftActions - action
        } else {
            if (leftActions.size >= MAX_LEFT) return
            rightActions = rightActions - action
            persistRight()
            poolOrder(leftActions + action)
        }
        persistLeft()
    }

    private fun poolOrder(actions: List<String>): List<String> =
        pool.map { it.first }.filter { it in actions }

    private fun parse(raw: String, fallback: List<String>, max: Int): List<String> {
        if (raw.isBlank()) return fallback
        val valid = pool.map { it.first }
        val parsed = raw.split(",").map { it.trim() }.filter { it in valid }.distinct()
        return poolOrder(parsed).take(max)
    }

    private fun persistRight() {
        AppStorage.store(PREFS_NAME).edit { putString(KEY_RIGHT, rightActions.joinToString(",")) }
    }

    private fun persistLeft() {
        AppStorage.store(PREFS_NAME).edit { putString(KEY_LEFT, leftActions.joinToString(",")) }
    }
}

// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.activities.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.data.storage.AppStorage

/**
 * 今日页「课程卡自动收起」设置（0.8.x 派活清单 §四 首页新增需求）。
 *
 * - 当日无课程，或当日全部课程已结束满 N 分钟 → 当前课程卡与上午下午课程区自动收起；
 * - 收起后留一行小入口「今日课程已结束」，点按可临时展开查看（本次不再自动收起）；
 * - 次日有课自动恢复显示（收起态不跨页）；
 * - 设置里给开关可关闭此行为，延迟 10 / 20 / 30 分钟，默认 20。
 *
 * 纯判定在 core 的 [com.haooz.chedule.data.today.shouldCollapseTodayCourses]；
 * 本对象只承载**界面可观察的设置状态**与持久化。
 */
object TodayCourseCollapseSettings {
    private const val NS = "app_preferences"
    private const val K_ENABLED = "today_course_collapse_enabled"
    private const val K_DELAY = "today_course_collapse_delay_minutes"

    var enabled: Boolean by mutableStateOf(true)
        private set

    var delayMinutes: Int by mutableStateOf(20)
        private set

    val delayOptions: List<Int> = listOf(10, 20, 30)

    fun load() {
        val store = AppStorage.store(NS)
        enabled = runCatching { store.getBoolean(K_ENABLED, true) }.getOrDefault(true)
        val d = runCatching { store.getInt(K_DELAY, 20) }.getOrDefault(20)
        delayMinutes = if (d in delayOptions) d else 20
    }

    fun updateEnabled(value: Boolean) {
        enabled = value
        AppStorage.store(NS).edit { putBoolean(K_ENABLED, value) }
    }

    fun updateDelayMinutes(value: Int) {
        if (value !in delayOptions) return
        delayMinutes = value
        AppStorage.store(NS).edit { putInt(K_DELAY, value) }
    }
}

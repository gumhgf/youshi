// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus

import android.content.Context

/**
 * 旧版「另起炉灶」六步向导已废弃：初始化向导统一以 fork 自带 OOBE 骨架为准，
 * 本文件仅保留历史状态对象 [CampusSetupState]（其它代码仍引用其符号），
 * 不再提供任何 UI，也不会被任何路由调用。
 *
 * 新向导入口：
 * - 冷启动 / 全量重走：宿主 `CourseScheduleApp` 自带的隐私门禁（`PrivacyConsent` 版本号）；
 * - 设置页「重新运行初始化向导」：`AppRoute.CampusWizard` 渲染 OOBE 复跑（见 `AndroidOobeWizard`）。
 */
object CampusSetupState {

    /** 旧版本号，保留仅为兼容历史引用。 */
    const val SEEN_VERSION: Int = 78

    private const val PREFS_NAME = "campus_setup"
    private const val KEY_DONE = "done"
    private const val KEY_STEP = "step"
    private const val KEY_SEEN_VERSION = "seen_version"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isDue(context: Context): Boolean {
        val p = prefs(context)
        return !p.getBoolean(KEY_DONE, false) || p.getInt(KEY_SEEN_VERSION, 0) < SEEN_VERSION
    }

    fun markSeen(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_DONE, true)
            .putInt(KEY_SEEN_VERSION, SEEN_VERSION)
            .apply()
    }

    fun reset(context: Context) {
        prefs(context).edit()
            .remove(KEY_DONE)
            .remove(KEY_STEP)
            .apply()
    }

    fun isDone(context: Context): Boolean = prefs(context).getBoolean(KEY_DONE, false)
}

// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import com.haooz.chedule.data.storage.AppStorage

/**
 * 快递模块本地偏好（走现有设置体系，**不新建独立 SharedPreferences 文件**）。
 *
 * 与电费的 [com.haooz.chedule.ui.components.PowerCardPrefs] 同一口径：命名空间复用
 * `app_preferences`，这样它天然进现有备份白名单（这些是开关，不是敏感数据）。
 *
 * 注：平台凭据**不在这里**——它们只经 Keystore 加密后存独立 prefs，退出即删。
 */
object ExpressPrefs {
    private const val PREFS = "app_preferences"
    private const val KEY_SMS_ENABLED = "express_sms_enabled"
    private const val KEY_SMS_DAYS = "express_sms_days"
    private const val KEY_EXPIRE_ENABLED = "express_expire_enabled"
    private const val KEY_REMIND_ENABLED = "express_remind_enabled"

    private fun prefs() = AppStorage.store(PREFS)

    /** 从短信读取取件码：**默认关**，打开时才申请权限。 */
    fun smsEnabled(): Boolean = prefs().getBoolean(KEY_SMS_ENABLED, false)

    fun setSmsEnabled(on: Boolean) {
        prefs().edit { putBoolean(KEY_SMS_ENABLED, on) }
    }

    /** 扫描范围（天）：1 / 3 / 7，默认 3。 */
    fun smsDays(): Int = prefs().getInt(KEY_SMS_DAYS, 3).let { if (it in listOf(1, 3, 7)) it else 3 }

    fun setSmsDays(days: Int) {
        prefs().edit { putInt(KEY_SMS_DAYS, days) }
    }

    /** 超期自动移出待取（14 天口径写死，不做天数配置）：默认开。 */
    fun expireEnabled(): Boolean = prefs().getBoolean(KEY_EXPIRE_ENABLED, true)

    fun setExpireEnabled(on: Boolean) {
        prefs().edit { putBoolean(KEY_EXPIRE_ENABLED, on) }
    }

    /** 取件码提醒（巡检 Worker）：默认关。 */
    fun remindEnabled(): Boolean = prefs().getBoolean(KEY_REMIND_ENABLED, false)

    fun setRemindEnabled(on: Boolean) {
        prefs().edit { putBoolean(KEY_REMIND_ENABLED, on) }
    }
}
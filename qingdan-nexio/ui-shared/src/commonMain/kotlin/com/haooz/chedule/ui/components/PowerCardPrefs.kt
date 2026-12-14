// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.components

import com.haooz.chedule.data.storage.AppStorage

/**
 * 电费卡显示偏好 + 余额缓存（0.7.3）。放在 common，供校园页与设置页共用同一份数据。
 *
 * - 卡组显示四档：都显示 / 只宿舍 / 只空调 / 都不进卡组（只留瓷砖入口），即时生效；
 * - 缓存：两个电费页刷新成功写一条「值 + 时间」，校园页卡片先显缓存并标更新时间；
 *   缓存时长四档（1/5/15/30 分钟，默认 5）；手动刷新永远绕缓存；刷新失败不覆盖旧值。
 */
object PowerCardPrefs {
    const val MODE_BOTH = "both"
    const val MODE_DORM = "dorm"
    const val MODE_AC = "ac"
    const val MODE_NONE = "none"

    private const val PREFS = "power_card_prefs"
    private const val KEY_MODE = "card_mode"
    private const val KEY_TTL = "cache_minutes"
    private const val KEY_CHART = "hero_chart"
    private const val KEY_SOURCE = "hero_chart_source"

    private fun prefs() = AppStorage.store(PREFS)

    fun mode(): String = prefs().getString(KEY_MODE, MODE_BOTH).orEmpty().ifBlank { MODE_BOTH }

    fun setMode(mode: String) {
        prefs().edit { putString(KEY_MODE, mode) }
    }

    fun ttlMinutes(): Int = prefs().getInt(KEY_TTL, 5).let { if (it in listOf(1, 5, 15, 30)) it else 5 }

    fun setTtlMinutes(minutes: Int) {
        prefs().edit { putInt(KEY_TTL, minutes) }
    }

    /** 英雄卡迷你图：none / smooth / line / bar（默认平滑曲线）。 */
    fun heroChart(): String = prefs().getString(KEY_CHART, "smooth").orEmpty().ifBlank { "smooth" }

    fun setHeroChart(v: String) { prefs().edit { putString(KEY_CHART, v) } }

    fun heroChartLabel(v: String): String = when (v) {
        "none" -> "不显示"
        "line" -> "折线"
        "bar" -> "柱状"
        else -> "平滑曲线"
    }

    /** 迷你图数据源：usage=每日用电量（默认，接口历史）；balance=每次刷新的余额采样。 */
    fun heroSource(): String = prefs().getString(KEY_SOURCE, "usage").orEmpty().ifBlank { "usage" }

    fun setHeroSource(v: String) { prefs().edit { putString(KEY_SOURCE, v) } }

    fun heroSourceLabel(v: String): String = when (v) {
        "balance" -> "余额采样"
        else -> "每日用电量"
    }

    fun modeLabel(mode: String): String = when (mode) {
        MODE_DORM -> "只显示宿舍电费"
        MODE_AC -> "只显示空调电费"
        MODE_NONE -> "隐藏概览（保留服务入口）"
        else -> "都显示"
    }
}

/** 一条余额/电量的本地缓存。 */
data class CachedPower(val value: Double?, val atMillis: Long)

object PowerCache {
    private const val PREFS = "power_cache"
    private const val K_DORM_VALUE = "dorm_value"
    private const val K_DORM_AT = "dorm_at"
    private const val K_AC_VALUE = "ac_value"
    private const val K_AC_AT = "ac_at"

    private fun prefs() = AppStorage.store(PREFS)

    fun readDorm(): CachedPower? = read(K_DORM_VALUE, K_DORM_AT)

    fun writeDorm(yuan: Double?) = write(K_DORM_VALUE, K_DORM_AT, yuan)

    fun readAc(): CachedPower? = read(K_AC_VALUE, K_AC_AT)

    fun writeAc(kwh: Double?) = write(K_AC_VALUE, K_AC_AT, kwh)

    fun clearDorm() {
        prefs().edit { remove(K_DORM_VALUE); remove(K_DORM_AT); remove(K_DORM_SERIES) }
    }

    fun clearAc() {
        prefs().edit { remove(K_AC_VALUE); remove(K_AC_AT); remove(K_AC_SERIES); remove(K_AC_SERIES_AT) }
    }

    private fun read(valueKey: String, atKey: String): CachedPower? {
        val p = prefs()
        val at = p.getLong(atKey, 0L)
        if (at <= 0L) return null
        val v = p.getFloat(valueKey, 0f).toDouble()
        return CachedPower(v, at)
    }

    private const val K_AC_SERIES = "ac_series"
    private const val K_AC_SERIES_AT = "ac_series_at"

    private const val K_DORM_SERIES = "dorm_series"

    /** 宿舍「最近若干天每日用电」序列（来自 /electricdetail 日明细，真实数据）。 */
    fun readDormSeries(): List<Float> {
        val raw = prefs().getString(K_DORM_SERIES, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.toFloatOrNull() }
    }

    fun writeDormSeries(values: List<Float>) {
        if (values.size < 2) return
        prefs().edit { putString(K_DORM_SERIES, values.joinToString(",")) }
    }

    /** 空调「最近若干天每日用电」序列（来自 /devices/daily/consume/history，真实数据）。 */
    fun readAcSeries(): List<Float> {
        val raw = prefs().getString(K_AC_SERIES, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.toFloatOrNull() }
    }

    fun writeAcSeries(values: List<Float>) {
        if (values.size < 2) return
        prefs().edit {
            putString(K_AC_SERIES, values.joinToString(","))
            putLong(K_AC_SERIES_AT, System.currentTimeMillis())
        }
    }

    fun acSeriesAt(): Long = prefs().getLong(K_AC_SERIES_AT, 0L)

    /** 缓存是否仍在有效期内（按分钟档位）。 */
    fun isFresh(atMillis: Long, ttlMinutes: Int): Boolean {
        val now = System.currentTimeMillis()
        return atMillis > 0 && now >= atMillis && now - atMillis < ttlMinutes * 60_000L
    }

    /** 缓存时间展示（MM-dd HH:mm）。 */
    fun formatTime(atMillis: Long): String =
        java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date(atMillis))

    private fun write(valueKey: String, atKey: String, value: Double?) {
        if (value == null) return
        prefs().edit {
            putFloat(valueKey, value.toFloat())
            putLong(atKey, System.currentTimeMillis())
        }
    }
}

/** 电费相关数字格式化（唯一实现，0.7.3 合并宿舍/校园两处的重复）。 */
object PowerFormat {
    /** 两位小数（金额）。 */
    fun money(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)

    /** 一位小数（电量/阈值）。 */
    fun one(v: Float): String = String.format(java.util.Locale.US, "%.1f", v)
}

// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.widget

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import com.haooz.chedule.data.util.CourseTimeSpan

/**
 * 三个课程小组件（标准 / 今日明日 / Pad）共用的纯计算与绘制工具。
 *
 * 这些函数原先在三个 Provider 里各抄一份、逐字节相同；合并到这里**只做搬移，不改实现**，
 * 保证表情、行数、配色完全一致。
 */
internal object WidgetShared {

    /**
     * 距离下课还有多少分钟；不在上课区间返回 null。
     * 跨午夜课按下课 +1440 算，否则 23:30 的「50 分钟后下课」会算成负数。
     */
    fun remainingMinutes(startTime: String, endTime: String, currentMinutes: Int): Int? {
        val startParts = startTime.split(":")
        val endParts = endTime.split(":")
        if (startParts.size != 2 || endParts.size != 2) return null
        val startMinutes = (startParts[0].toIntOrNull() ?: 0) * 60 + (startParts[1].toIntOrNull() ?: 0)
        val endMinutes = (endParts[0].toIntOrNull() ?: 0) * 60 + (endParts[1].toIntOrNull() ?: 0)
        return if (CourseTimeSpan.isActiveAt(startMinutes, endMinutes, currentMinutes)) {
            CourseTimeSpan.endOffsetMinutes(startMinutes, endMinutes) - currentMinutes
        } else null
    }

    /** 小组件当前行数（来自 AppWidgetOptions）。 */
    fun rowCount(options: Bundle): Int {
        val heightDp = options.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        return when {
            heightDp <= 0 -> 3
            heightDp < 150 -> 1
            heightDp < 220 -> 2
            heightDp < 290 -> 3
            else -> 4
        }
    }
}

// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import com.haooz.chedule.R
import com.haooz.chedule.data.repo.CourseRepository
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

    /**
     * 按「尺寸档位」给小组件根容器打上/下内边距（返回 (top,bottom) 备用）。
     * 0=标准(0/0), 1=4×6(12/14), 2=4×7(8/10), 3=4×6无字(21/5), 4=4×7无字(17/2)。
     * 三个 Provider 逐字节相同，只搬移不改动。
     */
    fun applyWidgetMode(
        views: RemoteViews,
        context: Context,
        repository: CourseRepository
    ): Pair<Float, Float> {
        // 0=标准(0/0), 1=4×6(12/14), 2=4×7(8/10), 3=4×6无字(21/5), 4=4×7无字(17/2)
        val (top, bottom) = when (repository.getWidgetPaddingMode()) {
            1 -> 12f to 14f
            2 -> 8f to 10f
            3 -> 21f to 5f
            4 -> 17f to 2f
            else -> 0f to 0f
        }
        views.setViewPadding(
            R.id.widget_standard_root,
            0,
            WidgetTextSizes.dpToPx(context, top).toInt(),
            0,
            WidgetTextSizes.dpToPx(context, bottom).toInt()
        )
        return top to bottom
    }

    /**
     * 色条位图：整张图就是一条胶囊，四角留透明。
     *
     * 以前是「整张填不透明卡片底色，再在上面画胶囊」—— 卡片底色现在是半透明的，
     * 那四个角的纯色就会从胶囊边上戳出来，看着像方尖。
     */
    fun createColorBarBitmap(context: Context, color: Int): Bitmap {
        val density = WidgetTextSizes.deviceDensity(context)
        val width = (4 * density).toInt().coerceAtLeast(1)
        val height = (28 * density).toInt().coerceAtLeast(1)
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
        }
        // 端头半径取半宽 = 正好一个胶囊
        val radius = width / 2f
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
        return bitmap
    }
}

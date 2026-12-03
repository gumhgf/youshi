/**
 * 任务行 RemoteViews 的共用构建（0.3.5）：单独清单插件与聚合插件的任务行同款。
 *
 * 一行两个点击区（集合小部件的 fill-in 机制）：
 * - 圆圈 [R.id.widget_qd_item_circle]：fill-in 标记 circle → 接收器直接勾选完成；
 * - 行身 [R.id.widget_qd_item_root]：fill-in 标记 row → 打开 App 到 [targetTab] 页签，
 *   [rowFilter] 非空时一并直达该过滤（FILTER_ALL 表示全部任务）。
 */
package com.haooz.chedule.qingdan.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.haooz.chedule.R
import java.time.LocalDate

fun buildQingdanTaskRow(
    context: Context,
    task: QdWidgetTask,
    today: LocalDate,
    showListName: Boolean,
    rowFilter: String?,
    targetTab: Int,
): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_qingdan_task_item)
    views.setImageViewBitmap(
        R.id.widget_qd_item_circle,
        QingdanWidgets.circleBitmap(context, task.listColor),
    )
    views.setTextViewText(R.id.widget_qd_item_title, task.title)

    val due = QingdanWidgets.dueLabel(task, today)
    val parts = buildList {
        if (showListName && task.listName.isNotEmpty()) add(task.listName)
        if (task.pinned) add("置顶")
        due?.let { add(it) }
        QingdanWidgets.priorityLabel(task.priority)?.let { add(it) }
    }
    if (parts.isEmpty()) {
        views.setViewVisibility(R.id.widget_qd_item_sub, View.GONE)
    } else {
        views.setViewVisibility(R.id.widget_qd_item_sub, View.VISIBLE)
        views.setTextViewText(R.id.widget_qd_item_sub, parts.joinToString(" · "))
        val subColor = if (QingdanWidgets.isOverdue(task, today)) {
            ContextCompat.getColor(context, R.color.qingdan_widget_overdue)
        } else {
            ContextCompat.getColor(context, R.color.widget_time_end_color)
        }
        views.setTextColor(R.id.widget_qd_item_sub, subColor)
    }

    val circleFillIn = Intent().apply {
        putExtra(QingdanWidgets.EXTRA_CLICK_TARGET, QingdanWidgets.TARGET_CIRCLE)
        putExtra(QingdanWidgets.EXTRA_TASK_ID, task.id)
    }
    views.setOnClickFillInIntent(R.id.widget_qd_item_circle, circleFillIn)

    val rowFillIn = Intent().apply {
        putExtra(QingdanWidgets.EXTRA_CLICK_TARGET, QingdanWidgets.TARGET_ROW)
        putExtra(QingdanWidgets.EXTRA_TASK_ID, task.id)
        putExtra(QingdanWidgets.EXTRA_TARGET_TAB, targetTab)
        if (rowFilter != null) {
            putExtra(QingdanWidgets.EXTRA_LIST_FILTER, rowFilter)
        }
    }
    views.setOnClickFillInIntent(R.id.widget_qd_item_root, rowFillIn)
    return views
}

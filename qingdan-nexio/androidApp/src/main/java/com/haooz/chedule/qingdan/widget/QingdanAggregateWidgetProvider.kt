/**
 * 今日聚合桌面小部件（0.3.5）：今日课程 + 今日任务同屏，无需配置。
 *
 * 根视图只拼标题行（日期/周次）与列表绑定，两段内容由
 * [QingdanAggregateWidgetService] 按「今天」实时拼。跨天正确性靠三层：
 * updatePeriodMillis 30 分钟兜底、日期/时间/时区变更广播即时重拉、
 * 数据本身每次 onDataSetChanged 都按 LocalDate.now() 现算。
 */
package com.haooz.chedule.qingdan.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.haooz.chedule.R
import com.haooz.chedule.ui.activities.MainActivity
import java.time.LocalDate

class QingdanAggregateWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in DAY_CHANGE_ACTIONS) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, QingdanAggregateWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) {
                manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_qd_agg_list_view)
                onUpdate(context, manager, ids)
            }
        }
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
    ) {
        val today = LocalDate.now()
        val weekday = listOf("一", "二", "三", "四", "五", "六", "日")[(today.dayOfWeek.value - 1)]
        val dateText = buildString {
            append("${today.monthValue}月${today.dayOfMonth}日 · 周$weekday")
            QingdanWidgetData.currentWeekText(context)?.let { append(" · $it") }
        }

        val views = RemoteViews(context.packageName, R.layout.widget_qingdan_aggregate)
        views.setTextViewText(R.id.widget_qd_agg_date, dateText)
        views.setRemoteAdapter(
            R.id.widget_qd_agg_list_view,
            Intent(context, QingdanAggregateWidgetService::class.java).apply {
                data = android.net.Uri.parse("qingdan://aggregate-widget/$appWidgetId")
            },
        )
        views.setPendingIntentTemplate(
            R.id.widget_qd_agg_list_view,
            QingdanWidgets.itemClickTemplate(context),
        )
        views.setOnClickPendingIntent(
            R.id.widget_qd_agg_header,
            headerLaunchPending(context, appWidgetId),
        )
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    /** 标题区点击 = 打开 App 今日页。 */
    private fun headerLaunchPending(context: Context, appWidgetId: Int): PendingIntent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, MainActivity::class.java)
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        launch.putExtra(MainActivity.EXTRA_MAIN_TAB, 0)
        return PendingIntent.getActivity(
            context, appWidgetId, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private val DAY_CHANGE_ACTIONS = setOf(
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}

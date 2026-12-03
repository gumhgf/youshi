/**
 * 单独清单桌面小部件（0.3.5）。
 *
 * 显示配置里选定的一个清单（或全部任务）的未完成任务。根视图（标题/计数/
 * 列表绑定/点击模板）在这里拼，行内容由 [QingdanListWidgetService] 提供。
 * 标题区点击 = 打开 App 清单页并直达该过滤（与行身同一条直达链）。
 * 日期变更广播也接（任务副行有「今天/明天/已过期」，跨天要重算）。
 */
package com.haooz.chedule.qingdan.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.haooz.chedule.R
import com.haooz.chedule.ui.activities.MainActivity

class QingdanListWidgetProvider : AppWidgetProvider() {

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
                android.content.ComponentName(context, QingdanListWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) {
                manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_qd_list_view)
                onUpdate(context, manager, ids)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        QingdanWidgets.clearConfig(context, appWidgetIds)
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
    ) {
        // 配置的清单可能已被删除：回落全部任务（标题与数据一致，不显示空壳）。
        var listId = QingdanWidgets.configuredListId(context, appWidgetId)
        val lists = QingdanWidgetData.lists(context)
        if (listId != null && lists.none { it.id == listId }) listId = null
        val listName = listId?.let { id -> lists.firstOrNull { it.id == id }?.name } ?: "全部任务"
        val openCount = QingdanWidgetData.openCount(context, listId)

        val views = RemoteViews(context.packageName, R.layout.widget_qingdan_list)
        views.setTextViewText(R.id.widget_qd_title, listName)
        views.setTextViewText(R.id.widget_qd_count, if (openCount > 0) "$openCount 件待办" else "")
        views.setRemoteAdapter(
            R.id.widget_qd_list_view,
            qingdanListServiceIntent(context, appWidgetId, listId),
        )
        views.setEmptyView(R.id.widget_qd_list_view, R.id.widget_qd_empty)
        views.setPendingIntentTemplate(
            R.id.widget_qd_list_view,
            QingdanWidgets.itemClickTemplate(context),
        )
        views.setOnClickPendingIntent(
            R.id.widget_qd_header,
            headerLaunchPending(context, appWidgetId, listId),
        )
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    /** 标题区直达：清单页 + 该插件的过滤（与行身点击同一口径）。 */
    private fun headerLaunchPending(context: Context, appWidgetId: Int, listId: String?): PendingIntent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, MainActivity::class.java)
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        launch.putExtra(MainActivity.EXTRA_MAIN_TAB, 1)
        launch.putExtra(
            QingdanWidgets.EXTRA_QINGDAN_FILTER,
            listId ?: QingdanWidgets.FILTER_ALL,
        )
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

        /** 配置页选完清单后立即首刷该实例。 */
        fun updateOne(context: Context, appWidgetId: Int) {
            QingdanListWidgetProvider().updateWidget(
                context, AppWidgetManager.getInstance(context), appWidgetId,
            )
        }
    }
}

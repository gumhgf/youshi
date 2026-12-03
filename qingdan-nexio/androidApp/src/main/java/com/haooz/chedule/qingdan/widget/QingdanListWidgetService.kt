/**
 * 单独清单小部件的集合服务（0.3.5）。
 *
 * 每个插件实例一条独立绑定：Provider 在 setRemoteAdapter 的 Intent 里带上
 * appWidgetId（data Uri 也按实例区分，否则多实例会共用同一个工厂），
 * 工厂据此读配置里该实例选定的清单，onDataSetChanged 时直查数据层重拉。
 */
package com.haooz.chedule.qingdan.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import java.time.LocalDate

class QingdanListWidgetService : RemoteViewsService() {

    companion object {
        /** 工厂入参：该实例要显示的清单 id（FILTER_ALL = 全部任务）。 */
        const val EXTRA_WIDGET_LIST_ID = "qd_widget_service_list_id"
    }

    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val raw = intent.getStringExtra(EXTRA_WIDGET_LIST_ID)
        val listId = raw?.takeIf { it != QingdanWidgets.FILTER_ALL }
        return QingdanListWidgetFactory(applicationContext, listId)
    }
}

private class QingdanListWidgetFactory(
    private val context: Context,
    private val listId: String?,
) : RemoteViewsService.RemoteViewsFactory {

    private var tasks: List<QdWidgetTask> = emptyList()

    override fun onCreate() {}

    override fun onDataSetChanged() {
        // Binder 线程：直查 SQLDelight（见 QingdanWidgetData 的线程说明）。
        tasks = QingdanWidgetData.tasksForList(context, listId)
    }

    override fun onDestroy() {
        tasks = emptyList()
    }

    override fun getCount(): Int = tasks.size

    override fun getViewAt(position: Int): RemoteViews {
        val task = tasks[position]
        return buildQingdanTaskRow(
            context = context,
            task = task,
            today = LocalDate.now(),
            // 全部任务模式下副行带清单名；单清单模式下清单名已在标题里，不重复。
            showListName = listId == null,
            // 行身点击直达这个插件显示的过滤（全部任务 → FILTER_ALL → 清空过滤）。
            rowFilter = listId ?: QingdanWidgets.FILTER_ALL,
            targetTab = 1,
        )
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = position.toLong()

    override fun hasStableIds(): Boolean = false
}

/** Provider 侧拼服务 Intent：data Uri 按实例唯一，保证每个实例一个工厂。 */
fun qingdanListServiceIntent(context: Context, appWidgetId: Int, listId: String?): Intent =
    Intent(context, QingdanListWidgetService::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        putExtra(
            QingdanListWidgetService.EXTRA_WIDGET_LIST_ID,
            listId ?: QingdanWidgets.FILTER_ALL,
        )
        data = android.net.Uri.parse("qingdan://list-widget/$appWidgetId")
    }

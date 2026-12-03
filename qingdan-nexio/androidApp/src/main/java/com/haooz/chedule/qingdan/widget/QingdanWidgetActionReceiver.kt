/**
 * 清单小部件的列表行点击接收器（0.3.5）。
 *
 * 集合小部件只有一条模板 PendingIntent，圆圈与行身靠 fill-in 载荷区分：
 * - 圆圈：直查数据层把任务勾成已完成（只写 done 两列），随后刷新两个插件；
 *   任务在插件上消失即反馈，不打开 App。
 * - 行身：打开 App 并直达目标页签；带过滤载荷时一并写入
 *   [QingdanWidgets.EXTRA_QINGDAN_FILTER]，由 MainActivity 落到
 *   QingdanMenuBridge.currentFilter（定位到该清单）。
 *
 * 接收器 exported=false：模板 PendingIntent 以本应用身份发送，外部发不进来。
 */
package com.haooz.chedule.qingdan.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.haooz.chedule.ui.activities.MainActivity

class QingdanWidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != QingdanWidgets.ACTION_ITEM_CLICK) return
        val taskId = intent.getStringExtra(QingdanWidgets.EXTRA_TASK_ID) ?: return
        when (intent.getStringExtra(QingdanWidgets.EXTRA_CLICK_TARGET)) {
            QingdanWidgets.TARGET_CIRCLE -> {
                // 插件上只显示未完成任务，圆圈点击恒为「标记完成」。
                QingdanWidgetData.setTaskDone(context, taskId, done = true)
                QingdanWidgets.refreshAll(context)
            }
            QingdanWidgets.TARGET_ROW -> openApp(context, intent)
        }
    }

    private fun openApp(context: Context, source: Intent) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, MainActivity::class.java)
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tab = source.getIntExtra(QingdanWidgets.EXTRA_TARGET_TAB, 1)
        launch.putExtra(MainActivity.EXTRA_MAIN_TAB, tab)
        if (source.hasExtra(QingdanWidgets.EXTRA_LIST_FILTER)) {
            var filter = source.getStringExtra(QingdanWidgets.EXTRA_LIST_FILTER)
            // 配置的清单已被删掉时别把 App 带进不存在的过滤：回落全部任务。
            if (filter != null && filter != QingdanWidgets.FILTER_ALL &&
                QingdanWidgetData.lists(context).none { it.id == filter }
            ) {
                filter = QingdanWidgets.FILTER_ALL
            }
            launch.putExtra(QingdanWidgets.EXTRA_QINGDAN_FILTER, filter ?: QingdanWidgets.FILTER_ALL)
        }
        context.startActivity(launch)
    }
}

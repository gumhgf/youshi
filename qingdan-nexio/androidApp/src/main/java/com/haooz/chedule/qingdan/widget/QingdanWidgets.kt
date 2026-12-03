/**
 * 清单桌面小部件的共用接线（0.3.5）：配置存储、刷新广播、行渲染助手。
 *
 * 两个新插件（单独清单 / 今日聚合）共用一套机制：
 * - 配置（插件一选哪个清单）存独立 SharedPreferences，按 appWidgetId 分键；
 * - 列表行点击走「模板 PendingIntent + 每行 fill-in」的标准集合小部件机制，
 *   模板指向 [QingdanWidgetActionReceiver]：圆圈 = 直接勾选完成，
 *   行身 = 打开 App 并直达对应页签/过滤；
 * - 刷新统一走 [refreshAll]：先 notifyAppWidgetViewDataChanged 让工厂重查，
 *   再发 APPWIDGET_UPDATE 让 Provider 重建根视图（标题/计数/日期）。
 */
package com.haooz.chedule.qingdan.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import com.haooz.chedule.R
import java.time.LocalDate

object QingdanWidgets {

    /** 配置存储文件名（本插件专用，不走 AppStorage 迁移体系）。 */
    const val PREFS_NAME = "qingdan_widget_prefs"

    /** 配置值：显示全部任务（区别于某个清单 id）。 */
    const val FILTER_ALL = "__all__"

    /** 列表行点击广播（模板 PendingIntent 的目标动作）。 */
    const val ACTION_ITEM_CLICK = "com.yier.qingdan.nexio.action.QD_WIDGET_ITEM_CLICK"

    /** fill-in 载荷：点击部位（circle 圆圈 / row 行身）。 */
    const val EXTRA_CLICK_TARGET = "qd_widget_click_target"
    const val TARGET_CIRCLE = "circle"
    const val TARGET_ROW = "row"

    /** fill-in 载荷：任务 id（行身/圆圈都有）。 */
    const val EXTRA_TASK_ID = "qd_widget_task_id"

    /** fill-in 载荷：行身点击后要落的清单过滤（清单 id / FILTER_ALL；缺省 = 不改过滤）。 */
    const val EXTRA_LIST_FILTER = "qd_widget_list_filter"

    /** fill-in 载荷：行身点击后要落的页签（MainActivity.EXTRA_MAIN_TAB 口径）。 */
    const val EXTRA_TARGET_TAB = "qd_widget_target_tab"

    /**
     * MainActivity 消费的过滤直达 extra：值 = 清单 id 或 [FILTER_ALL]（→ 清空过滤），
     * 缺省 = 不动当前过滤。与 EXTRA_MAIN_TAB 一起在 onCreate/onNewIntent 里处理。
     */
    const val EXTRA_QINGDAN_FILTER = "com.yier.qingdan.nexio.extra.QINGDAN_FILTER"

    // ── 配置（插件一：每个实例显示哪个清单）──────────────────

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 读某实例配置的清单 id；FILTER_ALL / 未配置过都返回 null（= 全部任务）。 */
    fun configuredListId(context: Context, appWidgetId: Int): String? {
        val raw = prefs(context).getString("list_$appWidgetId", null)
        return raw?.takeIf { it != FILTER_ALL }
    }

    /** 配置页写入：listId = null 表示全部任务。 */
    fun saveConfiguredListId(context: Context, appWidgetId: Int, listId: String?) {
        prefs(context).edit()
            .putString("list_$appWidgetId", listId ?: FILTER_ALL)
            .apply()
    }

    fun clearConfig(context: Context, appWidgetIds: IntArray) {
        val editor = prefs(context).edit()
        appWidgetIds.forEach { editor.remove("list_$it") }
        editor.apply()
    }

    // ── 刷新 ────────────────────────────────────────────────

    /**
     * 刷新两个清单插件的全部实例（数据变更后的统一入口）：
     * 工厂数据经 notifyAppWidgetViewDataChanged 失效重查，
     * 根视图经显式 APPWIDGET_UPDATE 广播让 Provider 重建。
     * 没有放置实例时直接跳过，不做无用功。
     */
    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        refreshProvider(context, manager, QingdanListWidgetProvider::class.java, R.id.widget_qd_list_view)
        refreshProvider(context, manager, QingdanAggregateWidgetProvider::class.java, R.id.widget_qd_agg_list_view)
    }

    private fun refreshProvider(
        context: Context,
        manager: AppWidgetManager,
        providerClass: Class<*>,
        listViewId: Int,
    ) {
        val ids = manager.getAppWidgetIds(ComponentName(context, providerClass))
        if (ids.isEmpty()) return
        manager.notifyAppWidgetViewDataChanged(ids, listViewId)
        val intent = Intent(context, providerClass).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        }
        context.sendBroadcast(intent)
    }

    // ── 点击模板 ────────────────────────────────────────────

    /**
     * 集合行点击的模板 PendingIntent（两个插件共用一个）：
     * 指向 [QingdanWidgetActionReceiver]，每行的 fill-in 往里并入载荷。
     * 必须 FLAG_MUTABLE——fill-in 的 extras 靠可变模板才能在发送时并入，
     * IMMUTABLE 会把行载荷整个丢掉（圆圈勾选会失效）。
     */
    fun itemClickTemplate(context: Context): PendingIntent {
        val intent = Intent(context, QingdanWidgetActionReceiver::class.java).apply {
            action = ACTION_ITEM_CLICK
        }
        return PendingIntent.getBroadcast(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }

    // ── 行渲染助手 ──────────────────────────────────────────

    /** 截止文案：已过期（红字由调用方上色）/ 今天 / 明天 / M月d日，带时间时拼 HH:mm。 */
    fun dueLabel(task: QdWidgetTask, today: LocalDate): String? {
        val due = task.dueDate ?: return null
        val time = task.dueTimeMinutes?.let { " %02d:%02d".format(it / 60, it % 60) } ?: ""
        return when {
            due.isBefore(today) -> "已过期 · ${due.monthValue}月${due.dayOfMonth}日$time"
            due == today -> "今天$time"
            due == today.plusDays(1) -> "明天$time"
            due.year == today.year -> "${due.monthValue}月${due.dayOfMonth}日$time"
            else -> "${due.year}年${due.monthValue}月${due.dayOfMonth}日$time"
        }
    }

    fun isOverdue(task: QdWidgetTask, today: LocalDate): Boolean =
        task.dueDate?.isBefore(today) == true

    /** 优先级文案（0 无 / 1 低 / 2 中 / 3 高），无优先级返回 null。 */
    fun priorityLabel(priority: Int): String? = when (priority) {
        1 -> "低优先级"
        2 -> "中优先级"
        3 -> "高优先级"
        else -> null
    }

    /**
     * 未完成圆圈位图：清单色的描边圆环 + 同色浅填充（与原版课表插件
     * createCircleBitmap 同款做法——整图就是圆，四角透明，不留方尖）。
     * 按颜色缓存，避免工厂逐行重复绘制。
     */
    private val circleCache = mutableMapOf<Int, Bitmap>()

    fun circleBitmap(context: Context, color: Int): Bitmap {
        circleCache[color]?.let { return it }
        val density = context.resources.displayMetrics.density
        val size = (22f * density).toInt().coerceAtLeast(2)
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val radius = size / 2f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            alpha = 46
            style = Paint.Style.FILL
        }
        canvas.drawCircle(radius, radius, radius - density, fill)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
        }
        canvas.drawCircle(radius, radius, radius - stroke.strokeWidth / 2f - density * 0.5f, stroke)
        circleCache[color] = bitmap
        return bitmap
    }
}

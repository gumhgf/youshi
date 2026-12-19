package com.haooz.chedule.qingdan.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.haooz.chedule.R
import com.haooz.chedule.shower.ShowerApi
import com.haooz.chedule.shower.ShowerStore
import com.haooz.chedule.ui.activities.MainActivity

/**
 * 洗澡桌面小组件（0.6.14，IA 快捷入口）：显示余额 + 用水/登录状态，点按直接进洗澡页。
 *
 * 余额是网络查询，采用「先显示缓存、后台再刷新」：打开更新时立刻用上次缓存的余额刷新，
 * 同时起一个后台线程拉最新余额；拉成功则写缓存并再刷一次。网络失败就保留缓存，不闪错。
 * 开/关水是 BLE 操作（要靠近水表），小组件不直接开阀，点按进入洗澡页由用户就地操作。
 */
class ShowerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, appWidgetManager, it) }
    }

    companion object {
        private const val PREFS = "shower_widget"
        private const val KEY_BALANCE = "balance"

        /** 与 MainActivity 约定的深链 extra：打开 App 后直达洗澡页。 */
        const val EXTRA_OPEN_SHOWER = "extra_open_shower"

        fun update(context: Context, mgr: AppWidgetManager, id: Int) {
            val store = runCatching { ShowerStore(context) }.getOrNull()
            val auth = runCatching { store?.auth() }.getOrNull()
            // 0.8.x 修 stale：只认蓝牙会话（真在用水），pending 不算
            val using = runCatching { store?.usingWater() == true }
                .getOrDefault(false)
            val deviceCount = runCatching { store?.devices()?.size ?: 0 }.getOrDefault(0)
            val status = when {
                auth == null -> "未登录 · 点开连接"
                using -> "用水进行中 / 待结算"
                deviceCount > 0 -> "已绑定 $deviceCount 台水表 · 空闲"
                else -> "未绑定水表"
            }
            val cached = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_BALANCE, null)
            mgr.updateAppWidget(id, buildViews(context, id, status, cached))
            if (auth != null) {
                Thread {
                    runCatching { ShowerApi().balance(auth).amount }.onSuccess { amount ->
                        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                            .putString(KEY_BALANCE, amount).apply()
                        runCatching { mgr.updateAppWidget(id, buildViews(context, id, status, amount)) }
                    }
                }.apply { isDaemon = true }.start()
            }
        }

        private fun buildViews(
            context: Context,
            id: Int,
            status: String,
            balance: String?,
        ): RemoteViews = RemoteViews(context.packageName, R.layout.widget_shower).apply {
            setTextViewText(R.id.shower_status, status)
            setTextViewText(R.id.shower_balance, if (!balance.isNullOrBlank()) "¥ $balance" else "¥ —")
            val pi = openIntent(context, id)
            setOnClickPendingIntent(R.id.shower_open, pi)
            setOnClickPendingIntent(R.id.shower_title, pi)
            setOnClickPendingIntent(R.id.shower_balance, pi)
            setOnClickPendingIntent(R.id.shower_status, pi)
        }

        private fun openIntent(context: Context, id: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_OPEN_SHOWER, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            return PendingIntent.getActivity(
                context,
                id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

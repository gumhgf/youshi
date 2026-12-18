// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.haooz.chedule.R

/**
 * 洗澡用水会话的前台服务（0.8.0）。
 *
 * 为什么需要它：开阀后设备有「自动关停倒计时」（`autoDisConTime`，如 600s）。
 * 用户可能切出 App 或锁屏，**进程被系统回收后就没人知道该提醒了**。
 * 前台服务让进程在用水期间保活，倒计时结束时发一条高优先级通知（可带「结束使用」入口）。
 *
 * 与 [com.haooz.chedule.mcp.McpForegroundService] 同款写法：
 * `FOREGROUND_SERVICE_SPECIAL_USE` + 常驻低优先级通知 + `START_STICKY`。
 *
 * ⚠️ 默认**不自动启动**：只有用户开启「后台用水监控」开关（[ShowerNotifyPrefs.monitorEnabled]）
 * 且真正在用水时才启动——常驻通知是打扰，不能默认挂。
 */
class ShowerWaterService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_calendar)
            .setContentTitle("正在用水")
            .setContentText("用水期间保持运行，倒计时结束会提醒你")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openAppIntent(this))
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "洗澡用水", NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
                description = "用水期间的常驻通知，只提示状态不做提醒"
            },
        )
    }

    private fun openAppIntent(context: Context): android.app.PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { intent ->
            android.app.PendingIntent.getActivity(
                context, 0, intent,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }

    companion object {
        private const val CHANNEL_ID = "youshi_shower_water"
        private const val NOTIFICATION_ID = 0x5348

        /** 启动用水前台服务（幂等）。 */
        fun start(context: Context) {
            runCatching {
                context.startForegroundService(Intent(context, ShowerWaterService::class.java))
            }
        }

        /** 停止（关水后调用）。 */
        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ShowerWaterService::class.java)) }
        }
    }
}

/**
 * 倒计时结束时的提醒通知（0.8.0）。
 *
 * 与前台服务分开：这是**一次性提醒**（高优先级），前台服务是**持续状态**（低优先级）。
 * 只有 `ShowerNotifyPrefs.countdownAlertEnabled` 开着才发。
 */
object ShowerNotifier {
    private const val ALERT_CHANNEL_ID = "youshi_shower_alert"
    private const val ALERT_ID = 0x5349

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(ALERT_CHANNEL_ID, "洗澡提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "自动关停倒计时结束、开阀失败等提醒"
            },
        )
    }

    /** 倒计时结束（设备会自动关水）时提醒用户。 */
    fun notifyCountdownFinished(context: Context) {
        if (!ShowerNotifyPrefs.countdownAlertEnabled(context)) return
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val content = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pi = content?.let {
            android.app.PendingIntent.getActivity(
                context, 0, it,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_calendar)
            .setContentTitle("洗澡自动关停了")
            .setContentText("计时结束，水已自动关闭")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .build()
        runCatching { manager.notify(ALERT_ID, notification) }
    }
}

/**
 * 洗澡提醒相关的本地开关（0.8.0）。
 *
 * 走独立的 prefs（`shower_notify`）——和 [ShowerStore] 的账号/设备分开：
 * 凭据与开关的生命周期不同，不放在同一个命名空间里更清楚。
 */
object ShowerNotifyPrefs {
    private const val PREFS = "shower_notify"
    private const val KEY_COUNTDOWN_ALERT = "countdown_alert_enabled"
    private const val KEY_MONITOR = "monitor_enabled"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 倒计时结束提醒：默认开（首次开水会问）。 */
    fun countdownAlertEnabled(c: Context): Boolean = prefs(c).getBoolean(KEY_COUNTDOWN_ALERT, true)

    fun setCountdownAlert(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean(KEY_COUNTDOWN_ALERT, on).apply()
    }

    /** 后台用水监控（前台服务）：**默认关**（常驻通知是打扰，要用户显式打开）。 */
    fun monitorEnabled(c: Context): Boolean = prefs(c).getBoolean(KEY_MONITOR, false)

    fun setMonitor(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean(KEY_MONITOR, on).apply()
    }
}
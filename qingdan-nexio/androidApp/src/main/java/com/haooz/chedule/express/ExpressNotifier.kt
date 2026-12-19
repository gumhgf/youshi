// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.haooz.chedule.R

/**
 * 快递通知（0.8.x）。
 *
 * 口径：
 * - **只在状态变化时通知**（新取件码 / 平台包裹新出现在待取）——不做"每轮都提醒"的骚扰；
 * - 渠道 `youshi_express`，与课程提醒分开（用户可单独关掉快递提醒）；
 * - 点通知直达快递页的「包裹」页签。
 *
 * 与课程提醒共用同一套 `NotificationCompat` 写法（见 `CourseReminderHelper`），
 * 但不复用它的渠道——两个模块的通知开关应该能各自关。
 */
object ExpressNotifier {

    private const val CHANNEL_ID = "youshi_express"
    private const val CHANNEL_NAME = "快递提醒"
    private const val ALERT_ID = 0x4558

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
                description = "有新取件码或待取包裹时提醒"
                setShowBadge(true)
            },
        )
    }

    /**
     * 新取件码提醒。
     *
     * @param count 本次新增条数
     * @param firstCode 第一条的取件码（让用户不用点开就知道是什么）
     * @param firstStation 第一条的驿站
     */
    fun notifyNewPickups(context: Context, count: Int, firstCode: String, firstStation: String) {
        if (!ExpressPrefs.remindEnabled()) return
        ensureChannel(context)
        val title = if (count == 1) "有新的取件码" else "有 $count 个新取件码"
        val text = buildString {
            append(firstCode)
            if (firstStation.isNotBlank()) append(" · ").append(firstStation)
            if (count > 1) append(" 等 $count 条")
        }
        post(context, title, text)
    }

    /** 待取包裹从无到有 / 数量增加时提醒（平台列表变化，不限于取件码）。 */
    fun notifyNewParcels(context: Context, count: Int) {
        if (!ExpressPrefs.remindEnabled()) return
        ensureChannel(context)
        post(context, "有 $count 个包裹待取", "打开「有事」查看驿站与取件码")
    }

    private fun post(context: Context, title: String, text: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        } ?: return
        val pi = PendingIntent.getActivity(
            context,
            ALERT_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_calendar)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .notify(ALERT_ID, notification)
        }
    }
}
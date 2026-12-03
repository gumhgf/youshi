package com.haooz.chedule.qingdan

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.haooz.chedule.R
import com.haooz.chedule.data.storage.SqliteStorage
import com.haooz.chedule.ui.activities.MainActivity

/**
 * 课前提醒带待办数（0.4.0）：原版课前提醒的通知文案在 CourseReminderHelper
 * 引擎内部构造（倒计时/实况通知），没有可挂的文本钩子，想把待办数拼进
 * 同一条文案就得给 sendPreClassNotification 加参数——那是改上游公共签名，
 * 不做。这里退而求其次、信息等价：课前提醒触发的同刻（AlarmReceiver 的
 * TYPE_PRE_CLASS 分支末尾一行加挂），若这门课有未完成关联任务，补发一条
 * 独立通知「《课程名》有 n 个未完成待办」，点它进清单页。计数口径与今日页
 * 时间轴、课程详情待办块一致：course_id 命中（含课节级关联，课节行与整课
 * 关联共用同一 course_id）、未完成、未删、未放弃。
 */
object QingdanPreClassHook {

    fun notifyPendingTasks(context: Context, courseId: String, courseName: String) {
        if (courseId.isBlank()) return
        Thread {
            runCatching {
                val q = SqliteStorage.qingdanDatabase(context.applicationContext).qingdanQueries
                val count = q.selectAllTasks().executeAsList().count { row ->
                    row.course_id == courseId && row.done == 0L &&
                        row.deleted_at == null && row.abandoned == 0L
                }
                if (count <= 0) return@runCatching
                QdReminderScheduler.ensureChannel(context)
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_MAIN_TAB, 1)
                }
                val notifId = ("qd-preclass|$courseId").hashCode()
                val pi = PendingIntent.getActivity(
                    context, notifId, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notification = NotificationCompat.Builder(context, QdReminderScheduler.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification_calendar)
                    .setContentTitle("《$courseName》有 $count 个未完成待办")
                    .setContentText("点开到清单页查看这门课关联的任务")
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(context).notify(notifId, notification)
            }
        }.start()
    }
}

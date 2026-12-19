// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.qingdan

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.haooz.chedule.R
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.data.storage.SqliteStorage
import com.haooz.chedule.ui.activities.MainActivity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 考试提醒（0.8.x 派活清单 §四）：**四档默认开**——提前 7 天 / 3 天 / 1 天 / 当天早上，
 * 每档可关；通知带地点与座位号，点开直达考试页。
 *
 * 与任务提醒（[QdReminderScheduler]）分开：两套提醒的生命周期与开关互不影响。
 */
object QdExamReminderSettings {
    private const val KEY_ENABLED = "qingdan_exam_reminder_enabled"
    private const val KEY_SLOT_PREFIX = "qingdan_exam_slot_"

    /** 总开关（默认开）。 */
    var enabled: Boolean = true
        private set

    /** 各档位开关（默认开）。 */
    private val slotEnabled = mutableMapOf<Int, Boolean>()

    fun load() {
        val store = AppStorage.store("app_preferences")
        enabled = runCatching { store.getBoolean(KEY_ENABLED, true) }.getOrDefault(true)
        QdExamReminder.all.forEach { (slot, _, _) ->
            slotEnabled[slot] = runCatching {
                store.getBoolean("$KEY_SLOT_PREFIX$slot", true)
            }.getOrDefault(true)
        }
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        AppStorage.store("app_preferences").edit { putBoolean(KEY_ENABLED, value) }
        QdExamReminderScheduler.rescheduleAllFromDb(context)
    }

    fun setSlotEnabled(context: Context, slot: Int, value: Boolean) {
        slotEnabled[slot] = value
        AppStorage.store("app_preferences").edit {
            putBoolean("$KEY_SLOT_PREFIX$slot", value)
        }
        QdExamReminderScheduler.rescheduleAllFromDb(context)
    }

    fun isSlotEnabled(slot: Int): Boolean = slotEnabled[slot] ?: true
}

/** 考试提醒的调度：按考试集整体重排（取消旧的、注册未来的）。 */
object QdExamReminderScheduler {
    const val ACTION_FIRE = "com.yier.qingdan.nexio.QD_EXAM_REMINDER_FIRE"
    const val EXTRA_EXAM_ID = "qd_exam_id"
    const val EXTRA_SLOT = "qd_exam_slot"
    const val CHANNEL_ID = "qd_exam_reminder_v1"

    /** 当天早上的提醒时刻（与任务「无时刻取 09:00」同口径）。 */
    private val MORNING_TIME: LocalTime = LocalTime.of(8, 30)

    private fun codeFor(examId: String, slot: Int): Int = ("qdexam|$examId|$slot").hashCode()

    private fun pendingIntent(context: Context, examId: String, slot: Int): PendingIntent {
        val intent = Intent(context, QdExamReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_EXAM_ID, examId)
            putExtra(EXTRA_SLOT, slot)
        }
        return PendingIntent.getBroadcast(
            context, codeFor(examId, slot), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun scheduleAt(context: Context, triggerMs: Long, pi: PendingIntent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactAllowed = Build.VERSION.SDK_INT < 31 || alarmManager.canScheduleExactAlarms()
        try {
            if (exactAllowed) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        } catch (_: SecurityException) {
            runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi) }
        }
    }

    /** 某档位的触发时刻：考试日期 - slot 天 + 当天早上（或考试开始时间）。 */
    private fun triggerMillis(exam: QdExam, slot: Int): Long {
        val date = if (slot == QdExamReminder.SLOT_0D) exam.date else exam.date.minusDays(slot.toLong())
        val time = if (slot == QdExamReminder.SLOT_0D) {
            // 当天早上：取考试开始时间，没填就 8:30
            val t = exam.startTime.split(':')
            if (t.size == 2) {
                val h = t[0].toIntOrNull()
                val m = t[1].toIntOrNull()
                if (h != null && m != null && h in 0..23 && m in 0..59) LocalTime.of(h, m) else MORNING_TIME
            } else MORNING_TIME
        } else MORNING_TIME
        return LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    /** 重排全部考试提醒（读库 → 取消旧 → 注册未来）。 */
    fun rescheduleAllFromDb(context: Context) {
        val appContext = context.applicationContext
        Thread {
            runCatching {
                if (!QdExamReminderSettings.enabled) {
                    QdExamReminderScheduler.cancelAll(appContext)
                    return@runCatching
                }
                val db = SqliteStorage.qingdanDatabase(appContext)
                val exams = db.qingdanQueries.selectAllExams().executeAsList().map {
                    QdExam(
                        id = it.id, course = it.course,
                        date = LocalDate.ofEpochDay(it.exam_date),
                        startTime = it.start_time, endTime = it.end_time,
                        location = it.location, seat = it.seat, note = it.note,
                        source = it.source, importSchedule = it.import_schedule != 0L,
                    )
                }
                val now = System.currentTimeMillis()
                exams.forEach { exam ->
                    QdExamReminder.all.forEach { (slot, _, _) ->
                        val pi = pendingIntent(appContext, exam.id, slot)
                        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                        alarmManager.cancel(pi)
                        if (!QdExamReminderSettings.isSlotEnabled(slot)) return@forEach
                        val trigger = triggerMillis(exam, slot)
                        // 只注册未来的、且 24h 内的（避免一次性排太多，老考试不再提醒）
                        if (trigger > now && trigger - now < 24 * 60 * 60 * 1000L * 8) {
                            scheduleAt(appContext, trigger, pi)
                        }
                    }
                }
            }
        }.start()
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val db = SqliteStorage.qingdanDatabase(context.applicationContext)
        db.qingdanQueries.selectAllExams().executeAsList().forEach { row ->
            QdExamReminder.all.forEach { (slot, _, _) ->
                val pi = pendingIntent(context, row.id, slot)
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "考试提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "考试倒计时提醒"
                        setShowBadge(true)
                    },
                )
            }
        }
    }
}

/** 考试提醒触发：读库校验考试仍存在后发通知。 */
class QdExamReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != QdExamReminderScheduler.ACTION_FIRE) return
        val examId = intent.getStringExtra(QdExamReminderScheduler.EXTRA_EXAM_ID) ?: return
        val slot = intent.getIntExtra(QdExamReminderScheduler.EXTRA_SLOT, QdExamReminder.SLOT_7D)
        val pending = goAsync()
        Thread {
            try {
                val exam = loadExam(context, examId)
                if (exam != null && QdExamReminderSettings.enabled && QdExamReminderSettings.isSlotEnabled(slot)) {
                    QdExamNotifications.show(context, exam, slot)
                }
            } finally {
                pending.finish()
            }
        }.start()
    }

    /** 直查库取考试（Receiver 里没有 Repo）。已过去的考试不再提醒。 */
    private fun loadExam(context: Context, examId: String): QdExam? = runCatching {
        val q = SqliteStorage.qingdanDatabase(context.applicationContext).qingdanQueries
        val row = q.selectExamById(examId).executeAsOneOrNull() ?: return@runCatching null
        QdExam(
            id = row.id, course = row.course, date = LocalDate.ofEpochDay(row.exam_date),
            startTime = row.start_time, endTime = row.end_time,
            location = row.location, seat = row.seat, note = row.note,
            source = row.source, importSchedule = row.import_schedule != 0L,
        )
    }.getOrNull()
}

/** 考试通知（带地点和座位号，点开直达考试页）。 */
object QdExamNotifications {

    fun show(context: Context, exam: QdExam, slot: Int) {
        QdExamReminderScheduler.ensureChannel(context)
        val notifId = ("qdexam|${exam.id}|$slot").hashCode()

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("qingdan_open_exam", true)
        }
        val contentPi = PendingIntent.getActivity(
            context, notifId, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = when (slot) {
            QdExamReminder.SLOT_0D -> "今天要考试"
            QdExamReminder.SLOT_1D -> "明天有考试"
            QdExamReminder.SLOT_3D -> "还有 3 天考试"
            else -> "还有 7 天考试"
        }
        val body = buildString {
            append(exam.course)
            append(" · ")
            append(exam.date.toString())
            if (exam.startTime.isNotBlank()) append(" ").append(exam.startTime)
            if (exam.location.isNotBlank()) append("\n地点：").append(exam.location)
            if (exam.seat.isNotBlank()) append("  座位：").append(exam.seat)
        }
        val notification = NotificationCompat.Builder(context, QdExamReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_calendar)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentPi)
            .setAutoCancel(true)
            .build()
        runCatching {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .notify(notifId, notification)
        }
    }
}
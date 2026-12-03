package com.haooz.chedule.qingdan

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.haooz.chedule.R
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.data.storage.SqliteStorage
import com.haooz.chedule.ui.activities.MainActivity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 任务提醒引擎（0.4.0）：把 0.1.6 起只存不响的提醒偏移真正接上系统闹钟。
 *
 * 结构：
 * - [QdReminderScheduler] 负责「按任务快照整体重排」：Repo 的全部写路径经
 *   io{} 汇合到这里（与桌面小部件同款汇合点），改期/完成/删除/放弃后旧闹钟
 *   被整体取消、未来的重新注册，同步语义由「快照里不再满足条件」自然成立；
 *   开机/更新/改时间由 [QdTaskReminderBootReceiver] 从库里重读一份再重排。
 * - 闹钟登记表存普通 SharedPreferences（qingdan_reminder_registry）：只存
 *   requestCode 集合，取消时按 code + 固定 action 重建 PendingIntent 即可
 *   （PendingIntent 身份不含 extras，靠 requestCode + action/component 区分）。
 * - 精确闹钟：系统允许（canScheduleExactAlarms）时 setExactAndAllowWhileIdle；
 *   不允许或抛 SecurityException 时降级 setAndAllowWhileIdle（可能被 Doze
 *   顺延几分钟），不崩不丢。SCHEDULE_EXACT_ALARM 的授权入口在「我的」页的
 *   任务提醒行里（跳系统「闹钟和提醒」设置）。
 * - 持续提醒：任务级开关。链从「到期时刻」起：每 10 分钟重复通知，直到
 *   完成/忽略，或满 24 小时（144 次）自动停，防失控。链的下一跳在触发
 *   Receiver 里续排，requestCode 按任务固定一个，忽略/完成按 code 取消整链。
 * - 通知动作四枚：完成（落库 + 取消该任务全部待发提醒）/ 稍后（10 分钟后
 *   再响一次）/ 忽略（关通知 + 停持续链）/ 专注（打开 App 进专注页并关联
 *   该任务，专注记录会记到它名下）。点通知本体 = 进清单页打开该任务编辑。
 */
object QdReminderSettings {
    private const val KEY_ENABLED = "qingdan_task_reminder_enabled"

    /** 任务提醒总开关（默认开）。关 = 取消全部任务闹钟，课程提醒不受影响。 */
    var enabled: Boolean by mutableStateOf(true)
        private set

    fun load() {
        enabled = runCatching {
            AppStorage.store("app_preferences").getBoolean(KEY_ENABLED, true)
        }.getOrDefault(true)
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        runCatching {
            AppStorage.store("app_preferences").edit { putBoolean(KEY_ENABLED, value) }
        }
        QdReminderScheduler.rescheduleAllFromDb(context)
    }
}

object QdReminderScheduler {
    const val ACTION_FIRE = "com.yier.qingdan.nexio.QD_TASK_REMINDER_FIRE"
    const val EXTRA_TASK_ID = "qd_task_id"
    const val EXTRA_KIND = "qd_kind"
    const val EXTRA_CHAIN_START = "qd_chain_start"
    const val EXTRA_SEQ = "qd_seq"

    const val KIND_ONCE = "once"
    const val KIND_PERSIST = "persist"
    const val KIND_SNOOZE = "snooze"

    /** 通知点开/专注动作的落点 extra（MainActivity 消费）。 */
    const val EXTRA_QD_EDIT_TASK = "qingdan_edit_task"
    const val EXTRA_QD_FOCUS_TASK = "qingdan_focus_task"

    private const val REGISTRY_PREFS = "qingdan_reminder_registry"
    private const val KEY_CODES = "codes"
    private const val PERSIST_INTERVAL_MS = 10 * 60 * 1000L
    private const val PERSIST_WINDOW_MS = 24 * 60 * 60 * 1000L

    /** 无具体时刻的任务，提醒基准取当天 09:00（与滴答口径一致）。 */
    private val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)

    private fun registry(context: Context) =
        context.getSharedPreferences(REGISTRY_PREFS, Context.MODE_PRIVATE)

    private fun codeFor(taskId: String, kind: String, offset: Int = 0): Int =
        ("qd|$taskId|$kind|$offset").hashCode()

    private fun fireIntent(context: Context, taskId: String, kind: String, offset: Int): Intent =
        Intent(context, QdTaskReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_KIND, kind)
            putExtra("qd_offset", offset)
        }

    private fun pendingIntent(
        context: Context,
        taskId: String,
        kind: String,
        offset: Int,
        modify: Intent.() -> Unit = {},
    ): PendingIntent {
        val intent = fireIntent(context, taskId, kind, offset).apply(modify)
        return PendingIntent.getBroadcast(
            context,
            codeFor(taskId, kind, offset),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun cancelByCode(context: Context, code: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, QdTaskReminderReceiver::class.java).apply { action = ACTION_FIRE }
        val pi = PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager.cancel(pi)
        pi.cancel()
    }

    /** 取消单个任务的持续链与稍后提醒（完成/忽略动作里用）。 */
    fun cancelTaskChains(context: Context, taskId: String) {
        cancelByCode(context, codeFor(taskId, KIND_PERSIST))
        cancelByCode(context, codeFor(taskId, KIND_SNOOZE))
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
        } catch (e: SecurityException) {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        }
    }

    /** 到期基准时刻（epoch ms）：dueDate + dueTime（无时刻取 09:00）。 */
    fun dueMillis(task: QdTask): Long? {
        val date = task.dueDate ?: return null
        val time = task.dueTimeMinutes?.let { LocalTime.of(it / 60, it % 60) } ?: DEFAULT_TIME
        return LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    /**
     * 整体重排：先按登记表取消全部旧闹钟，再按快照注册未来的。
     * 条件：总开关开、未完成、未放弃、有日期、至少一条提醒（持续提醒任务
     * 即使偏移为空也排到期链）。已过期的触发点不补排（不追打扰）。
     */
    fun rescheduleAll(context: Context, tasks: List<QdTask>) {
        val appContext = context.applicationContext
        val prefs = registry(appContext)
        val oldCodes = prefs.getString(KEY_CODES, "")
            ?.split(',')?.mapNotNull { it.toIntOrNull() } ?: emptyList()
        oldCodes.forEach { cancelByCode(appContext, it) }

        val newCodes = mutableSetOf<Int>()
        if (QdReminderSettings.enabled) {
            val now = System.currentTimeMillis()
            tasks.forEach { task ->
                if (task.done || task.abandoned || task.deletedAt != null) return@forEach
                val due = dueMillis(task) ?: return@forEach
                task.reminderOffsets.distinct().forEach { offset ->
                    val trigger = due - offset * 60_000L
                    if (trigger > now) {
                        scheduleAt(
                            appContext, trigger,
                            pendingIntent(appContext, task.id, KIND_ONCE, offset),
                        )
                        newCodes += codeFor(task.id, KIND_ONCE, offset)
                    }
                }
                if (task.persistentReminder && due > now) {
                    scheduleAt(
                        appContext, due,
                        pendingIntent(appContext, task.id, KIND_PERSIST, 0) {
                            putExtra(EXTRA_CHAIN_START, due)
                            putExtra(EXTRA_SEQ, 0)
                        },
                    )
                    newCodes += codeFor(task.id, KIND_PERSIST, 0)
                }
            }
        }
        prefs.edit().putString(KEY_CODES, newCodes.joinToString(",")).apply()
    }

    /** 从库里现读任务再重排（开机/动作后没有 Repo 快照的场合）。 */
    fun rescheduleAllFromDb(context: Context) {
        val appContext = context.applicationContext
        Thread {
            runCatching {
                val db = SqliteStorage.qingdanDatabase(appContext)
                val q = db.qingdanQueries
                val remindersByTask = q.selectAllTaskReminders().executeAsList()
                    .groupBy({ it.task_id }, { it.offset_minutes.toInt() })
                val tasks = q.selectAllTasks().executeAsList()
                    .filter { it.deleted_at == null }
                    .map { row ->
                        QdTask(
                            id = row.id,
                            title = row.title,
                            note = row.note,
                            listId = row.list_id,
                            dueDate = row.due_date?.let { LocalDate.ofEpochDay(it) },
                            dueTimeMinutes = row.due_time?.toInt(),
                            priority = row.priority.toInt(),
                            repeatRule = row.repeat_rule,
                            done = row.done != 0L,
                            createdAt = row.created_at,
                            reminderOffsets = remindersByTask[row.id]?.sorted() ?: emptyList(),
                            deletedAt = row.deleted_at,
                            abandoned = row.abandoned != 0L,
                            persistentReminder = row.persistent_reminder != 0L,
                        )
                    }
                rescheduleAll(appContext, tasks)
            }
        }.start()
    }

    /** 稍后提醒：10 分钟后单次再响（动作 Receiver 用）。 */
    fun scheduleSnooze(context: Context, taskId: String) {
        val appContext = context.applicationContext
        scheduleAt(
            appContext,
            System.currentTimeMillis() + PERSIST_INTERVAL_MS,
            pendingIntent(appContext, taskId, KIND_SNOOZE, 0),
        )
    }

    /** 持续链续排：下一跳 +10 分钟，seq 递增（触发 Receiver 用）。 */
    fun schedulePersistNext(context: Context, taskId: String, chainStart: Long, seq: Int) {
        val appContext = context.applicationContext
        scheduleAt(
            appContext,
            System.currentTimeMillis() + PERSIST_INTERVAL_MS,
            pendingIntent(appContext, taskId, KIND_PERSIST, 0) {
                putExtra(EXTRA_CHAIN_START, chainStart)
                putExtra(EXTRA_SEQ, seq)
            },
        )
    }

    fun notificationId(taskId: String): Int = ("qd-notif|$taskId").hashCode()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "任务提醒",
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = "有事的任务到期提醒"
                        setShowBadge(true)
                    },
                )
            }
        }
    }

    const val CHANNEL_ID = "qd_task_reminder_v1"
}

/** 任务提醒触发：校验任务仍有效后发通知；持续链在此续排。 */
class QdTaskReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != QdReminderScheduler.ACTION_FIRE) return
        val taskId = intent.getStringExtra(QdReminderScheduler.EXTRA_TASK_ID) ?: return
        val kind = intent.getStringExtra(QdReminderScheduler.EXTRA_KIND) ?: QdReminderScheduler.KIND_ONCE
        val chainStart = intent.getLongExtra(QdReminderScheduler.EXTRA_CHAIN_START, 0L)
        val seq = intent.getIntExtra(QdReminderScheduler.EXTRA_SEQ, 0)
        val pending = goAsync()
        Thread {
            try {
                val task = loadTask(context, taskId)
                if (task != null && QdReminderSettings.enabled) {
                    QdTaskNotifications.show(context, task)
                    if (kind == QdReminderScheduler.KIND_PERSIST && task.persistentReminder) {
                        val start = if (chainStart > 0) chainStart else System.currentTimeMillis()
                        val withinWindow = System.currentTimeMillis() < start + 24 * 60 * 60 * 1000L
                        if (withinWindow && seq < 144) {
                            QdReminderScheduler.schedulePersistNext(context, taskId, start, seq + 1)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        /** 直查库取任务（Receiver 里没有 Repo）；已完成/已删/已放弃返回 null（不再打扰）。 */
        fun loadTask(context: Context, taskId: String): QdTask? = runCatching {
            val q = SqliteStorage.qingdanDatabase(context.applicationContext).qingdanQueries
            val row = q.selectAllTasks().executeAsList().firstOrNull { it.id == taskId }
                ?: return@runCatching null
            if (row.done != 0L || row.deleted_at != null || row.abandoned != 0L) return@runCatching null
            val offsets = q.selectAllTaskReminders().executeAsList()
                .filter { it.task_id == taskId }
                .map { it.offset_minutes.toInt() }
                .sorted()
            QdTask(
                id = row.id,
                title = row.title,
                note = row.note,
                listId = row.list_id,
                dueDate = row.due_date?.let { LocalDate.ofEpochDay(it) },
                dueTimeMinutes = row.due_time?.toInt(),
                priority = row.priority.toInt(),
                repeatRule = row.repeat_rule,
                done = false,
                createdAt = row.created_at,
                reminderOffsetMinutes = row.reminder_offset?.toInt(),
                reminderOffsets = offsets,
                persistentReminder = row.persistent_reminder != 0L,
            )
        }.getOrNull()
    }
}

/** 通知的构造与动作处理（0.4.0）：四动作 = 完成 / 稍后 / 忽略 / 专注。 */
object QdTaskNotifications {

    fun show(context: Context, task: QdTask) {
        QdReminderScheduler.ensureChannel(context)
        val notifId = QdReminderScheduler.notificationId(task.id)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_MAIN_TAB, 1)
            putExtra(QdReminderScheduler.EXTRA_QD_EDIT_TASK, task.id)
        }
        val contentPi = PendingIntent.getActivity(
            context, notifId, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val focusIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(QdReminderScheduler.EXTRA_QD_FOCUS_TASK, task.id)
        }
        val focusPi = PendingIntent.getActivity(
            context, notifId + 1, focusIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun actionIntent(action: String): PendingIntent {
            val intent = Intent(context, QdReminderActionReceiver::class.java).apply {
                this.action = action
                putExtra(QdReminderScheduler.EXTRA_TASK_ID, task.id)
            }
            return PendingIntent.getBroadcast(
                context, (task.id + action).hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val dueText = buildString {
            task.dueDate?.let { date ->
                append(
                    when (date) {
                        LocalDate.now() -> "今天"
                        LocalDate.now().plusDays(1) -> "明天"
                        else -> date.format(DateTimeFormatter.ofPattern("M月d日"))
                    },
                )
            }
            task.dueTimeMinutes?.let { m ->
                append(" %02d:%02d".format(m / 60, m % 60))
            }
            if (isNotEmpty()) append(" 截止")
        }
        val body = listOf(dueText, task.note).filter { it.isNotBlank() }.joinToString(" · ")

        val notification = NotificationCompat.Builder(context, QdReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_calendar)
            .setContentTitle(task.title)
            .setContentText(body.ifBlank { "任务提醒" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.ifBlank { "任务提醒" }))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentPi)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.checkbox_on_background, "完成",
                actionIntent(QdReminderActionReceiver.ACTION_DONE),
            )
            .addAction(
                android.R.drawable.ic_menu_recent_history, "稍后",
                actionIntent(QdReminderActionReceiver.ACTION_SNOOZE),
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel, "忽略",
                actionIntent(QdReminderActionReceiver.ACTION_DISMISS),
            )
            .addAction(
                android.R.drawable.ic_menu_view, "专注",
                focusPi,
            )
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun cancel(context: Context, taskId: String) {
        runCatching {
            NotificationManagerCompat.from(context)
                .cancel(QdReminderScheduler.notificationId(taskId))
        }
    }
}

/** 通知动作落点：完成 / 稍后（10 分钟）/ 忽略（停持续链）。 */
class QdReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(QdReminderScheduler.EXTRA_TASK_ID) ?: return
        val appContext = context.applicationContext
        when (intent.action) {
            ACTION_DONE -> {
                Thread {
                    runCatching {
                        val q = SqliteStorage.qingdanDatabase(appContext).qingdanQueries
                        q.setTaskDone(1L, System.currentTimeMillis(), taskId)
                        // 重复任务在通知里完成也生成下一期（0.4.4，与 App 内同口径）
                        QdRepeat.spawnNextOccurrence(q, taskId)
                    }
                    QdTaskNotifications.cancel(appContext, taskId)
                    QdReminderScheduler.cancelTaskChains(appContext, taskId)
                    QdReminderScheduler.rescheduleAllFromDb(appContext)
                    com.haooz.chedule.qingdan.widget.QingdanWidgets.refreshAll(appContext)
                }.start()
            }
            ACTION_SNOOZE -> {
                QdTaskNotifications.cancel(appContext, taskId)
                QdReminderScheduler.scheduleSnooze(appContext, taskId)
            }
            ACTION_DISMISS -> {
                QdTaskNotifications.cancel(appContext, taskId)
                // 忽略只停持续链；用户自己设的其它偏移提醒仍按点触发
                QdReminderScheduler.cancelTaskChains(appContext, taskId)
            }
        }
    }

    companion object {
        const val ACTION_DONE = "com.yier.qingdan.nexio.QD_REMIND_DONE"
        const val ACTION_SNOOZE = "com.yier.qingdan.nexio.QD_REMIND_SNOOZE"
        const val ACTION_DISMISS = "com.yier.qingdan.nexio.QD_REMIND_DISMISS"
    }
}

/** 开机 / 应用更新 / 时间变更：任务闹钟整体重排（课程闹钟由原版 BootCompletedReceiver 管）。 */
class QdTaskReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                QdReminderScheduler.rescheduleAllFromDb(context)
                // 通知栏快捷添加（0.4.7）：常驻通知在重启/更新后消失，
                // 开关开着时在此恢复（关着时 sync 只做撤除，无副作用）
                QdQuickAdd.sync(context)
            }
        }
    }
}

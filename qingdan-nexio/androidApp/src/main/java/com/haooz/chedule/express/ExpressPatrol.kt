// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.haooz.chedule.express.platform.ExpressSessionRepository
import kotlinx.coroutines.runBlocking

/**
 * 快递巡检（0.8.x）：定时在后台拉一次平台包裹 + 扫一次短信，有新东西就通知。
 *
 * 为什么用 AlarmManager（而不是 WorkManager）：
 * - 项目已有 AlarmManager 的现成实现与权限处理（`CourseReminderHelper.setExactOrInexactAlarm`），
 *   不必为快递新增依赖；
 * - 间隔取 **60 分钟**（用户口径「≥60min」），符合「请求克制」的既有约定。
 *
 * 两条路径都在这里：
 * 1. **平台轮询**（需要已登录凭据，会发网络请求）；
 * 2. **短信扫描**（只读本机短信，不发请求，只要开关开着就做）。
 *
 * ⚠️ 后台限制：Doze 下非精准闹钟最多迟到约 8 分钟（项目注释记过），
 * 所以这是「尽量及时」而不是「准点」——真正准点要靠用户打开 App 时那次刷新。
 */
class ExpressPatrolReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_PATROL) return
        // ⚠️ **先排下一次**：goAsync 的窗口约 10 秒，四平台网络串行可能超时；
        // 若等本次跑完再排，进程被回收时链条就断了（后台提醒从此失效）。
        // 调度本身极快（AlarmManager.set），先做它不亏。
        // 开关已关则不再续（否则用户关掉提醒后，队列里的旧闹钟还会把它排回来）。
        if (!ExpressPrefs.remindEnabled()) return
        ExpressPatrol.scheduleNext(context)
        // onReceive 主线程：网络/IO 必须切走（主线程直接阻塞会被 ANR 打断）
        val pending = goAsync()
        Thread {
            try {
                patrol(context)
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun patrol(context: Context) {
        val repo = ExpressRepository(context)
        val mode = ExpressPrefs.remindMode()
        // 短信扫描（不需要网络，只要开关开着就做）
        if (ExpressPrefs.smsEnabled() && SmsReader.hasPermission(context)) {
            val r = SmsReader.scan(context, ExpressPrefs.smsDays())
            if (r.isNotEmpty()) {
                val merged = SmsReader.mergeInto(repo, r)
                // 提醒条件按设置项走（用户要求：不清楚的行为做成多选项）：
                // - REMIND_NEW_CODE：本次新增 > 0 才提醒（最克制）
                // - REMIND_SMS_CHANGE：只要扫到的集合与上次不同就提醒
                // - REMIND_ANY_CHANGE：交给下面的「待取数量变化」判定，这里不重复提醒
                val shouldNotify = when (mode) {
                    ExpressPrefs.REMIND_NEW_CODE -> merged > 0
                    ExpressPrefs.REMIND_SMS_CHANGE -> rememberSmsFingerprint(context, r)
                    else -> false
                }
                if (shouldNotify && ExpressPrefs.remindEnabled()) {
                    val first = r.first()
                    ExpressNotifier.notifyNewPickups(context, merged.coerceAtLeast(1), first.code, first.station)
                }
            }
        }
        // 平台轮询（需要凭据；没有凭据直接跳过，不打接口）
        val session = ExpressSessionRepository(context)
        val creds = session.credentials.value
        if (creds.isEmpty()) return
        val before = repo.parcels(ExpressParcelStatus.WAIT_PICKUP).size
        runBlocking {
            for ((p, cred) in creds) {
                val adapter = session.adapter(p) ?: continue
                runCatching {
                    val items = adapter.fetchExpressList(cred, 0)
                    items.forEach { it ->
                        repo.upsertParcel(
                            ExpressParcel(
                                dedupeKey = dedupeKeyOf(
                                    p.name, it.trackingNo, it.pickupCode, it.station, itemId = it.id,
                                ),
                                platform = p.name,
                                trackingNo = it.trackingNo,
                                pickupCode = it.pickupCode,
                                station = it.station,
                                status = it.status.toLocal(),
                                carrier = p.label,
                                goodsName = it.summary,
                                arrivedAt = it.arrivedAt,
                                rawUpdatedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
            }
        }
        val after = repo.parcels(ExpressParcelStatus.WAIT_PICKUP).size
        // 平台包裹新增待取 -> 提醒（任何模式下都算「有新东西」，短信模式除外可自行决定）
        if (after > before && ExpressPrefs.remindEnabled()) {
            when (mode) {
                ExpressPrefs.REMIND_SMS_CHANGE -> Unit  // 短信模式只看短信，不看平台包裹
                else -> ExpressNotifier.notifyNewParcels(context, after - before)
            }
        }
    }

    /**
     * 保存「上次扫到的短信取件码指纹」，返回本次是否与上次不同。
     * 用途：REMIND_SMS_CHANGE 模式下，即使没有新增（同码改驿站/改时间）也提醒。
     */
    private fun rememberSmsFingerprint(context: Context, results: List<SmsPickupParseResult>): Boolean {
        val now = results.map { it.code + "|" + it.station }.sorted().joinToString(";")
        val prefs = context.getSharedPreferences("express_patrol", Context.MODE_PRIVATE)
        val last = prefs.getString("sms_fp", "").orEmpty()
        if (now == last) return false
        prefs.edit().putString("sms_fp", now).apply()
        return true
    }

    companion object {
        const val ACTION_PATROL = "com.haooz.chedule.ACTION_EXPRESS_PATROL"
    }
}

/** 快递巡检的调度（AlarmManager + 链式下次触发）。 */
object ExpressPatrol {

    private fun intervalMs(context: Context): Long =
        ExpressPrefs.patrolMinutes() * 60L * 1000L
    private const val REQUEST_CODE = 0x4559

    /** 开启/关闭巡检（开关在「我的 → 取件码提醒」）。 */
    fun setEnabled(context: Context, enabled: Boolean) {
        if (enabled) scheduleNext(context) else cancel(context)
    }

    /** 调度下一次巡检（幂等；已存在会覆盖）。 */
    fun scheduleNext(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pendingIntent(context)
        val triggerAt = System.currentTimeMillis() + intervalMs(context)
        // 用项目既有的非精准闹钟（精准闹钟权限不一定授予，且不必为快递要状态栏图标）
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31 && !alarm.canScheduleExactAlarms()) {
                alarm.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (_: SecurityException) {
            runCatching { alarm.set(AlarmManager.RTC_WAKEUP, triggerAt, pi) }
        }
    }

    fun cancel(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { alarm.cancel(pendingIntent(context)) }
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, ExpressPatrolReceiver::class.java).setAction(ExpressPatrolReceiver.ACTION_PATROL),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
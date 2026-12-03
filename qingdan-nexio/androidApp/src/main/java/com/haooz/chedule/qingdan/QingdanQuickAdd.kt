package com.haooz.chedule.qingdan

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import com.haooz.chedule.ui.activities.MainActivity

/**
 * 通知栏快捷添加（0.4.7）：两个系统入口共用同一条直达通道——
 * - 快捷设置磁贴 [QingdanQuickAddTileService]（独立文件）；
 * - 常驻通知（本文件）：开关在「清单设置」页，默认关。
 *
 * 落点与桌面小部件直达同一套机制：Intent 带 [MainActivity.EXTRA_MAIN_TAB]
 * 切到清单页 + [EXTRA_QD_QUICK_ADD] 区分模式，MainActivity 消费后写
 * 菜单桥（新建 → newTaskPending；语音 → voiceNewTaskPending），冷启动 /
 * 后台唤起落点一致。
 *
 * 与任务提醒严格隔离：独立 channel（[CHANNEL_ID]）、独立通知 id
 * （[NOTIFICATION_ID]）、独立 requestCode 段，互不覆盖。
 */
object QdQuickAdd {

    /** MainActivity 消费的模式 extra：[MODE_NEW] 新建 / [MODE_VOICE] 语音新建。 */
    const val EXTRA_QD_QUICK_ADD = "qingdan_quick_add"
    const val MODE_NEW = "new"
    const val MODE_VOICE = "voice"

    const val CHANNEL_ID = "qd_quick_add_v1"

    /** 常驻通知 id：与任务提醒的 hash 口径同源但键不同，永不撞车。 */
    val NOTIFICATION_ID: Int = "qd-notif|quickadd".hashCode()

    // PendingIntent 身份只看 requestCode + Intent 的过滤相等性（extras
    // 不算），三个入口必须用不同 requestCode，否则会互相顶掉。
    const val REQUEST_CONTENT = 4701
    const val REQUEST_VOICE = 4702
    const val REQUEST_TILE = 4703

    /** 直达 Intent：清单页 + 模式（新建 / 语音新建）。 */
    fun openIntent(context: Context, voice: Boolean): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_MAIN_TAB, 1)
            putExtra(EXTRA_QD_QUICK_ADD, if (voice) MODE_VOICE else MODE_NEW)
        }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "快捷添加",
                        // 常驻入口：最低重要性，不响铃不震动、不抢横幅
                        NotificationManager.IMPORTANCE_MIN,
                    ).apply {
                        description = "通知栏常驻的快速添加入口（可在清单设置里关闭）"
                        setShowBadge(false)
                    },
                )
            }
        }
    }

    /**
     * 按开关现状同步常驻通知：开 → 发/刷新；关 → 撤。
     * 调用时机：开关切换时、开机/应用更新后（BootReceiver）、每次打开
     * app 时（MainActivity）——被系统或用户清掉后，下次打开 app 补发。
     * 通知权限未授予时 notify 被系统静默丢弃（runCatching 兜底），
     * 授权后下次同步自然补上。
     */
    fun sync(context: Context) {
        val appContext = context.applicationContext
        if (!QdQuickAddSettings.enabled) {
            cancel(appContext)
            return
        }
        ensureChannel(appContext)
        val contentPi = PendingIntent.getActivity(
            appContext, REQUEST_CONTENT, openIntent(appContext, voice = false),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val voicePi = PendingIntent.getActivity(
            appContext, REQUEST_VOICE, openIntent(appContext, voice = true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qd_add)
            .setContentTitle("有事")
            .setContentText("点此快速添加任务")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOngoing(true)
            .setShowWhen(false)
            .setContentIntent(contentPi)
            .addAction(android.R.drawable.ic_btn_speak_now, "语音添加", voicePi)
            .build()
        runCatching {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
        }
    }

    fun cancel(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context.applicationContext)
                .cancel(NOTIFICATION_ID)
        }
    }
}

/** 通知栏快捷添加开关（默认关）：存 app_preferences，与任务提醒同文件不同键。 */
object QdQuickAddSettings {
    private const val KEY_ENABLED = "qingdan_quick_add_notif_enabled"

    var enabled: Boolean by mutableStateOf(false)
        private set

    fun load() {
        enabled = runCatching {
            AppStorage.store("app_preferences").getBoolean(KEY_ENABLED, false)
        }.getOrDefault(false)
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        runCatching {
            AppStorage.store("app_preferences").edit { putBoolean(KEY_ENABLED, value) }
        }
        QdQuickAdd.sync(context)
    }
}

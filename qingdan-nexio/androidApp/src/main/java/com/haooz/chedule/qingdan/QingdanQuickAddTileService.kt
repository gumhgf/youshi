package com.haooz.chedule.qingdan

import android.app.PendingIntent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.haooz.chedule.R

/**
 * 快捷设置磁贴「添加任务」（0.4.7）：点一下收起快捷面板并打开 app，
 * 直达清单页 + 新建编辑面板（落点经 [QdQuickAdd.openIntent] →
 * MainActivity 消费 extra 写菜单桥，与桌面小部件/常驻通知同一通道）。
 *
 * 磁贴需用户自己在快捷面板的编辑模式里把「添加任务」拖进来——这是
 * 系统规则，app 无法代加；清单设置页有文案提示。锁屏时走
 * [unlockAndRun]：先解锁再拉起，落点不变。
 */
class QingdanQuickAddTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let { tile ->
            tile.label = "添加任务"
            tile.contentDescription = "打开有事，新建任务"
            tile.icon = Icon.createWithResource(this, R.drawable.ic_qd_add)
            tile.state = Tile.STATE_ACTIVE
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val launch = {
            val intent = QdQuickAdd.openIntent(this, voice = false)
            if (Build.VERSION.SDK_INT >= 34) {
                // API 34 起 startActivityAndCollapse(Intent) 已废弃，用
                // PendingIntent 版（本 app targetSdk 37，必须走这条）
                val pi = PendingIntent.getActivity(
                    this, QdQuickAdd.REQUEST_TILE, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                runCatching { startActivityAndCollapse(pi) }
            } else {
                @Suppress("DEPRECATION")
                runCatching { startActivityAndCollapse(intent) }
            }
            Unit
        }
        if (isLocked) {
            unlockAndRun(launch)
        } else {
            launch()
        }
    }
}

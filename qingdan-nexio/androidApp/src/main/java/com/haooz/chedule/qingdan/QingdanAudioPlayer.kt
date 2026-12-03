package com.haooz.chedule.qingdan

import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 附件音频共享播放器（0.5.7，规格 §9.2）：原先播放逻辑是编辑页附件区
 * 私有（一台 MediaPlayer 轮流用、无进度无 seek），正文内嵌播放条也需要
 * 同一台——抽成类由 TaskEditSheet 作用域持有一份，附件区行与正文播放条
 * 共用：天然互斥（播新的自动停旧的）、进度同步。
 *
 * 状态即 Compose 状态，调用方直接读 [playingId]/[positionMs]/[durationMs]
 * 渲染；250ms 轮询更新进度（与录音计时同款先例）。[toggle] 返回 false =
 * 播放失败，调用方负责 toast。弹层作用域 DisposableEffect 里 [release]。
 */
class QdAudioPlayer(private val filesDir: File) {

    /** 正在播的附件 id，null = 没在播。 */
    var playingId by mutableStateOf<String?>(null)
        private set

    /** 当前播放位置（ms），轮询刷新。 */
    var positionMs by mutableLongStateOf(0L)
        private set

    /** 当前音频总时长（ms）；播放器读不到时回落附件记录的 durationMs。 */
    var durationMs by mutableLongStateOf(0L)
        private set

    private var player: MediaPlayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollJob: Job? = null

    /** 点正在播的 → 停；点别的 → 切过去播。文件坏/缺失返回 false。 */
    fun toggle(att: QdAttachment): Boolean {
        if (playingId == att.id) {
            stopInternal()
            return true
        }
        stopInternal()
        val mp = MediaPlayer()
        return runCatching {
            mp.setDataSource(File(filesDir, att.relPath).absolutePath)
            mp.setOnCompletionListener { stopInternal() }
            mp.prepare()
            mp.start()
            player = mp
            playingId = att.id
            durationMs = mp.duration.takeIf { it > 0 }?.toLong() ?: (att.durationMs ?: 0L)
            positionMs = 0L
            pollJob = scope.launch {
                while (true) {
                    positionMs = runCatching { mp.currentPosition }.getOrDefault(0).toLong()
                    delay(250)
                }
            }
            true
        }.getOrElse {
            runCatching { mp.release() }
            false
        }
    }

    /** 按毫秒 seek（只对正在播的那台有效），位置立即跟随。 */
    fun seekTo(ms: Long) {
        val mp = player ?: return
        val target = ms.coerceIn(0L, durationMs.coerceAtLeast(0L))
        runCatching {
            mp.seekTo(target.toInt())
            positionMs = target
        }
    }

    private fun stopInternal() {
        pollJob?.cancel()
        pollJob = null
        player?.let { runCatching { it.release() } }
        player = null
        playingId = null
        positionMs = 0L
        durationMs = 0L
    }

    /** 弹层销毁时调用：停播并取消轮询协程。 */
    fun release() {
        stopInternal()
        scope.cancel()
    }
}

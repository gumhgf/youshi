package com.haooz.chedule.qingdan

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.chedule.data.storage.AppStorage
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * 专注环境音（0.5.1）：无 / 白噪音 / 粉红噪音 / 雨声，全部程序化生成——
 * 启动时按类型合成一段 PCM 写进 AudioTrack 静态缓冲循环播放，不带任何
 * 音频资源文件、不联网。音量走系统媒体音量（USAGE_MEDIA），不申请权限。
 */

/** 环境音种类：key 落盘，label 界面文案。 */
enum class QdNoiseKind(val key: String, val label: String) {
    NONE("none", "无"),
    WHITE("white", "白噪音"),
    PINK("pink", "粉红噪音"),
    RAIN("rain", "雨声"),
    ;

    companion object {
        fun fromKey(key: String?): QdNoiseKind = entries.firstOrNull { it.key == key } ?: NONE
    }
}

/** 上次选择持久化（app_preferences，与其它清单设置同文件不同键），默认「无」。 */
object QdFocusNoiseSettings {
    private const val KEY = "qingdan_focus_noise"

    var kind: QdNoiseKind by mutableStateOf(QdNoiseKind.NONE)
        private set

    fun load() {
        kind = runCatching {
            QdNoiseKind.fromKey(AppStorage.store("app_preferences").getString(KEY, QdNoiseKind.NONE.key))
        }.getOrDefault(QdNoiseKind.NONE)
    }

    // 方法名不能叫 setKind：与 by mutableStateOf 属性的 JVM setter 撞签名
    fun updateKind(value: QdNoiseKind) {
        kind = value
        runCatching {
            AppStorage.store("app_preferences").edit { putString(KEY, value.key) }
        }
    }
}

/**
 * PCM 合成 + AudioTrack 循环播放。
 * - 白噪音：均匀随机；
 * - 粉红噪音：Paul Kellet 低通滤波组（一串一阶低通叠白噪音，频谱 ~1/f）；
 * - 雨声：两级一阶低通压掉高频的噪声 + 慢速幅度调制（涨落感），调制
 *   周期取缓冲时长的整分数，保证循环接缝处增益连续、不爆音。
 * 缓冲：白/粉红 4 秒，雨声 12 秒（调制需要更长的周期才听得出涨落）。
 */
class QdNoisePlayer {
    private var track: AudioTrack? = null
    private var current: QdNoiseKind = QdNoiseKind.NONE

    /** 开始/继续播放；种类变了才重建缓冲，同种类重复调 = 从暂停处继续。 */
    fun start(kind: QdNoiseKind) {
        if (kind == QdNoiseKind.NONE) {
            stop()
            return
        }
        if (track == null || current != kind) {
            releaseTrack()
            track = runCatching { buildTrack(kind) }.getOrNull()
            current = if (track != null) kind else QdNoiseKind.NONE
        }
        runCatching { track?.play() }
    }

    /** 暂停（保留缓冲与位置，继续时从原处接）。 */
    fun pause() {
        runCatching { track?.pause() }
    }

    /** 停止并释放（整轮完成/重置/离开页面走这里）。 */
    fun stop() {
        releaseTrack()
        current = QdNoiseKind.NONE
    }

    private fun releaseTrack() {
        track?.let { t ->
            runCatching { t.stop() }
            runCatching { t.release() }
        }
        track = null
    }

    private fun buildTrack(kind: QdNoiseKind): AudioTrack {
        val samples = synthesize(kind)
        val frames = samples.size
        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(frames * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        audioTrack.write(samples, 0, frames)
        audioTrack.setLoopPoints(0, frames, -1)
        return audioTrack
    }

    private fun synthesize(kind: QdNoiseKind): ShortArray {
        val seconds = if (kind == QdNoiseKind.RAIN) 12 else 4
        val total = SAMPLE_RATE * seconds
        val out = ShortArray(total)
        val random = Random(20251130L + kind.ordinal)
        when (kind) {
            QdNoiseKind.WHITE -> {
                for (i in 0 until total) {
                    out[i] = toShort((random.nextFloat() * 2f - 1f) * 0.30f)
                }
            }
            QdNoiseKind.PINK -> {
                // Paul Kellet 滤波器组：三节一阶低通 + 直通，输出约 ±1 量级
                var b0 = 0f
                var b1 = 0f
                var b2 = 0f
                for (i in 0 until total) {
                    val white = random.nextFloat() * 2f - 1f
                    b0 = 0.99765f * b0 + white * 0.0990460f
                    b1 = 0.96300f * b1 + white * 0.2965164f
                    b2 = 0.57000f * b2 + white * 0.0526913f
                    val pink = (b0 + b1 + b2 + white * 0.1848f) * 0.55f
                    out[i] = toShort(pink * 0.5f)
                }
            }
            QdNoiseKind.RAIN -> {
                // 两级低通（α 小 = 高频压得多）+ 增益慢调制：
                // 主涨落 3 个整周期 / 缓冲，细碎雨点感叠 23 个整周期的小幅起伏，
                // 两者都是整周期，接缝连续。
                var lp1 = 0f
                var lp2 = 0f
                for (i in 0 until total) {
                    val white = random.nextFloat() * 2f - 1f
                    lp1 += 0.16f * (white - lp1)
                    lp2 += 0.10f * (lp1 - lp2)
                    val t = i.toDouble() / total
                    val gain = 0.78 +
                        0.16 * sin(2.0 * PI * 3.0 * t) +
                        0.06 * sin(2.0 * PI * 23.0 * t + 1.3)
                    out[i] = toShort((lp2 * 3.2 * gain).toFloat() * 0.5f)
                }
            }
            QdNoiseKind.NONE -> Unit
        }
        return out
    }

    private fun toShort(v: Float): Short =
        (v.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()

    private companion object {
        const val SAMPLE_RATE = 22050
    }
}

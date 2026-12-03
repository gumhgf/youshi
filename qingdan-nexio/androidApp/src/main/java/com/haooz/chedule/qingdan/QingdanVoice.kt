package com.haooz.chedule.qingdan

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.result.contract.ActivityResultContract

/**
 * 语音添加（0.4.7）：走系统语音识别（[RecognizerIntent.ACTION_RECOGNIZE_SPEECH]）——
 * 识别界面与引擎都是系统的，app 只收一段文本，**不申请 RECORD_AUDIO**
 * （应用内录音附件走的是另一条 MediaRecorder 路径，互不影响）。
 *
 * 设备没有识别服务时 [QdSpeech.isAvailable] 为 false：入口只给 toast、
 * 不硬调（硬调会抛 ActivityNotFoundException）。可用性查询依赖
 * AndroidManifest 里的 `<queries>` 声明（Android 11+ 包可见性）。
 */
object QdSpeech {

    /** 识别提示文案：给用户一个可照读的句式示例（智能识别日期能接住）。 */
    const val PROMPT = "说出要添加的任务，比如：明天下午三点交报告"

    fun createIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(
            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
        )
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
        putExtra(RecognizerIntent.EXTRA_PROMPT, PROMPT)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }

    /** 本机有没有能处理语音识别的服务。 */
    fun isAvailable(context: Context): Boolean =
        runCatching { createIntent().resolveActivity(context.packageManager) != null }
            .getOrDefault(false)
}

/** 语音识别契约：返回第一条识别文本；取消 / 无结果 / 失败一律 null（静默）。 */
class QdSpeechContract : ActivityResultContract<Unit, String?>() {

    override fun createIntent(context: Context, input: Unit): Intent =
        QdSpeech.createIntent()

    override fun parseResult(resultCode: Int, intent: Intent?): String? {
        if (resultCode != Activity.RESULT_OK) return null
        return intent?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/**
 * 识别结果并入已有标题的规则（编辑页麦克风用）：标题为空直接填；
 * 非空时追加到末尾——中文识别结果天然连读、直接续写；仅当衔接处
 * 两侧都是 ASCII 字母/数字时补一个空格，防英文单词粘连。
 */
internal fun qdMergeSpeechTitle(existing: String, spoken: String): String {
    val base = existing.trimEnd()
    if (base.isEmpty()) return spoken
    val last = base.last()
    val first = spoken.first()
    val needSpace = last.code < 128 && first.code < 128 &&
        (last.isLetterOrDigit() && first.isLetterOrDigit())
    return base + (if (needSpace) " " else "") + spoken
}

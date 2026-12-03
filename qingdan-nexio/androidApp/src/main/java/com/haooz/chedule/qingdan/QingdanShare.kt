package com.haooz.chedule.qingdan

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 任务分享（0.4.4 补完批）：编辑页工具栏「分享」入口。
 *
 * - 文本：标题 / 日期（含时间、重复规则）/ 优先级 / 所属清单 / 备注
 *   （原样纯文本，Markdown 标记保留——发到别的 App 里多半能再渲染）/
 *   检查事项（☑/☐ 行），ACTION_SEND text/plain 走系统分享面板。
 * - 图片：Canvas 手绘卡片（不用离屏 Compose 捕获——无现成管线且易踩
 *   测量/绘制时机坑；StaticLayout 排版是稳妥路线）：清单色圆角卡面、
 *   标题、日期·优先级·清单 meta、备注前几行（先剥 Markdown 标记）、
 *   检查事项。PNG 落 cacheDir/share/（file_paths.xml 已含 cache-path
 *   share/），FileProvider 授权读后 ACTION_SEND image/png。
 *   任何一步失败 runCatching 兜底回落文本分享，调用方据返回值提示。
 */
/** 优先级文案（与编辑页 priorityButtonLabel 同口径）。 */
fun qdPriorityLabel(priority: Int): String = when (priority) {
    1 -> "低优先级"
    2 -> "中优先级"
    3 -> "高优先级"
    else -> "无优先级"
}

object QingdanShare {

    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日")

    fun dateLine(task: QdTask): String? {
        val date = task.dueDate ?: return null
        val sb = StringBuilder(date.format(DATE_FMT))
        task.dueTimeMinutes?.let { sb.append(" %02d:%02d".format(it / 60, it % 60)) }
        if (task.repeatRule.isNotEmpty()) sb.append(" · ").append(QdRepeat.label(task.repeatRule))
        return sb.toString()
    }

    fun buildText(task: QdTask, listName: String?): String {
        val sb = StringBuilder()
        sb.append(task.title.ifBlank { "（无标题）" })
        dateLine(task)?.let { sb.append('\n').append("📅 ").append(it) }
        if (task.priority > 0) {
            sb.append('\n').append("优先级：").append(qdPriorityLabel(task.priority))
        }
        listName?.takeIf { it.isNotBlank() }?.let {
            sb.append('\n').append("清单：").append(it)
        }
        if (task.note.isNotBlank()) {
            sb.append("\n\n").append(task.note.trim())
        }
        if (task.subtasks.isNotEmpty()) {
            sb.append("\n\n检查事项：")
            task.subtasks.forEach { sub ->
                sb.append('\n').append(if (sub.done) "☑ " else "☐ ").append(sub.title)
            }
        }
        return sb.toString()
    }

    fun shareText(context: Context, task: QdTask, listName: String?) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, buildText(task, listName))
            putExtra(Intent.EXTRA_SUBJECT, task.title)
        }
        context.startActivity(
            Intent.createChooser(intent, "分享任务").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** 生成分享图并拉起分享；失败返回 false（调用方回落文本分享）。 */
    fun shareImage(context: Context, task: QdTask, listName: String?): Boolean = runCatching {
        val bitmap = renderCard(task, listName)
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "task_share_${task.id.take(8)}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, buildText(task, listName))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, "分享任务图片")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        true
    }.getOrDefault(false)

    // ── Canvas 卡片绘制 ─────────────────────────────────────

    private fun renderCard(task: QdTask, listName: String?): Bitmap {
        val width = 1080
        val pad = 64f
        val contentWidth = width - (pad * 2).toInt()
        val accent = taskListAccent(task)
        val bg = 0xFFF7F5EF.toInt()
        val ink = 0xFF23211C.toInt()
        val subInk = 0xFF6E6A5E.toInt()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; textSize = 56f; isFakeBoldText = true
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subInk; textSize = 38f
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; textSize = 40f
        }
        val checkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; textSize = 40f
        }
        val checkDonePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subInk; textSize = 40f
        }

        fun layout(paint: TextPaint, text: String, maxLines: Int = Int.MAX_VALUE): StaticLayout {
            val full = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.18f)
                .setIncludePad(false)
                .build()
            if (full.lineCount <= maxLines) return full
            // 截到 maxLines 行并给最后一行留省略号
            val end = full.getLineEnd(maxLines - 1)
            val cut = text.substring(0, end).trimEnd().dropLast(1) + "…"
            return StaticLayout.Builder
                .obtain(cut, 0, cut.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.18f)
                .setIncludePad(false)
                .build()
        }

        val titleLayout = layout(titlePaint, task.title.ifBlank { "（无标题）" }, maxLines = 3)
        val metaParts = mutableListOf<String>()
        dateLine(task)?.let { metaParts += it }
        if (task.priority > 0) metaParts += "优先级 · ${qdPriorityLabel(task.priority)}"
        listName?.takeIf { it.isNotBlank() }?.let { metaParts += it }
        val metaLayout = if (metaParts.isEmpty()) null
        else layout(metaPaint, metaParts.joinToString("   "), maxLines = 2)
        val noteText = qdStripMarkdown(task.note).trim()
        val noteLayout = if (noteText.isEmpty()) null else layout(bodyPaint, noteText, maxLines = 6)
        val checkLayouts = task.subtasks.take(8).map { sub ->
            layout(if (sub.done) checkDonePaint else checkPaint, (if (sub.done) "☑ " else "☐ ") + sub.title, maxLines = 1)
        }
        val extraChecks = task.subtasks.size - checkLayouts.size

        var contentHeight = pad.toInt() + 14 + titleLayout.height
        metaLayout?.let { contentHeight += 22 + it.height }
        noteLayout?.let { contentHeight += 30 + it.height }
        if (checkLayouts.isNotEmpty()) {
            contentHeight += 34 + checkLayouts.sumOf { it.height + 10 }
            if (extraChecks > 0) contentHeight += 48
        }
        contentHeight += 56 // 底部品牌行
        val height = contentHeight + pad.toInt()

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(bg)
        // 顶部清单色条
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), 26f), 13f, 13f, barPaint)
        // 左侧清单色点 + 品牌
        var y = pad + 14f
        canvas.save()
        canvas.translate(pad, y)
        titleLayout.draw(canvas)
        canvas.restore()
        y += titleLayout.height
        metaLayout?.let {
            y += 22f
            canvas.save(); canvas.translate(pad, y); it.draw(canvas); canvas.restore()
            y += it.height
        }
        noteLayout?.let {
            y += 30f
            canvas.save(); canvas.translate(pad, y); it.draw(canvas); canvas.restore()
            y += it.height
        }
        if (checkLayouts.isNotEmpty()) {
            y += 34f
            checkLayouts.forEach { l ->
                canvas.save(); canvas.translate(pad, y); l.draw(canvas); canvas.restore()
                y += l.height + 10f
            }
            if (extraChecks > 0) {
                canvas.drawText("还有 $extraChecks 项…", pad, y + 36f, metaPaint)
                y += 48f
            }
        }
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subInk; textSize = 32f
        }
        canvas.drawText("有事", pad, height - pad + 8f, brandPaint)
        return bitmap
    }

    /** 卡片主色：用任务优先级色近似（清单色由调用方通过 listName 传递文案即可）。 */
    private fun taskListAccent(task: QdTask): Int = when (task.priority) {
        3 -> 0xFFE5484D.toInt()
        2 -> 0xFFF5A524.toInt()
        1 -> 0xFF3E9B4F.toInt()
        else -> 0xFF7FB69E.toInt()
    }
}

package com.haooz.chedule.qingdan

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.data.platform.showToast
import com.haooz.chedule.ui.components.text.material.Text
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 备注 Markdown 渲染（0.4.4 轻量版 → 0.5.7 增强，规格
 * qingdan-markdown-v057-spec.md）。不引第三方库、不碰 material3 组件：
 * 手写行级解析成块，再用项目自有 Text 组件 + AnnotatedString 渲染。
 * 路线裁决（规格 §3）：Markwon 是 TextView 体系、mikepenz 库拖
 * material3，皆不合本工程红线；痛点在写作体验（工具栏）不在解析内核，
 * 故扩展手写解析器。解析保持「文本 → List<MdBlock> → 渲染」三段，
 * 将来换 AST 解析只动第一段。
 *
 * 块级：标题 # ~ ######、围栏代码块、表格、附件引用独占行
 * `![名](qdatt:<id>)`、任务/无序/有序列表（缩进 ≤3 级）、引用
 * （连续行合并）、分割线、段落。
 * 行内：`代码`、**加粗**、*斜体*、~~删除线~~、==高亮==、<u>下划线</u>、
 * [文案](链接) 与裸 URL（0.5.7 起可点，只放行 http/https/mailto）、
 * 行内附件形态降级为 [附件] 占位片。
 */

// ── 附件文件工具（0.5.7 从 TaskEditSheet 迁来共享：正文内嵌渲染也要用）──

fun qdFormatFileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
}

fun qdFormatDuration(ms: Long): String {
    val totalSec = ms / 1000
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

fun qdDecodeSampled(file: File, maxSize: Int): Bitmap? = runCatching {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) sample *= 2
    android.graphics.BitmapFactory.decodeFile(
        file.absolutePath,
        android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
    )
}.getOrNull()

// ── 块模型与解析 ─────────────────────────────────────────

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Bullet(
        val text: String,
        val taskState: Boolean?,
        val level: Int,
        /** 任务项在源文本中的行号（0 基）；非任务项为 -1。预览态勾选靠它回写。 */
        val lineIndex: Int = -1,
    ) : MdBlock
    data class Numbered(val index: String, val text: String, val level: Int) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class CodeBlock(val lines: List<String>) : MdBlock
    data class Table(
        val headers: List<String>,
        val aligns: List<TextAlign>,
        val rows: List<List<String>>,
    ) : MdBlock
    data class AttachmentRef(val id: String, val alt: String) : MdBlock
    data object Divider : MdBlock
}

private val TASK_LINE = Regex("""^[-*+]\s+\[( |x|X)]\s+(.*)$""")
private val BULLET_LINE = Regex("""^[-*+]\s+(.*)$""")
private val NUMBERED_LINE = Regex("""^(\d{1,3})[.)]\s+(.*)$""")
private val HEADING_LINE = Regex("""^(#{1,6})\s+(.*)$""")
private val DIVIDER_LINE = Regex("""^\s*(-{3,}|\*{3,}|_{3,})\s*$""")
private val ATTACHMENT_LINE = Regex("""^!\[([^\]]*)\]\(qdatt:([A-Za-z0-9\-_]+)\)$""")
private val ATTACHMENT_INLINE = Regex("""!\[([^\]]*)\]\(qdatt:([A-Za-z0-9\-_]+)\)""")
private val BARE_URL = Regex("""https?://[^\s<>"'）】」』，。、；：？！…]+""")

private fun splitTableRow(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

private fun isTableSeparator(line: String): Boolean {
    val core = line.trim().trim('|')
    return core.isNotEmpty() && core.contains('-') && core.all { it in "|-: " }
}

private fun parseTableAligns(separator: String, count: Int): List<TextAlign> {
    val cells = splitTableRow(separator)
    return List(count) { i ->
        val cell = cells.getOrNull(i).orEmpty()
        when {
            cell.startsWith(":") && cell.endsWith(":") -> TextAlign.Center
            cell.endsWith(":") -> TextAlign.End
            else -> TextAlign.Start
        }
    }
}

private fun parseMarkdown(text: String): List<MdBlock> {
    val blocks = mutableListOf<MdBlock>()
    val paragraph = StringBuilder()
    val quote = StringBuilder()
    fun flushParagraph() {
        if (paragraph.isNotBlank()) blocks += MdBlock.Paragraph(paragraph.toString().trim())
        paragraph.clear()
    }
    fun flushQuote() {
        if (quote.isNotBlank()) blocks += MdBlock.Quote(quote.toString().trim())
        quote.clear()
    }
    fun flushAll() {
        flushParagraph()
        flushQuote()
    }
    val lines = text.lines()
    var inFence = false
    val fenceLines = mutableListOf<String>()
    var i = 0
    while (i < lines.size) {
        val raw = lines[i].trimEnd()
        val trimmed = raw.trim()
        if (inFence) {
            if (trimmed.startsWith("```")) {
                blocks += MdBlock.CodeBlock(fenceLines.toList())
                fenceLines.clear()
                inFence = false
            } else {
                fenceLines += raw
            }
            i++
            continue
        }
        if (trimmed.startsWith("```")) {
            flushAll()
            inFence = true
            i++
            continue
        }
        // 附件引用独占行：判定排在所有块判定之前（规格 §7.1）
        val attachment = ATTACHMENT_LINE.matchEntire(trimmed)
        if (attachment != null) {
            flushAll()
            blocks += MdBlock.AttachmentRef(attachment.groupValues[2], attachment.groupValues[1])
            i++
            continue
        }
        // 表格：本行以 | 开头且下一行是分隔行才成表（普通 | 开头句子不成表）
        if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
            flushAll()
            val headers = splitTableRow(trimmed)
            val aligns = parseTableAligns(lines[i + 1], headers.size)
            val rows = mutableListOf<List<String>>()
            i += 2
            while (i < lines.size) {
                val rowLine = lines[i].trim()
                if (rowLine.startsWith("|") && rowLine.isNotBlank()) {
                    rows += splitTableRow(rowLine)
                    i++
                } else {
                    break
                }
            }
            blocks += MdBlock.Table(headers, aligns, rows)
            continue
        }
        val level = (raw.takeWhile { it == ' ' }.length / 2).coerceIn(0, 2)
        val task = TASK_LINE.matchEntire(trimmed)
        val heading = HEADING_LINE.matchEntire(trimmed)
        when {
            trimmed.isEmpty() -> flushAll()
            DIVIDER_LINE.matches(raw) -> {
                flushAll()
                blocks += MdBlock.Divider
            }
            heading != null -> {
                flushAll()
                blocks += MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2])
            }
            task != null -> {
                flushAll()
                blocks += MdBlock.Bullet(
                    text = task.groupValues[2],
                    taskState = task.groupValues[1].lowercase() == "x",
                    level = level,
                    lineIndex = i,
                )
            }
            trimmed.startsWith("> ") || trimmed == ">" -> {
                flushParagraph()
                if (quote.isNotEmpty()) quote.append('\n')
                quote.append(trimmed.removePrefix(">").trim())
            }
            BULLET_LINE.matchEntire(trimmed) != null -> {
                flushAll()
                val m = BULLET_LINE.matchEntire(trimmed)!!
                blocks += MdBlock.Bullet(m.groupValues[1], null, level)
            }
            NUMBERED_LINE.matchEntire(trimmed) != null -> {
                flushAll()
                val m = NUMBERED_LINE.matchEntire(trimmed)!!
                blocks += MdBlock.Numbered(m.groupValues[1], m.groupValues[2], level)
            }
            else -> {
                flushQuote()
                if (paragraph.isNotEmpty()) paragraph.append('\n')
                paragraph.append(trimmed)
            }
        }
        i++
    }
    if (inFence) blocks += MdBlock.CodeBlock(fenceLines.toList())
    flushAll()
    return blocks
}

// ── 行内解析 ─────────────────────────────────────────────

/** 行内渲染要用的色板（玻璃/极简在组合期各取一套，解析只认色值）。 */
private class MdInlineColors(
    val link: Color,
    val codeBg: Color,
    val variant: Color,
    val highlightBg: Color,
    val highlightFg: Color,
    val attachChipBg: Color,
)

private fun linkSchemeAllowed(url: String): Boolean =
    url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mailto:")

/** 剥掉裸 URL 尾巴上属于句子标点的字符（括号按配平剥）。 */
private fun trimUrlTail(url: String): String {
    var u = url
    while (u.isNotEmpty() && u.last() in ".,;:!?") u = u.dropLast(1)
    while (u.endsWith(")") && u.count { it == ')' } > u.count { it == '(' }) u = u.dropLast(1)
    while (u.endsWith("]") && u.count { it == ']' } > u.count { it == '[' }) u = u.dropLast(1)
    return u
}

private fun AnnotatedString.Builder.appendLink(url: String, label: String, colors: MdInlineColors) {
    if (linkSchemeAllowed(url)) {
        // 框架 BasicText 自动处理 LinkAnnotation 点击（经 LocalUriHandler
        // 开浏览器），不需要给 Text 加 onClick（规格 §9.1）。
        withLink(
            LinkAnnotation.Url(
                url,
                TextLinkStyles(
                    SpanStyle(
                        color = colors.link,
                        textDecoration = TextDecoration.Underline,
                    ),
                ),
            ),
        ) { append(label) }
    } else {
        withStyle(
            SpanStyle(color = colors.link, textDecoration = TextDecoration.Underline),
        ) { append(label) }
    }
}

/** 行内标记 → AnnotatedString。判定顺序见规格 §5.1，旧语法命中不得被新分支吞掉。 */
private fun inlineAnnotated(text: String, colors: MdInlineColors): AnnotatedString =
    buildAnnotatedString {
        var i = 0
        val n = text.length
        while (i < n) {
            when {
                // `代码`
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i) {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = colors.codeBg,
                                fontSize = 13.sp,
                            ),
                        ) { append(text.substring(i + 1, end)) }
                        i = end + 1
                    } else {
                        append(text[i]); i++
                    }
                }
                // 行内附件形态（没独占一行）：降级为 [附件] 占位片（规格 §7.1）
                text[i] == '!' -> {
                    val m = ATTACHMENT_INLINE.find(text, i)
                    if (m != null && m.range.first == i) {
                        withStyle(SpanStyle(background = colors.attachChipBg)) { append("[附件]") }
                        i = m.range.last + 1
                    } else {
                        append(text[i]); i++
                    }
                }
                // **加粗**
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 1) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(inlineAnnotated(text.substring(i + 2, end), colors))
                        }
                        i = end + 2
                    } else {
                        append(text[i]); i++
                    }
                }
                // ~~删除线~~
                text.startsWith("~~", i) -> {
                    val end = text.indexOf("~~", i + 2)
                    if (end > i + 1) {
                        withStyle(
                            SpanStyle(
                                color = colors.variant,
                                textDecoration = TextDecoration.LineThrough,
                            ),
                        ) { append(inlineAnnotated(text.substring(i + 2, end), colors)) }
                        i = end + 2
                    } else {
                        append(text[i]); i++
                    }
                }
                // ==高亮==
                text.startsWith("==", i) -> {
                    val end = text.indexOf("==", i + 2)
                    if (end > i + 1) {
                        withStyle(
                            SpanStyle(background = colors.highlightBg, color = colors.highlightFg),
                        ) { append(inlineAnnotated(text.substring(i + 2, end), colors)) }
                        i = end + 2
                    } else {
                        append(text[i]); i++
                    }
                }
                // *斜体*
                text[i] == '*' && (i + 1 >= n || text[i + 1] != '*') -> {
                    val end = text.indexOf('*', i + 1)
                    if (end > i) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(text.substring(i + 1, end))
                        }
                        i = end + 1
                    } else {
                        append(text[i]); i++
                    }
                }
                // <u>下划线</u>（HTML-lite 子集，只认这一个标签）
                text.startsWith("<u>", i) -> {
                    val end = text.indexOf("</u>", i + 3)
                    if (end > i + 2) {
                        withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                            append(inlineAnnotated(text.substring(i + 3, end), colors))
                        }
                        i = end + 4
                    } else {
                        append(text[i]); i++
                    }
                }
                // [文案](链接)：0.5.7 起可点（scheme 白名单外只着色）
                text[i] == '[' -> {
                    val close = text.indexOf(']', i + 1)
                    val paren = if (close in 0 until n - 1 && text[close + 1] == '(') {
                        text.indexOf(')', close + 2)
                    } else -1
                    if (close > i && paren > close) {
                        appendLink(
                            text.substring(close + 2, paren),
                            text.substring(i + 1, close),
                            colors,
                        )
                        i = paren + 1
                    } else {
                        append(text[i]); i++
                    }
                }
                // 裸 URL 自动链接
                text.startsWith("http://", i) || text.startsWith("https://", i) -> {
                    val m = BARE_URL.find(text, i)
                    if (m != null && m.range.first == i) {
                        val url = trimUrlTail(m.value)
                        if (url.length > "https://".length) {
                            appendLink(url, url, colors)
                            i += url.length
                        } else {
                            append(text[i]); i++
                        }
                    } else {
                        append(text[i]); i++
                    }
                }
                else -> {
                    append(text[i]); i++
                }
            }
        }
    }

/** 剥掉标记符号的纯文本（卡片摘要、分享图片里的备注行用；与解析器同步维护）。 */
fun qdStripMarkdown(text: String): String {
    // 先标出表格行（表头/分隔/数据行），主循环按标记处理
    val rawLines = text.lines()
    val tableRows = mutableSetOf<Int>()
    for (idx in rawLines.indices) {
        if (rawLines[idx].trim().startsWith("|") &&
            idx + 1 < rawLines.size && isTableSeparator(rawLines[idx + 1])
        ) {
            tableRows += idx
            tableRows += idx + 1
            var j = idx + 2
            while (j < rawLines.size && rawLines[j].trim().startsWith("|")) {
                tableRows += j
                j++
            }
        }
    }
    val out = StringBuilder()
    fun emit(line: String) {
        if (line.isEmpty()) return
        if (out.isNotEmpty()) out.append('\n')
        out.append(line)
    }
    var inFence = false
    rawLines.forEachIndexed { idx, raw ->
        val trimmed = raw.trim()
        if (trimmed.startsWith("```")) {
            inFence = !inFence
            return@forEachIndexed
        }
        if (inFence) {
            emit(trimmed)
            return@forEachIndexed
        }
        if (DIVIDER_LINE.matches(trimmed)) return@forEachIndexed
        ATTACHMENT_LINE.matchEntire(trimmed)?.let {
            emit("[附件：${it.groupValues[1]}]")
            return@forEachIndexed
        }
        if (idx in tableRows) {
            if (!isTableSeparator(trimmed)) emit(splitTableRow(trimmed).joinToString("  "))
            return@forEachIndexed
        }
        var line = trimmed
        HEADING_LINE.matchEntire(line)?.let { line = it.groupValues[2] }
        TASK_LINE.matchEntire(line)?.let {
            line = (if (it.groupValues[1].lowercase() == "x") "☑ " else "☐ ") + it.groupValues[2]
        }
        if (line.startsWith(">")) line = line.removePrefix(">").trim()
        line = line
            .replace(ATTACHMENT_INLINE) { "[附件：${it.groupValues[1]}]" }
            .replace(Regex("""!\[([^\]]*)]\([^)]*\)"""), "$1")
            .replace(Regex("""\[([^\]]*)]\([^)]*\)"""), "$1")
            .replace("**", "")
            .replace("~~", "")
            .replace("==", "")
            .replace("<u>", "")
            .replace("</u>", "")
            .replace("`", "")
            .replace(Regex("""(?<!\w)\*(?=\S)"""), "")
        emit(line)
    }
    return out.toString()
}

// ── 渲染 ─────────────────────────────────────────────────

@Composable
fun QingdanMarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    attachments: List<QdAttachment> = emptyList(),
    filesDir: File? = null,
    audioPlayer: QdAudioPlayer? = null,
    onOpenImage: ((QdAttachment) -> Unit)? = null,
    onOpenFile: ((QdAttachment) -> Unit)? = null,
    /** 正文字号。编辑页传 15sp 与编辑态输入框一致（0.6.9）；默认 14sp 保持既有调用点不变。 */
    bodyFontSize: TextUnit = 14.sp,
    /** 任务项（- [ ] / - [x]）勾选回调，参数为源文本行号；为 null 时不可点。 */
    onToggleTask: ((Int) -> Unit)? = null,
) {
    // 正文按 bodyFontSize 缩放：标题、引用、列表都随之同比，避免两态字号不一
    val fs = bodyFontSize
    fun sz(base: TextUnit): TextUnit = (fs.value / 14f * base.value).sp
    val scheme = NexioTheme.colorScheme
    val minimal = qdMinimal()
    val pal = rememberQdMinimalPalette()
    // 性能：配色与解析结果都只跟输入有关，remember 后避免每帧重建——
    // parseMarkdown 是逐行正则扫描，长备注（几百行）在预览态每帧重解析会明显掉帧。
    val colors = remember(scheme, minimal, pal) {
        MdInlineColors(
            link = scheme.primary,
            codeBg = scheme.surfaceVariant,
            variant = scheme.onSurfaceVariant,
            highlightBg = if (minimal) pal.ink else scheme.primary.copy(alpha = 0.35f),
            highlightFg = if (minimal) pal.bg else scheme.onSurface,
            attachChipBg = scheme.primary.copy(alpha = 0.12f),
        )
    }
    val blocks = remember(text) { parseMarkdown(text) }
    val tableScrollState = rememberScrollState()
    Column(modifier = modifier) {
        blocks.forEachIndexed { index, block ->
            val topGap = if (index == 0) 0.dp else 6.dp
            when (block) {
                is MdBlock.Heading -> Text(
                    text = inlineAnnotated(block.text, colors),
                    fontSize = sz(
                        when (block.level) {
                            1 -> 19.sp
                            2 -> 17.sp
                            3 -> 15.sp
                            4 -> 14.sp
                            5 -> 13.5.sp
                            else -> 13.sp
                        },
                    ),
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    modifier = Modifier.padding(top = topGap),
                )
                is MdBlock.Paragraph -> Text(
                    text = inlineAnnotated(block.text, colors),
                    fontSize = fs,
                    color = scheme.onSurface,
                    modifier = Modifier.padding(top = topGap),
                )
                is MdBlock.Bullet -> Row(
                    Modifier.padding(top = topGap, start = (block.level * 16).dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    val isTask = block.taskState != null
                    val checked = block.taskState == true
                    // 任务项：真复选框（22dp 方框 + 勾），整块命中区 40dp；
                    // 普通项目符号保持原来的「•」小点。
                    if (isTask) {
                        val boxColor = if (checked) scheme.primary else scheme.outline
                        val checkColor = scheme.onPrimary
                        val canToggle = onToggleTask != null && block.lineIndex >= 0
                        // 复选框与项目符号同宽 22dp，不再用 40dp 命中盒——旧版会
                        // 把正文右挤约 20dp、把单行任务行撑到 40dp 高，与普通
                        // 项目符号（• 宽 22dp）对不齐（用户反馈大小/位置不对）。
                        Box(
                            Modifier
                                .width(22.dp)
                                .height(22.dp)
                                .then(
                                    if (canToggle) {
                                        Modifier.clickable { onToggleTask?.invoke(block.lineIndex) }
                                    } else {
                                        Modifier
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(19.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .then(
                                        if (checked) {
                                            Modifier.background(scheme.primary)
                                        } else {
                                            Modifier.border(1.5.dp, boxColor, RoundedCornerShape(5.dp))
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (checked) {
                                    Canvas(Modifier.size(12.dp)) {
                                        val w = size.width
                                        val h = size.height
                                        val path = androidx.compose.ui.graphics.Path().apply {
                                            moveTo(w * 0.16f, h * 0.52f)
                                            lineTo(w * 0.42f, h * 0.78f)
                                            lineTo(w * 0.86f, h * 0.24f)
                                        }
                                        drawPath(
                                            path = path,
                                            color = checkColor,
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                                width = w * 0.16f,
                                                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                                join = androidx.compose.ui.graphics.StrokeJoin.Round,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "•",
                            fontSize = fs,
                            color = scheme.primary,
                            modifier = Modifier.width(22.dp),
                        )
                    }
                    Text(
                        text = inlineAnnotated(block.text, colors),
                        fontSize = fs,
                        color = if (checked) scheme.onSurfaceVariant else scheme.onSurface,
                        textDecoration = if (checked) TextDecoration.LineThrough else null,
                        modifier = Modifier
                            .padding(start = if (isTask) 2.dp else 0.dp)
                            .weight(1f),
                    )
                }
                is MdBlock.Numbered -> Row(
                    Modifier.padding(top = topGap, start = (block.level * 16).dp),
                ) {
                    Text(
                        text = "${block.index}.",
                        fontSize = fs,
                        color = scheme.primary,
                        modifier = Modifier.width(22.dp),
                    )
                    Text(
                        text = inlineAnnotated(block.text, colors),
                        fontSize = fs,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                is MdBlock.Quote -> Row(
                    Modifier
                        .padding(top = topGap)
                        .height(IntrinsicSize.Max),
                ) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(scheme.primary.copy(alpha = 0.55f), RoundedCornerShape(2.dp)),
                    )
                    Text(
                        text = inlineAnnotated(block.text, colors),
                        fontSize = fs,
                        fontStyle = FontStyle.Italic,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp).weight(1f),
                    )
                }
                is MdBlock.CodeBlock -> Box(
                    Modifier
                        .padding(top = topGap)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(if (minimal) qdMinimalCorner() else 10.dp))
                        .then(
                            if (minimal) {
                                Modifier.border(
                                    1.dp,
                                    pal.hairline,
                                    RoundedCornerShape(qdMinimalCorner()),
                                )
                            } else {
                                Modifier.background(scheme.surfaceContainerHigh)
                            },
                        )
                        .padding(10.dp),
                ) {
                    Text(
                        text = block.lines.joinToString("\n"),
                        fontSize = sz(13.sp),
                        lineHeight = 18.sp,
                        fontFamily = FontFamily.Monospace,
                        color = scheme.onSurface,
                    )
                }
                is MdBlock.Table -> MdTableBlock(
                    block = block,
                    colors = colors,
                    minimal = minimal,
                    scrollState = tableScrollState,
                    modifier = Modifier.padding(top = topGap),
                )
                is MdBlock.AttachmentRef -> {
                    val att = attachments.firstOrNull { it.id == block.id }
                    Box(Modifier.padding(top = topGap)) {
                        when {
                            att == null || filesDir == null ->
                                MdAttachmentUnavailable(block.alt)
                            att.kind == "image" ->
                                MdAttachmentImage(att, filesDir, onOpenImage)
                            att.kind == "audio" && audioPlayer != null ->
                                QdAudioBar(att, audioPlayer)
                            else ->
                                MdAttachmentFileCard(att, onOpenFile)
                        }
                    }
                }
                MdBlock.Divider -> Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = topGap + 2.dp, bottom = 2.dp)
                        .height(1.dp)
                        .background(scheme.outline.copy(alpha = 0.4f)),
                )
            }
        }
    }
}

@Composable
private fun MdTableBlock(
    block: MdBlock.Table,
    colors: MdInlineColors,
    minimal: Boolean,
    scrollState: androidx.compose.foundation.ScrollState,
    modifier: Modifier = Modifier,
) {
    val pal = rememberQdMinimalPalette()
    val colCount = maxOf(block.headers.size, block.rows.maxOfOrNull { it.size } ?: 0)
    if (colCount == 0) return
    val scrollable = colCount > 4
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (minimal) {
                    Modifier
                        .border(1.dp, pal.hairline, RoundedCornerShape(qdMinimalCorner()))
                        .clip(RoundedCornerShape(qdMinimalCorner()))
                } else {
                    Modifier
                },
            )
            .then(if (scrollable) Modifier.horizontalScroll(scrollState) else Modifier),
    ) {
        MdTableRow(
            cells = block.headers,
            colCount = colCount,
            aligns = block.aligns,
            header = true,
            lastRow = block.rows.isEmpty(),
            scrollable = scrollable,
            minimal = minimal,
            colors = colors,
        )
        block.rows.forEachIndexed { r, row ->
            MdTableRow(
                cells = row,
                colCount = colCount,
                aligns = block.aligns,
                header = false,
                lastRow = r == block.rows.lastIndex,
                scrollable = scrollable,
                minimal = minimal,
                colors = colors,
            )
        }
    }
}

@Composable
private fun MdTableRow(
    cells: List<String>,
    colCount: Int,
    aligns: List<TextAlign>,
    header: Boolean,
    lastRow: Boolean,
    scrollable: Boolean,
    minimal: Boolean,
    colors: MdInlineColors,
) {
    val scheme = NexioTheme.colorScheme
    val pal = rememberQdMinimalPalette()
    val lineColor = if (minimal) pal.hairline else scheme.outline.copy(alpha = 0.3f)
    val lineWidth = if (minimal) 1.dp else 0.5.dp
    Row(if (scrollable) Modifier else Modifier.fillMaxWidth()) {
        for (col in 0 until colCount) {
            val align = aligns.getOrElse(col) { TextAlign.Start }
            Box(
                (if (scrollable) Modifier.width(96.dp) else Modifier.weight(1f))
                    .then(
                        when {
                            header && minimal -> Modifier.background(pal.ink)
                            header -> Modifier.background(scheme.surfaceContainerHigh)
                            else -> Modifier
                        },
                    )
                    .drawWithContent {
                        drawContent()
                        // 网格线：每格只画右线与下线，外框由容器边框补齐，
                        // 保证单线不重（极简全网格；玻璃只留下线 = 行间线）
                        if (!lastRow) {
                            val y = size.height - lineWidth.toPx() / 2f
                            drawLine(
                                lineColor,
                                Offset(0f, y),
                                Offset(size.width, y),
                                lineWidth.toPx(),
                            )
                        }
                        if (minimal && col < colCount - 1) {
                            val x = size.width - lineWidth.toPx() / 2f
                            drawLine(
                                lineColor,
                                Offset(x, 0f),
                                Offset(x, size.height),
                                lineWidth.toPx(),
                            )
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(
                    text = inlineAnnotated(cells.getOrElse(col) { "" }, colors),
                    fontSize = 13.sp,
                    fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
                    textAlign = align,
                    color = if (header && minimal) pal.bg else scheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 附件引用降级块（规格 §7.4）：查无此 id / 文件丢失时显示，不动原文。 */
@Composable
private fun MdAttachmentUnavailable(alt: String) {
    val scheme = NexioTheme.colorScheme
    val minimal = qdMinimal()
    val pal = rememberQdMinimalPalette()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (minimal) qdMinimalCorner() else 10.dp))
            .then(
                if (minimal) {
                    Modifier.border(1.dp, pal.hairline, RoundedCornerShape(qdMinimalCorner()))
                } else {
                    Modifier.background(scheme.surfaceContainerHigh)
                },
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("✕", fontSize = 12.sp, color = scheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(
            if (alt.isBlank()) "附件不可用" else "附件不可用 · $alt",
            fontSize = 13.sp,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** 内嵌图片（规格 §7.3）：全宽、按位图比例、高 ≤360dp，点按全屏。 */
@Composable
private fun MdAttachmentImage(
    att: QdAttachment,
    filesDir: File,
    onOpen: ((QdAttachment) -> Unit)?,
) {
    val scheme = NexioTheme.colorScheme
    val minimal = qdMinimal()
    val pal = rememberQdMinimalPalette()
    var bmp by remember(att.id) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(att.id) { mutableStateOf(false) }
    LaunchedEffect(att.id) {
        val decoded = withContext(Dispatchers.IO) {
            qdDecodeSampled(File(filesDir, att.relPath), 1080)
        }
        if (decoded == null) failed = true else bmp = decoded
    }
    if (failed) {
        MdAttachmentUnavailable(att.displayName)
        return
    }
    val bitmap = bmp
    val shape = RoundedCornerShape(if (minimal) qdMinimalCorner() else 12.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp)
            .then(
                if (bitmap != null) {
                    Modifier.aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
                } else {
                    Modifier.aspectRatio(16f / 9f)
                },
            )
            .clip(shape)
            .then(
                if (minimal) Modifier.border(1.dp, pal.hairline, shape)
                else Modifier.background(scheme.surfaceContainerHigh),
            )
            .then(
                if (onOpen != null && bitmap != null) {
                    Modifier.clickable { onOpen(att) }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = att.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text("图", fontSize = 13.sp, color = scheme.onSurfaceVariant)
        }
    }
}

/** 内嵌文件卡（规格 §7.3）：字标 + 显示名 + 大小，点按走系统打开。 */
@Composable
private fun MdAttachmentFileCard(att: QdAttachment, onOpen: ((QdAttachment) -> Unit)?) {
    val scheme = NexioTheme.colorScheme
    val minimal = qdMinimal()
    val pal = rememberQdMinimalPalette()
    val shape = RoundedCornerShape(if (minimal) qdMinimalCorner() else 12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (minimal) Modifier.border(1.dp, pal.hairline, shape)
                else Modifier.background(scheme.surfaceContainerHigh),
            )
            .then(if (onOpen != null) Modifier.clickable { onOpen(att) } else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(scheme.surface),
            contentAlignment = Alignment.Center,
        ) { Text("文", fontSize = 13.sp, color = scheme.onSurfaceVariant) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(att.displayName, fontSize = 13.5.sp, color = scheme.onSurface, maxLines = 1)
            Text(
                qdFormatFileSize(att.sizeBytes),
                fontSize = 11.5.sp,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 内嵌音频播放条（规格 §7.3）：40dp 圆形播放钮 + 可点按 seek 的进度轨 +
 * 当前/总时长。状态全部来自共享 [QdAudioPlayer]，与附件区行互斥同步。
 */
@Composable
fun QdAudioBar(att: QdAttachment, player: QdAudioPlayer) {
    val scheme = NexioTheme.colorScheme
    val minimal = qdMinimal()
    val pal = rememberQdMinimalPalette()
    val playing = player.playingId == att.id
    val duration = if (playing && player.durationMs > 0) player.durationMs else (att.durationMs ?: 0L)
    val position = if (playing) player.positionMs else 0L
    val shape = RoundedCornerShape(if (minimal) qdMinimalCorner() else 12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .then(
                if (minimal) Modifier.border(1.dp, pal.hairline, shape)
                else Modifier.background(scheme.surfaceContainerHigh),
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (playing) scheme.primary else scheme.surface)
                .clickable { if (!player.toggle(att)) showToast("播放失败", false) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (playing) "⏸" else "▶",
                fontSize = 14.sp,
                color = if (playing) scheme.onPrimary else scheme.onSurface,
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .weight(1f)
                .height(20.dp)
                .pointerInput(att.id, duration) {
                    detectTapGestures { offset ->
                        if (playing && duration > 0 && size.width > 0) {
                            player.seekTo((offset.x / size.width * duration).toLong())
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(scheme.outline.copy(alpha = 0.3f)),
            )
            if (duration > 0 && position > 0) {
                Box(
                    Modifier
                        .fillMaxWidth((position.toFloat() / duration.toFloat()).coerceIn(0f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (minimal) pal.ink else scheme.primary),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "${qdFormatDuration(position)}/${qdFormatDuration(duration)}",
            fontSize = 12.sp,
            color = scheme.onSurfaceVariant,
        )
    }
}

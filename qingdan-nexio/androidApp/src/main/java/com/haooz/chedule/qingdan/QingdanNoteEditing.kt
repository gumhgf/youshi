package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.material.Text

/**
 * 备注 Markdown 编辑层（0.5.7，规格 §4）：工具栏的全部动作都是对
 * [TextFieldValue] 的纯函数变换——UI 只负责调用并回写状态，便于逐钮自查。
 *
 * 口径总则：
 * - 包裹类：有选区 → 选区两侧加标记、选区仍罩住原文；无选区 → 插入成对
 *   标记、光标落在中间。
 * - 行/块类：作用于选区触及的全部行（选区为空 = 光标行）；切换语义 =
 *   受影响的非空行全有此前缀 → 全去掉，否则补齐。变换后选区按每行
 *   前缀的增删量平移，不丢选区。
 * - 标题只作用光标行，循环 无 → # → ## → ### → 无。
 * - 存盘口径不变：备注仍是纯文本，buildCurrentTask 取 text.trim()。
 */

// ── 基础工具 ─────────────────────────────────────────────

private fun qdLineStarts(text: String): List<Int> {
    val starts = mutableListOf(0)
    text.forEachIndexed { i, c -> if (c == '\n') starts += i + 1 }
    return starts
}

private fun qdLineIndex(starts: List<Int>, offset: Int): Int {
    var idx = 0
    for (i in starts.indices) {
        if (starts[i] <= offset) idx = i else break
    }
    return idx
}

/** 选区触及的最后一行：选区末尾恰落在某行行首（且非空选区）时不算触及该行。 */
private fun TextFieldValue.qdTouchedLines(starts: List<Int>): IntRange {
    val s = selection.start
    val e = selection.end
    val first = qdLineIndex(starts, s)
    var last = qdLineIndex(starts, e)
    if (e > s && last > first && e == starts[last]) last--
    return first..last
}

private val TextFieldValue.selectionStartLine: Int
    get() = qdLineIndex(qdLineStarts(text), selection.start)

/**
 * 按行前缀编辑重建文本并平移选区。[edits]：行号 → (删掉的前缀长度, 新前缀)。
 * 光标列 ≤ 删除长度时落到新前缀之后，否则按增量平移。
 */
private fun TextFieldValue.qdApplyLineEdits(edits: Map<Int, Pair<Int, String>>): TextFieldValue {
    if (edits.isEmpty()) return this
    val starts = qdLineStarts(text)
    val lines = text.split('\n')
    val newLines = lines.mapIndexed { i, line ->
        val edit = edits[i]
        if (edit == null) line else edit.second + line.substring(edit.first.coerceAtMost(line.length))
    }
    fun mapOffset(offset: Int): Int {
        val li = qdLineIndex(starts, offset)
        val col = offset - starts[li]
        var newStart = starts[li]
        for (j in 0 until li) {
            val e = edits[j]
            if (e != null) newStart += e.second.length - e.first
        }
        val edit = edits[li]
        val newCol = if (edit == null) {
            col
        } else if (col <= edit.first) {
            edit.second.length
        } else {
            col - edit.first + edit.second.length
        }
        return newStart + newCol
    }
    return TextFieldValue(
        newLines.joinToString("\n"),
        TextRange(mapOffset(selection.start), mapOffset(selection.end)),
    )
}

// ── 包裹类 ───────────────────────────────────────────────

/** 选区两侧加 [before]/[after]；无选区插入成对标记、光标居中。 */
fun TextFieldValue.qdWrap(before: String, after: String = before): TextFieldValue {
    val s = selection.start
    val e = selection.end
    return if (e > s) {
        TextFieldValue(
            text.substring(0, s) + before + text.substring(s, e) + after + text.substring(e),
            TextRange(s + before.length, e + before.length),
        )
    } else {
        TextFieldValue(
            text.substring(0, s) + before + after + text.substring(s),
            TextRange(s + before.length),
        )
    }
}

/**
 * 成对符号的切换语义（0.5.8，用户真机反馈「加了粗没法再点一次取消」后
 * 治本）：已被同种符号包裹 → 再点剥掉符号；未包裹 → 走 [qdWrap] 包裹。
 *
 * 判定规则：
 * - 有选区：① 选区紧贴外侧就是 before/after（如选中的是 `**粗**` 里
 *   的「粗」）→ 剥外侧一对，选区仍罩住原文；② 选区自身首尾就是
 *   before/after（连符号一起选中了）→ 剥内侧一对，选区缩到原文。
 * - 无选区（光标）：按奇偶/计数判定光标是否落在一对符号之内——
 *   对称符号数光标前该符号的非重叠出现次数（奇 = 在内），不对称对
 *   （`<u>`/`</u>`）数光标前「开 − 闭」（> 0 = 在内）；在内则剥掉
 *   最近的一对（要求对内不再嵌同种符号），光标按剥除量平移。
 * 都不命中才回落到 [qdWrap] 的包裹行为。
 */
fun TextFieldValue.qdToggleWrap(before: String, after: String = before): TextFieldValue {
    val s = selection.start
    val e = selection.end
    if (e > s) {
        // ① 紧贴外侧
        if (s >= before.length && e + after.length <= text.length &&
            text.substring(s - before.length, s) == before &&
            text.substring(e, e + after.length) == after
        ) {
            return TextFieldValue(
                text.substring(0, s - before.length) + text.substring(s, e) +
                    text.substring(e + after.length),
                TextRange(s - before.length, e - before.length),
            )
        }
        // ② 选区自带符号
        if (e - s > before.length + after.length &&
            text.substring(s, s + before.length) == before &&
            text.substring(e - after.length, e) == after
        ) {
            return TextFieldValue(
                text.substring(0, s) + text.substring(s + before.length, e - after.length) +
                    text.substring(e),
                TextRange(s, e - before.length - after.length),
            )
        }
        return qdWrap(before, after)
    }
    // 无选区：定位光标所在的包裹对
    val head = text.substring(0, s)
    val inside = if (before == after) {
        var count = 0
        var idx = 0
        while (true) {
            val found = head.indexOf(before, idx)
            if (found < 0) break
            count++
            idx = found + before.length
        }
        count % 2 == 1
    } else {
        var depth = 0
        var idx = 0
        while (idx < head.length) {
            val open = head.indexOf(before, idx)
            val close = head.indexOf(after, idx)
            when {
                open < 0 && close < 0 -> break
                close < 0 || (open >= 0 && open < close) -> {
                    depth++
                    idx = open + before.length
                }
                else -> {
                    depth--
                    idx = close + after.length
                }
            }
        }
        depth > 0
    }
    if (inside) {
        val openIdx = head.lastIndexOf(before)
        val closeIdx = text.indexOf(after, s)
        if (openIdx >= 0 && closeIdx >= s) {
            val inner = text.substring(openIdx + before.length, closeIdx)
            // 对内再嵌同种符号说明奇偶被别处借走，不动（防误剥邻对）
            if (!inner.contains(before) && !inner.contains(after)) {
                val newCursor = when {
                    s <= openIdx + before.length -> openIdx
                    else -> s - before.length
                }
                return TextFieldValue(
                    text.substring(0, openIdx) + inner + text.substring(closeIdx + after.length),
                    TextRange(newCursor.coerceIn(openIdx, openIdx + inner.length)),
                )
            }
        }
    }
    return qdWrap(before, after)
}

// ── 撤销 / 重做历史（0.5.8）────────────────────────────

/**
 * 备注编辑历史栈（0.5.8，用户点名学滴答整合式工具栏的撤销/重做）：
 * TaskEditSheet 按 (task.id, session) 持有一份，备注的一切变更——
 * 打字、格式变换、点按/拖拽插入引用——都经 [onEdited] 入账。
 *
 * - 栈元素就是不可变 [TextFieldValue] 本身，入栈 = 存引用，零拷贝；
 *   上限 50 层，超限丢最旧。
 * - 打字连打合并（burst）：一次变换型编辑（工具栏/插入/撤销重做
 *   本身）必成一步；纯打字在 1.5 秒内的连续单段编辑并成一步，
 *   一次粘贴 > 200 字的大段编辑强制自成一步。选区单独移动不入栈、
 *   但会打断 burst（光标跳走后的打字另起一步）。
 * - [canUndo]/[canRedo] 是快照状态，工具栏钮的置灰直接读它们。
 */
class QdNoteHistory {
    private val undoStack = ArrayDeque<TextFieldValue>()
    private val redoStack = ArrayDeque<TextFieldValue>()
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    private var lastPushAt = 0L
    private var burstActive = false

    private fun syncFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    private fun pushUndo(value: TextFieldValue) {
        undoStack.addLast(value)
        while (undoStack.size > MAX_DEPTH) undoStack.removeFirst()
    }

    /**
     * 一次编辑入账。[prev] = 变更前、[next] = 变更后；[transform] =
     * 工具栏变换/插入引用等离散动作（必成一步），false = 输入框直达
     * 的打字（可并入 burst）。
     */
    fun onEdited(prev: TextFieldValue, next: TextFieldValue, transform: Boolean) {
        if (prev == next) return
        if (prev.text == next.text) {
            // 只动了选区：不入栈，打断连打合并
            burstActive = false
            return
        }
        val now = System.currentTimeMillis()
        val bigJump = kotlin.math.abs(next.text.length - prev.text.length) > 200
        if (!transform && burstActive && !bigJump && now - lastPushAt < BURST_WINDOW_MS) {
            lastPushAt = now
            return
        }
        pushUndo(prev)
        redoStack.clear()
        lastPushAt = now
        burstActive = !transform && !bigJump
        syncFlags()
    }

    /** 撤销：返回应恢复到的值；无历史返回 null。 */
    fun undo(current: TextFieldValue): TextFieldValue? {
        if (undoStack.isEmpty()) return null
        redoStack.addLast(current)
        while (redoStack.size > MAX_DEPTH) redoStack.removeFirst()
        burstActive = false
        val target = undoStack.removeLast()
        syncFlags()
        return target
    }

    /** 重做：返回应恢复到的值；无将来返回 null。 */
    fun redo(current: TextFieldValue): TextFieldValue? {
        if (redoStack.isEmpty()) return null
        pushUndo(current)
        burstActive = false
        val target = redoStack.removeLast()
        syncFlags()
        return target
    }

    private companion object {
        const val MAX_DEPTH = 50
        const val BURST_WINDOW_MS = 1500L
    }
}

/** 链接：有选区 → `[选区](https://)` 且选区移到 URL 段；无选区 → 插入模板并选中「链接文字」。 */
fun TextFieldValue.qdInsertLink(): TextFieldValue {
    val s = selection.start
    val e = selection.end
    return if (e > s) {
        val selected = text.substring(s, e)
        val urlStart = s + 1 + selected.length + 2
        TextFieldValue(
            text.substring(0, s) + "[$selected](https://)" + text.substring(e),
            TextRange(urlStart, urlStart + "https://".length),
        )
    } else {
        val labelStart = s + 1
        TextFieldValue(
            text.substring(0, s) + "[链接文字](https://)" + text.substring(s),
            TextRange(labelStart, labelStart + "链接文字".length),
        )
    }
}

// ── 行/块类 ──────────────────────────────────────────────

private val QD_NUMBERED_PREFIX = Regex("""^\d+[.)]\s""")
private val QD_TASK_PREFIX = Regex("""^- \[( |x|X)]\s""")

enum class QdLineToggle { Bullet, Numbered, Todo, Quote }

/** 列表/待办/引用的行首前缀切换（规格 §4.3 的切换语义）。 */
fun TextFieldValue.qdToggleLines(kind: QdLineToggle): TextFieldValue {
    val starts = qdLineStarts(text)
    val range = qdTouchedLines(starts)
    val lines = text.split('\n')
    val nonBlank = range.filter { lines[it].isNotBlank() }
    if (nonBlank.isEmpty()) return this
    val edits = mutableMapOf<Int, Pair<Int, String>>()
    when (kind) {
        QdLineToggle.Bullet -> {
            val allHave = nonBlank.all { lines[it].startsWith("- ") }
            for (i in nonBlank) {
                val line = lines[i]
                if (allHave) {
                    edits[i] = 2 to ""
                } else if (!line.startsWith("- ")) {
                    edits[i] = 0 to "- "
                }
            }
        }
        QdLineToggle.Numbered -> {
            val allHave = nonBlank.all { QD_NUMBERED_PREFIX.containsMatchIn(lines[it]) }
            if (allHave) {
                for (i in nonBlank) {
                    edits[i] = QD_NUMBERED_PREFIX.find(lines[i])!!.value.length to ""
                }
            } else {
                var n = 1
                for (i in nonBlank) {
                    val existing = QD_NUMBERED_PREFIX.find(lines[i])?.value?.length ?: 0
                    edits[i] = existing to "$n. "
                    n++
                }
            }
        }
        QdLineToggle.Todo -> {
            val allTask = nonBlank.all { QD_TASK_PREFIX.containsMatchIn(lines[it]) }
            for (i in nonBlank) {
                val line = lines[i]
                val task = QD_TASK_PREFIX.find(line)
                when {
                    // 全是任务行 → 退回普通列表行（与「- 」⇄「- [ ] 」互逆）
                    allTask && task != null -> edits[i] = task.value.length to "- "
                    task != null -> Unit
                    line.startsWith("- ") -> edits[i] = 2 to "- [ ] "
                    else -> edits[i] = 0 to "- [ ] "
                }
            }
        }
        QdLineToggle.Quote -> {
            val allHave = nonBlank.all { lines[it].startsWith("> ") || lines[it] == ">" }
            for (i in nonBlank) {
                val line = lines[i]
                if (allHave) {
                    edits[i] = (if (line == ">") 1 else 2) to ""
                } else if (!line.startsWith("> ") && line != ">") {
                    edits[i] = 0 to "> "
                }
            }
        }
    }
    return qdApplyLineEdits(edits)
}

/** 标题循环（只作用光标行）：无 → # → ## → ### → 无。 */
fun TextFieldValue.qdCycleHeading(): TextFieldValue {
    val li = selectionStartLine
    val line = text.split('\n')[li]
    val m = Regex("""^(#{1,3})\s""").find(line)
    val edit: Pair<Int, String> = when {
        m == null -> 0 to "# "
        m.groupValues[1].length == 1 -> m.value.length to "## "
        m.groupValues[1].length == 2 -> m.value.length to "### "
        else -> m.value.length to ""
    }
    return qdApplyLineEdits(mapOf(li to edit))
}

/** 代码块：选区触及行整体被 ``` 围栏包住（无切换语义，规格 §4.3 注明）。 */
fun TextFieldValue.qdWrapCodeBlock(): TextFieldValue {
    val starts = qdLineStarts(text)
    val range = qdTouchedLines(starts)
    val insertStart = starts[range.first]
    val lastLineStart = starts[range.last]
    val nl = text.indexOf('\n', lastLineStart)
    val lastLineEnd = if (nl < 0) text.length else nl
    val shift = "```\n".length
    return TextFieldValue(
        text.substring(0, insertStart) + "```\n" +
            text.substring(insertStart, lastLineEnd) + "\n```" +
            text.substring(lastLineEnd),
        TextRange(selection.start + shift, selection.end + shift),
    )
}

/** 表格：在光标行末尾另起行插入 2 列模板，插入后选中「列一」。 */
fun TextFieldValue.qdInsertTable(): TextFieldValue {
    val starts = qdLineStarts(text)
    val li = qdLineIndex(starts, selection.start)
    val nl = text.indexOf('\n', starts[li])
    val lineEnd = if (nl < 0) text.length else nl
    val template = "\n| 列一 | 列二 |\n| --- | --- |\n|  |  |"
    val labelStart = lineEnd + 1 + 2
    return TextFieldValue(
        text.substring(0, lineEnd) + template + text.substring(lineEnd),
        TextRange(labelStart, labelStart + "列一".length),
    )
}

/** 分割线：在光标行末尾插入独占一行的 `---`，光标落到其下一行行首。 */
fun TextFieldValue.qdInsertDivider(): TextFieldValue {
    val starts = qdLineStarts(text)
    val li = qdLineIndex(starts, selection.start)
    val nl = text.indexOf('\n', starts[li])
    val lineEnd = if (nl < 0) text.length else nl
    val inserted = "---\n"
    return TextFieldValue(
        text.substring(0, lineEnd) + "\n" + inserted + text.substring(lineEnd),
        TextRange(lineEnd + 1 + inserted.length),
    )
}

/**
 * 附件引用插入（规格 §7.2，三条通道共用）：锚点吸附到所在行行末，
 * 引用独占一行（行末非空先补换行），插入后光标落在引用行下一行行首。
 * 显示名里的 `]` 换全角、换行去掉，防协议被显示名打断。
 */
fun qdInsertAttachmentRef(field: TextFieldValue, att: QdAttachment, anchor: Int): TextFieldValue {
    val text = field.text
    val safeAnchor = anchor.coerceIn(0, text.length)
    val nl = text.indexOf('\n', safeAnchor)
    val lineEnd = if (nl < 0) text.length else nl
    val lineStart = text.lastIndexOf('\n', safeAnchor - 1) + 1
    val name = att.displayName.replace(']', '］').replace("\n", "").replace("\r", "")
    val ref = "![$name](qdatt:${att.id})"
    val prefix = if (lineEnd > lineStart) "\n" else ""
    val inserted = prefix + ref + "\n"
    return TextFieldValue(
        text.substring(0, lineEnd) + inserted + text.substring(lineEnd),
        TextRange(lineEnd + inserted.length),
    )
}

// ── 工具栏 UI（规格 §4.2/4.3）────────────────────────────

/**
 * 备注格式钮组（0.5.7 修订后）：不再自成一栏——并入编辑页停靠区的统一
 * 工具栏（曲别针/检查事项钮之后、编辑·预览切换之前），横向滚动由宿主
 * 工具栏提供，本组只是一行 32dp chip。原第 16 钮「附件」与曲别针钮
 * 合并（曲别针开附件面板，面板行内有「插入正文」），功能不减。
 * 玻璃 = surfaceContainerHigh 胶囊、按下 primary 16% 洗色；极简 = 1dp
 * 弱线描边 + 线框圆角、按下反色。与编辑/预览切换钮同口径。
 */
@Composable
fun QdNoteToolbar(
    fieldProvider: () -> TextFieldValue,
    onFieldChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 0.5.8 签名改 provider：旧版把 field 本体作参数传入，宿主每次按键
    // （noteField 变更）都要带着 15 枚 chip 整行重组；改成只在点按时
    // 现取当前值，chip 行自此与按键/键盘动画完全脱钩（第 3 项排查）。
    // 成对符号六钮 0.5.8 改切换语义（qdToggleWrap，已包裹再点剥掉）；
    // 行块类钮本来就是切换语义，一字未动。
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QdToolChip("加粗", fontWeight = FontWeight.Bold) {
            onFieldChange(fieldProvider().qdToggleWrap("**"))
        }
        QdToolChip("斜体", fontStyle = FontStyle.Italic) {
            onFieldChange(fieldProvider().qdToggleWrap("*"))
        }
        QdToolChip("删除线", textDecoration = TextDecoration.LineThrough) {
            onFieldChange(fieldProvider().qdToggleWrap("~~"))
        }
        QdToolChip("高亮", highlight = true) {
            onFieldChange(fieldProvider().qdToggleWrap("=="))
        }
        QdToolChip("下划线", textDecoration = TextDecoration.Underline) {
            onFieldChange(fieldProvider().qdToggleWrap("<u>", "</u>"))
        }
        QdToolChip("代码", fontFamily = FontFamily.Monospace) {
            onFieldChange(fieldProvider().qdToggleWrap("`"))
        }
        QdToolChip("链接") { onFieldChange(fieldProvider().qdInsertLink()) }
        QdToolChip("标题", fontWeight = FontWeight.Bold) {
            onFieldChange(fieldProvider().qdCycleHeading())
        }
        QdToolChip("列表") { onFieldChange(fieldProvider().qdToggleLines(QdLineToggle.Bullet)) }
        QdToolChip("有序") { onFieldChange(fieldProvider().qdToggleLines(QdLineToggle.Numbered)) }
        QdToolChip("待办") { onFieldChange(fieldProvider().qdToggleLines(QdLineToggle.Todo)) }
        QdToolChip("引用") { onFieldChange(fieldProvider().qdToggleLines(QdLineToggle.Quote)) }
        QdToolChip("代码块", fontFamily = FontFamily.Monospace) {
            onFieldChange(fieldProvider().qdWrapCodeBlock())
        }
        QdToolChip("表格") { onFieldChange(fieldProvider().qdInsertTable()) }
        QdToolChip("分割线") { onFieldChange(fieldProvider().qdInsertDivider()) }
    }
}

@Composable
private fun QdToolChip(
    label: String,
    fontWeight: FontWeight? = null,
    fontStyle: FontStyle? = null,
    textDecoration: TextDecoration? = null,
    fontFamily: FontFamily? = null,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    if (qdMinimal()) {
        val pal = rememberQdMinimalPalette()
        val shape = RoundedCornerShape(qdMinimalCorner())
        Box(
            Modifier
                .height(32.dp)
                .clip(shape)
                .then(
                    if (pressed) Modifier.background(pal.ink)
                    else Modifier.border(1.dp, pal.hairline, shape),
                )
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                fontSize = 12.sp,
                fontWeight = fontWeight,
                fontStyle = fontStyle,
                textDecoration = textDecoration,
                fontFamily = fontFamily,
                color = if (pressed || highlight) pal.bg else pal.ink,
                modifier = if (highlight && !pressed) {
                    Modifier.background(pal.ink).padding(horizontal = 2.dp)
                } else {
                    Modifier
                },
            )
        }
        return
    }
    Box(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (pressed) scheme.primary.copy(alpha = 0.16f) else scheme.surfaceContainerHigh,
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            textDecoration = textDecoration,
            fontFamily = fontFamily,
            color = scheme.onSurface,
            modifier = if (highlight) {
                Modifier
                    .background(scheme.primary.copy(alpha = 0.35f))
                    .padding(horizontal = 2.dp)
            } else {
                Modifier
            },
        )
    }
}

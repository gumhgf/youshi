package com.haooz.nexioui.dotmatrix

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import kotlin.math.roundToInt

/**
 * 点阵字（0.5.4，极简风格包专属）：把字符串逐字栅格化采样成圆点阵列绘制，
 * Nothing NDot 式的「由很多圆圈组成的字体」。任意汉字可点阵化，不引入字体
 * 文件：字形由平台 Paint/Skia 画进低分辨率位图再按格采样（见各平台 actual）。
 *
 * 网格口径：每字 16 行；全角字 16 列、半角字（ASCII）8 列，字间留 1 格。
 * 总高 = 字号 × 1.2（与默认行高比一致，替换 Text 时布局高度基本不变）。
 *
 * 容纳规则（动态长标题，如清单名）：所需宽度超过可用宽度时先等比缩小格距，
 * 缩到 55% 仍放不下（或文本含 emoji 等无法点阵化的字符）则整体退回普通
 * Text 单行省略——宁可普通，不可糊成一团或溢出。
 */
@Composable
fun DotMatrixText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal,
) {
    if (text.isEmpty()) return
    val density = LocalDensity.current
    val bold = fontWeight.weight >= 600
    BoxWithConstraints(modifier) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val hasUnrenderable = text.any { it.isSurrogate() }
        val colsList = remember(text) { text.map { dotMatrixColsFor(it) } }
        val baseCell = with(density) { fontSize.toPx() } * 1.2f / DOT_MATRIX_ROWS
        val totalCells = colsList.sum() + (text.length - 1).coerceAtLeast(0)
        var cell = baseCell
        var fallback = hasUnrenderable
        if (!fallback && totalCells * cell > maxWidthPx && totalCells > 0) {
            val scale = maxWidthPx / (totalCells * cell)
            if (scale >= 0.55f) {
                cell *= scale
            } else {
                fallback = true
            }
        }
        if (fallback) {
            Text(
                text = text,
                color = color,
                fontSize = fontSize,
                fontWeight = fontWeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            val grids = remember(text, bold) {
                text.mapIndexed { index, ch -> glyphDots(ch, colsList[index], DOT_MATRIX_ROWS, bold) }
            }
            val widthDp = with(density) { (totalCells * cell).toDp() }
            val heightDp = with(density) { (DOT_MATRIX_ROWS * cell).toDp() }
            // 0.5.5 性能：点阵渲染进离屏位图并按 (文本, 量化格尺寸, 颜色,
            // 粗体) 缓存——顶栏折叠/进页转场期间字号与可用宽逐帧变化时，
            // 每帧只剩一次贴图缩放，不再逐点重画上百个抗锯齿圆（0.5.4 的
            // 逐帧 Canvas 循环是极简下进页掉帧的主因之一）。格尺寸量化到
            // 0.5px 阶梯，动画中的微小尺寸抖动不击穿缓存；位图渲染失败
            // （个别平台）时回落到逐点绘制，观感一致。
            val quantizedCell = quantizeCellPx(cell)
            val bitmap = remember(text, quantizedCell, color, bold) {
                dotMatrixBitmap(text, quantizedCell, color, bold)
            }
            Canvas(Modifier.size(widthDp, heightDp)) {
                if (bitmap != null) {
                    drawImage(
                        image = bitmap,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    )
                } else {
                    var x = 0f
                    grids.forEachIndexed { index, grid ->
                        val cols = colsList[index]
                        val radius = cell * 0.36f
                        for (row in 0 until DOT_MATRIX_ROWS) {
                            for (col in 0 until cols) {
                                if (grid[row * cols + col]) {
                                    drawCircle(
                                        color = color,
                                        radius = radius,
                                        center = Offset(
                                            x + col * cell + cell / 2f,
                                            row * cell + cell / 2f,
                                        ),
                                    )
                                }
                            }
                        }
                        x += (cols + 1) * cell
                    }
                }
            }
        }
    }
}

/** 点阵网格行数（全/半角共用，列数按字宽分档）。 */
internal const val DOT_MATRIX_ROWS = 16

/** 全角 16 列、半角（ASCII 可见字符与空格）8 列。 */
internal fun dotMatrixColsFor(ch: Char): Int = if (ch.code in 32..126) 8 else 16

/**
 * 平台字形栅格化：把单个字符画进 (cols × rows) 的低分辨率位图（内部超采样
 * 后按覆盖率阈值化），返回行主序的亮/灭格。结果由 [glyphDots] 全局缓存，
 * 同一 (字符, 列, 行, 粗体) 只算一次。
 */
internal expect fun rasterizeGlyphDots(ch: Char, cols: Int, rows: Int, bold: Boolean): BooleanArray

private val glyphDotsCache = HashMap<Int, BooleanArray>()

internal fun glyphDots(ch: Char, cols: Int, rows: Int, bold: Boolean): BooleanArray {
    if (ch == ' ') return BooleanArray(cols * rows)
    val key = ((ch.code * 64 + cols) * 64 + rows) * 2 + if (bold) 1 else 0
    return glyphDotsCache.getOrPut(key) { rasterizeGlyphDots(ch, cols, rows, bold) }
}

// ── 离屏位图缓存（0.5.5 性能）────────────────────────────────────────────
// 点阵/像素字的绘制内容只由 (文本, 格尺寸, 颜色, 粗体) 决定，与动画进度
// 无关。把整串渲染成一张位图缓存下来后，逐帧重绘退化为一次 drawImage
// 贴图（与玻璃下 Text 的字形图集贴图同量级）。格尺寸先量化到 0.5px
// 阶梯再作键：顶栏折叠动画里字号是连续值，不量化会逐帧生成新位图、
// 缓存形同虚设。绘制时按精确尺寸缩放贴图，0.5px 以内的缩放差不可见。

/** 格尺寸量化：0.5px 阶梯（动画尺寸抖动不击穿缓存的下限粒度）。 */
internal fun quantizeCellPx(cellPx: Float): Float =
    (cellPx * 2f).roundToInt().coerceAtLeast(1) / 2f

private data class DotBitmapKey(
    val text: String,
    val cellPx: Float,
    val colorValue: ULong,
    val bold: Boolean,
)

private const val BITMAP_CACHE_MAX = 64

private val dotBitmapCache = LinkedHashMap<DotBitmapKey, ImageBitmap>()
private val pixelBitmapCache = LinkedHashMap<DotBitmapKey, ImageBitmap>()

private fun <V> LinkedHashMap<DotBitmapKey, V>.trimToMax() {
    while (size > BITMAP_CACHE_MAX) {
        remove(keys.first())
    }
}

/** 取（或渲染并缓存）整串点阵字的离屏位图；平台渲染失败返回 null，调用方回落逐点绘制。 */
internal fun dotMatrixBitmap(text: String, cellPx: Float, color: Color, bold: Boolean): ImageBitmap? {
    val key = DotBitmapKey(text, cellPx, color.value, bold)
    dotBitmapCache[key]?.let { return it }
    val rendered = renderDotMatrixBitmap(text, cellPx, color, bold) ?: return null
    dotBitmapCache[key] = rendered
    dotBitmapCache.trimToMax()
    return rendered
}

/** 取（或渲染并缓存）整串像素字的离屏位图；口径同 [dotMatrixBitmap]（粗体位恒 false）。 */
internal fun pixelBitmap(text: String, cellPx: Float, color: Color): ImageBitmap? {
    val key = DotBitmapKey(text, cellPx, color.value, false)
    pixelBitmapCache[key]?.let { return it }
    val rendered = renderPixelBitmap(text, cellPx, color) ?: return null
    pixelBitmapCache[key] = rendered
    pixelBitmapCache.trimToMax()
    return rendered
}

/**
 * 平台离屏渲染：把整串点阵字按 [cellPx] 格尺寸画进一张位图（圆点口径与
 * [DotMatrixText] 的逐点绘制一致：半径 = 格 × 0.36、格阵来自 [glyphDots]）。
 * 失败（尺寸非法/平台不支持）返回 null。
 */
internal expect fun renderDotMatrixBitmap(
    text: String,
    cellPx: Float,
    color: Color,
    bold: Boolean,
): ImageBitmap?

/**
 * 平台离屏渲染：把整串像素字按 [cellPx] 格尺寸画进一张位图（方格口径与
 * [PixelText] 一致：格内缩 8% 留缝、每字 advance 6 格）。失败返回 null。
 */
internal expect fun renderPixelBitmap(text: String, cellPx: Float, color: Color): ImageBitmap?

/**
 * 数字像素字（方点，0.5.4）：内嵌 5×7 点阵字模渲染数字串，与圆点点阵字
 * 区分——数字/时刻/计时这类等宽数字用方形像素格。字模是常量表，不走平台
 * 栅格化：逐秒变化的字符串重绘也只是查表画方格，确定性绘制、无闪烁。
 *
 * 支持字符：0-9 与 `: . - / % +`、空格；不支持的字符按空格宽留空（调用方
 * 只应传入数字串）。总高 = 字号（7 格），每字advance 6 格（5 + 1 间隔）。
 */
@Composable
fun PixelText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    if (text.isEmpty()) return
    val density = LocalDensity.current
    val cell = with(density) { fontSize.toPx() } / 7f
    val widthDp = with(density) { ((text.length * 6 - 1) * cell).toDp() }
    val heightDp = with(density) { (7 * cell).toDp() }
    // 0.5.5 性能：与 DotMatrixText 同口径离屏位图缓存——课表节次列每节
    // 三串像素字、整页数十串，页面切换/滚动逐帧重画方格是无谓开销；
    // 缓存后每串只剩一次贴图。渲染失败回落逐格绘制（口径不变）。
    val quantizedCell = quantizeCellPx(cell)
    val bitmap = remember(text, quantizedCell, color) { pixelBitmap(text, quantizedCell, color) }
    Canvas(modifier.size(widthDp, heightDp)) {
        if (bitmap != null) {
            drawImage(
                image = bitmap,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            )
        } else {
            val dot = cell * 0.84f
            val inset = (cell - dot) / 2f
            text.forEachIndexed { index, ch ->
                val pattern = PIXEL_GLYPHS[ch] ?: return@forEachIndexed
                val originX = index * 6 * cell
                for (row in 0 until 7) {
                    val line = pattern[row]
                    for (col in 0 until 5) {
                        if (line[col] == '1') {
                            drawRect(
                                color = color,
                                topLeft = Offset(originX + col * cell + inset, row * cell + inset),
                                size = androidx.compose.ui.geometry.Size(dot, dot),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 5×7 数字字模（行主序字符串，'1' = 亮格）。internal：平台离屏渲染 actual 共用同一张表。 */
internal val PIXEL_GLYPHS: Map<Char, List<String>> = mapOf(
    '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to listOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
    '3' to listOf("11111", "00010", "00100", "00010", "00001", "10001", "01110"),
    '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
    '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
    ':' to listOf("00000", "01100", "01100", "00000", "01100", "01100", "00000"),
    '.' to listOf("00000", "00000", "00000", "00000", "00000", "01100", "01100"),
    '-' to listOf("00000", "00000", "00000", "01111", "00000", "00000", "00000"),
    '/' to listOf("00001", "00010", "00010", "00100", "01000", "01000", "10000"),
    '%' to listOf("11001", "11010", "00010", "00100", "01000", "01011", "10011"),
    '+' to listOf("00000", "00100", "00100", "01110", "00100", "00100", "00000"),
    ' ' to listOf("00000", "00000", "00000", "00000", "00000", "00000", "00000"),
)

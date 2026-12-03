package com.haooz.nexioui.dotmatrix

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToInt

/**
 * Android 字形栅格化：字符以 (cols×rows)×4 超采样画进位图，每格取 4×4 子格
 * 的平均 alpha 覆盖率，超过 0.30 判亮。半角字形以高定字号会横向溢出 8 列
 * 格宽，用 textScaleX 把实测宽压进格内。
 */
internal actual fun rasterizeGlyphDots(ch: Char, cols: Int, rows: Int, bold: Boolean): BooleanArray {
    val ss = 4
    val w = cols * ss
    val h = rows * ss
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        textAlign = Paint.Align.CENTER
        textSize = h * 1.05f
        val measured = measureText(ch.toString())
        if (measured > w * 0.99f) textScaleX = (w * 0.99f) / measured
    }
    val fm = paint.fontMetrics
    val baseline = h / 2f - (fm.ascent + fm.descent) / 2f
    canvas.drawText(ch.toString(), w / 2f, baseline, paint)
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    bitmap.recycle()
    val out = BooleanArray(cols * rows)
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            var sum = 0
            for (y in 0 until ss) {
                for (x in 0 until ss) {
                    sum += AndroidColor.alpha(pixels[(r * ss + y) * w + (c * ss + x)])
                }
            }
            out[r * cols + c] = sum.toFloat() / (ss * ss * 255f) > 0.30f
        }
    }
    return out
}

/**
 * Android 离屏渲染（0.5.5）：整串点阵字一次画进 Bitmap——逐字取 [glyphDots]
 * 格阵（全局缓存、只算一次），按与组合层逐点绘制相同的口径（半径 = 格
 * × 0.36、字间 1 格）画圆。组合层之后每帧只贴这张图。
 */
internal actual fun renderDotMatrixBitmap(
    text: String,
    cellPx: Float,
    color: Color,
    bold: Boolean,
): ImageBitmap? {
    if (text.isEmpty() || cellPx <= 0f) return null
    val colsList = text.map { dotMatrixColsFor(it) }
    val totalCells = colsList.sum() + (text.length - 1).coerceAtLeast(0)
    val width = (totalCells * cellPx).roundToInt()
    val height = (DOT_MATRIX_ROWS * cellPx).roundToInt()
    if (width <= 0 || height <= 0) return null
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        style = Paint.Style.FILL
    }
    val radius = cellPx * 0.36f
    var x = 0f
    text.forEachIndexed { index, ch ->
        val cols = colsList[index]
        val grid = glyphDots(ch, cols, DOT_MATRIX_ROWS, bold)
        for (row in 0 until DOT_MATRIX_ROWS) {
            for (col in 0 until cols) {
                if (grid[row * cols + col]) {
                    canvas.drawCircle(
                        x + col * cellPx + cellPx / 2f,
                        row * cellPx + cellPx / 2f,
                        radius,
                        paint,
                    )
                }
            }
        }
        x += (cols + 1) * cellPx
    }
    return bitmap.asImageBitmap()
}

/**
 * Android 离屏渲染（0.5.5）：整串像素字一次画进 Bitmap——方格口径与组合层
 * 一致（格内缩 8% 留缝、每字 advance 6 格、字模查 [PIXEL_GLYPHS]）。
 */
internal actual fun renderPixelBitmap(text: String, cellPx: Float, color: Color): ImageBitmap? {
    if (text.isEmpty() || cellPx <= 0f) return null
    val width = ((text.length * 6 - 1) * cellPx).roundToInt()
    val height = (7 * cellPx).roundToInt()
    if (width <= 0 || height <= 0) return null
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply {
        this.color = color.toArgb()
        style = Paint.Style.FILL
    }
    val dot = cellPx * 0.84f
    val inset = (cellPx - dot) / 2f
    val rect = RectF()
    text.forEachIndexed { index, ch ->
        val pattern = PIXEL_GLYPHS[ch] ?: return@forEachIndexed
        val originX = index * 6 * cellPx
        for (row in 0 until 7) {
            val line = pattern[row]
            for (col in 0 until 5) {
                if (line[col] == '1') {
                    rect.set(
                        originX + col * cellPx + inset,
                        row * cellPx + inset,
                        originX + col * cellPx + inset + dot,
                        row * cellPx + inset + dot,
                    )
                    canvas.drawRect(rect, paint)
                }
            }
        }
    }
    return bitmap.asImageBitmap()
}

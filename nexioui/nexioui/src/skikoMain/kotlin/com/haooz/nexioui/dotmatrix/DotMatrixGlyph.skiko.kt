package com.haooz.nexioui.dotmatrix

import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlin.math.roundToInt
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Color
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Typeface

/**
 * Skiko 字形栅格化（桌面/iOS 目标尽力而为；Android 产物走 androidMain 版）。
 * 口径与 Android 版一致：(cols×rows)×4 超采样、覆盖率 0.30 阈值。
 */
internal actual fun rasterizeGlyphDots(ch: Char, cols: Int, rows: Int, bold: Boolean): BooleanArray {
    val ss = 4
    val w = cols * ss
    val h = rows * ss
    val out = BooleanArray(cols * rows)
    val surface = Surface.makeRasterN32Premul(w, h)
    val canvas = surface.canvas
    canvas.clear(Color.makeARGB(0, 0, 0, 0))
    val typeface = Typeface.makeFromName(null, if (bold) FontStyle.BOLD else FontStyle.NORMAL)
    val font = Font(typeface, h * 1.05f)
    val paint = Paint().apply {
        color = Color.WHITE
        isAntiAlias = true
    }
    val s = ch.toString()
    val textWidth = font.measureTextWidth(s)
    val scaleX = if (textWidth > w * 0.99f) (w * 0.99f) / textWidth else 1f
    canvas.save()
    canvas.translate(w / 2f, 0f)
    canvas.scale(scaleX, 1f)
    val metrics = font.metrics
    val baseline = h / 2f - (metrics.ascent + metrics.descent) / 2f
    canvas.drawString(s, -textWidth / 2f, baseline, font, paint)
    canvas.restore()
    val image = surface.makeImageSnapshot()
    val bitmap = Bitmap()
    bitmap.allocPixels(ImageInfo.makeN32Premul(w, h))
    val ok = image.readPixels(bitmap, 0, 0)
    val pixels = bitmap.pixels
    if (ok && pixels != null) {
        val rowBytes = bitmap.rowBytes
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                var sum = 0
                for (y in 0 until ss) {
                    for (x in 0 until ss) {
                        // N32 premul 小端内存序为 BGRA，alpha 在 +3
                        val alpha = pixels[(r * ss + y) * rowBytes + (c * ss + x) * 4 + 3].toInt() and 0xFF
                        sum += alpha
                    }
                }
                out[r * cols + c] = sum.toFloat() / (ss * ss * 255f) > 0.30f
            }
        }
    }
    image.close()
    surface.close()
    font.close()
    paint.close()
    typeface.close()
    return out
}

private fun ComposeColor.toSkiaColor(): Int = Color.makeARGB(
    (alpha * 255f).roundToInt(),
    (red * 255f).roundToInt(),
    (green * 255f).roundToInt(),
    (blue * 255f).roundToInt(),
)

/**
 * Skiko 离屏渲染（0.5.5，尽力而为；Android 产物走 androidMain 版）：口径与
 * Android 版一致——点阵圆半径 = 格 × 0.36、字间 1 格；像素字格内缩 8%。
 */
internal actual fun renderDotMatrixBitmap(
    text: String,
    cellPx: Float,
    color: ComposeColor,
    bold: Boolean,
): ImageBitmap? {
    if (text.isEmpty() || cellPx <= 0f) return null
    val colsList = text.map { dotMatrixColsFor(it) }
    val totalCells = colsList.sum() + (text.length - 1).coerceAtLeast(0)
    val width = (totalCells * cellPx).roundToInt()
    val height = (DOT_MATRIX_ROWS * cellPx).roundToInt()
    if (width <= 0 || height <= 0) return null
    val surface = Surface.makeRasterN32Premul(width, height)
    val canvas = surface.canvas
    canvas.clear(Color.makeARGB(0, 0, 0, 0))
    val paint = Paint().apply {
        this.color = color.toSkiaColor()
        isAntiAlias = true
    }
    val radius = cellPx * 0.36f
    var x = 0f
    text.forEachIndexed { index, ch ->
        val cols = colsList[index]
        val grid = glyphDots(ch, cols, DOT_MATRIX_ROWS, bold)
        for (row in 0 until DOT_MATRIX_ROWS) {
            for (col in 0 until cols) {
                if (grid[row * cols + col]) {
                    canvas.drawCircle(x + col * cellPx + cellPx / 2f, row * cellPx + cellPx / 2f, radius, paint)
                }
            }
        }
        x += (cols + 1) * cellPx
    }
    val image = surface.makeImageSnapshot()
    val result = image.toComposeImageBitmap()
    image.close()
    surface.close()
    paint.close()
    return result
}

/** Skiko 离屏渲染（0.5.5）：像素字方格，口径同 [renderDotMatrixBitmap] 注释。 */
internal actual fun renderPixelBitmap(text: String, cellPx: Float, color: ComposeColor): ImageBitmap? {
    if (text.isEmpty() || cellPx <= 0f) return null
    val width = ((text.length * 6 - 1) * cellPx).roundToInt()
    val height = (7 * cellPx).roundToInt()
    if (width <= 0 || height <= 0) return null
    val surface = Surface.makeRasterN32Premul(width, height)
    val canvas = surface.canvas
    canvas.clear(Color.makeARGB(0, 0, 0, 0))
    val paint = Paint().apply {
        this.color = color.toSkiaColor()
        isAntiAlias = false
    }
    val dot = cellPx * 0.84f
    val inset = (cellPx - dot) / 2f
    text.forEachIndexed { index, ch ->
        val pattern = PIXEL_GLYPHS[ch] ?: return@forEachIndexed
        val originX = index * 6 * cellPx
        for (row in 0 until 7) {
            val line = pattern[row]
            for (col in 0 until 5) {
                if (line[col] == '1') {
                    canvas.drawRect(
                        Rect.makeXYWH(originX + col * cellPx + inset, row * cellPx + inset, dot, dot),
                        paint,
                    )
                }
            }
        }
    }
    val image = surface.makeImageSnapshot()
    val result = image.toComposeImageBitmap()
    image.close()
    surface.close()
    paint.close()
    return result
}

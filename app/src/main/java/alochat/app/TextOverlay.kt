package alochat.app

import androidx.core.graphics.createBitmap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.ui.geometry.Offset
import kotlin.math.ceil

enum class TextStyleKind(val label: String) { Plain("Plain"), Fill("Fill"), Outline("Outline"), Highlight("Highlight") }

enum class TextFont(val label: String) { Sans("Sans"), Serif("Serif"), Mono("Mono"), Bold("Bold"), Script("Script") }

val TextColors = listOf(
    0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFF5252.toInt(), 0xFFFFD740.toInt(),
    0xFF69F0AE.toInt(), 0xFF40C4FF.toInt(), 0xFFB388FF.toInt(), 0xFFFF80AB.toInt(),
)

/** Text burned into a video. [size] is the text height as a fraction of the frame height. */
data class OverlayText(
    val text: String = "",
    val color: Int = Color.WHITE,
    val style: TextStyleKind = TextStyleKind.Plain,
    val font: TextFont = TextFont.Sans,
    val size: Float = 0.05f,
    val pos: Offset = Offset(0.5f, 0.7f),
    /** Clockwise degrees. */
    val rotation: Float = 0f,
)

private fun typeface(f: TextFont): Typeface = when (f) {
    TextFont.Sans -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
    TextFont.Serif -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
    TextFont.Mono -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    TextFont.Bold -> Typeface.create("sans-serif-black", Typeface.NORMAL)
    TextFont.Script -> Typeface.create("cursive", Typeface.BOLD)
}

private fun contrast(c: Int): Int {
    val l = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255
    return if (l > 0.6) Color.BLACK else Color.WHITE
}

/** Renders the overlay at the pixel scale of a frame [frameHeight] px tall. Same bitmap is used for preview and export. */
fun renderOverlay(t: OverlayText, frameHeight: Int): Bitmap? {
    if (t.text.isBlank()) return null
    val px = t.size * frameHeight
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = px
        typeface = typeface(t.font)
        textAlign = Paint.Align.CENTER
    }
    val lines = t.text.trim().split("\n")
    val lineH = paint.fontSpacing
    val pad = px * 0.4f
    val stroke = px * 0.14f
    val w = ceil(lines.maxOf { paint.measureText(it) } + pad * 2 + stroke * 2).toInt().coerceAtLeast(1)
    val h = ceil(lineH * lines.size + pad * 2).toInt().coerceAtLeast(1)
    val bmp = createBitmap(w, h)
    val c = Canvas(bmp)
    val radius = px * 0.35f
    var textColor = t.color
    when (t.style) {
        TextStyleKind.Fill -> {
            c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.color })
            textColor = contrast(t.color)
        }
        TextStyleKind.Highlight -> {
            c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() })
        }
        TextStyleKind.Plain -> paint.setShadowLayer(px * 0.12f, 0f, px * 0.04f, 0xAA000000.toInt())
        TextStyleKind.Outline -> Unit
    }
    val fm = paint.fontMetrics
    lines.forEachIndexed { i, line ->
        val baseline = pad + i * lineH - fm.ascent
        if (t.style == TextStyleKind.Outline) {
            val sp = TextPaint(paint).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeJoin = Paint.Join.ROUND
                color = contrast(t.color)
            }
            c.drawText(line, w / 2f, baseline, sp)
        }
        paint.color = textColor
        paint.style = Paint.Style.FILL
        c.drawText(line, w / 2f, baseline, paint)
    }
    return bmp
}

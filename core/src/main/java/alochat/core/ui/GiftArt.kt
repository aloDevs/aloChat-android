package alochat.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Built-in drawn gift models, referenced from a gift type as "art:<name>". */
val GiftArtNames = listOf("orb", "gem", "crown", "star", "flame", "heart", "planet", "moon", "bolt", "cube")

fun isGiftArt(emoji: String) = emoji.startsWith("art:")

@Composable
fun GiftArt(name: String, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val o = Offset((size.width - s) / 2, (size.height - s) / 2)
        drawArt(name, s, o)
    }
}

private fun DrawScope.shadow(s: Float, o: Offset) {
    drawOval(
        Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent), center = o + Offset(s * 0.5f, s * 0.9f), radius = s * 0.3f),
        topLeft = o + Offset(s * 0.2f, s * 0.84f), size = Size(s * 0.6f, s * 0.12f),
    )
}

private fun DrawScope.shine(c: Offset, r: Float) {
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0f)), center = c, radius = r), r, c)
}

private fun path(s: Float, o: Offset, vararg pts: Pair<Float, Float>) = Path().apply {
    pts.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(o.x + x * s, o.y + y * s) else lineTo(o.x + x * s, o.y + y * s) }
    close()
}

private fun DrawScope.drawArt(name: String, s: Float, o: Offset) {
    fun p(x: Float, y: Float) = Offset(o.x + x * s, o.y + y * s)
    when (name.removePrefix("art:")) {
        "orb" -> {
            shadow(s, o)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFE1BEE7), Color(0xFF8E24AA), Color(0xFF311B92)), center = p(0.4f, 0.35f), radius = s * 0.45f), s * 0.36f, p(0.5f, 0.48f))
            drawCircle(Brush.sweepGradient(listOf(Color(0x00FFFFFF), Color(0x66FFFFFF), Color(0x00FFFFFF)), p(0.5f, 0.48f)), s * 0.33f, p(0.5f, 0.48f), style = Stroke(s * 0.02f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFF80DEEA).copy(alpha = 0.7f), Color.Transparent), center = p(0.55f, 0.58f), radius = s * 0.18f), s * 0.18f, p(0.55f, 0.58f))
            shine(p(0.38f, 0.32f), s * 0.11f)
        }
        "gem" -> {
            shadow(s, o)
            val crown = path(s, o, 0.2f to 0.35f, 0.35f to 0.18f, 0.65f to 0.18f, 0.8f to 0.35f)
            val pav = path(s, o, 0.2f to 0.35f, 0.8f to 0.35f, 0.5f to 0.85f)
            drawPath(pav, Brush.linearGradient(listOf(Color(0xFF4FC3F7), Color(0xFF01579B)), p(0.2f, 0.35f), p(0.6f, 0.85f)))
            drawPath(crown, Brush.linearGradient(listOf(Color(0xFFE1F5FE), Color(0xFF29B6F6)), p(0.3f, 0.18f), p(0.7f, 0.35f)))
            drawPath(path(s, o, 0.35f to 0.35f, 0.65f to 0.35f, 0.5f to 0.85f), Color.White.copy(alpha = 0.18f))
            drawPath(path(s, o, 0.35f to 0.18f, 0.42f to 0.35f, 0.2f to 0.35f), Color.White.copy(alpha = 0.35f))
            listOf(0.35f, 0.5f, 0.65f).forEach { x -> drawLine(Color.White.copy(alpha = 0.4f), p(x, 0.35f), p(0.5f, 0.85f), s * 0.006f) }
            drawLine(Color.White.copy(alpha = 0.6f), p(0.2f, 0.35f), p(0.8f, 0.35f), s * 0.008f)
            shine(p(0.42f, 0.24f), s * 0.07f)
        }
        "crown" -> {
            shadow(s, o)
            val body = path(s, o, 0.18f to 0.72f, 0.14f to 0.3f, 0.33f to 0.5f, 0.5f to 0.22f, 0.67f to 0.5f, 0.86f to 0.3f, 0.82f to 0.72f)
            drawPath(body, Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFFFC107), Color(0xFFB8860B)), p(0f, 0.22f).y, p(0f, 0.72f).y))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFD54F), Color(0xFF8D6E00)), p(0f, 0.68f).y, p(0f, 0.8f).y), p(0.17f, 0.68f), Size(s * 0.66f, s * 0.12f), CornerRadius(s * 0.03f))
            listOf(0.14f to 0.3f, 0.5f to 0.22f, 0.86f to 0.3f).forEach { (x, y) ->
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFFD54F)), center = p(x - 0.01f, y - 0.01f), radius = s * 0.05f), s * 0.045f, p(x, y))
            }
            listOf(Color(0xFFE53935) to 0.3f, Color(0xFF1E88E5) to 0.5f, Color(0xFF43A047) to 0.7f).forEach { (c, x) ->
                drawCircle(Brush.radialGradient(listOf(Color.White, c), center = p(x - 0.01f, 0.73f), radius = s * 0.04f), s * 0.035f, p(x, 0.74f))
            }
            shine(p(0.35f, 0.45f), s * 0.06f)
        }
        "star" -> {
            shadow(s, o)
            val c = p(0.5f, 0.5f)
            val star = Path().apply {
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) s * 0.4f else s * 0.17f
                    val a = -PI / 2 + i * PI / 5
                    val pt = Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
                    if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
                close()
            }
            drawCircle(Brush.radialGradient(listOf(Color(0x88FFEB3B), Color.Transparent), center = c, radius = s * 0.48f), s * 0.48f, c)
            drawPath(star, Brush.radialGradient(listOf(Color(0xFFFFFDE7), Color(0xFFFFCA28), Color(0xFFFF8F00)), center = p(0.45f, 0.4f), radius = s * 0.42f))
            drawPath(star, Color(0xFFFF6F00).copy(alpha = 0.6f), style = Stroke(s * 0.012f))
            shine(p(0.43f, 0.38f), s * 0.08f)
        }
        "flame" -> {
            val outer = Path().apply {
                moveTo(p(0.5f, 0.1f).x, p(0.5f, 0.1f).y)
                cubicTo(p(0.62f, 0.3f).x, p(0.62f, 0.3f).y, p(0.82f, 0.45f).x, p(0.82f, 0.45f).y, p(0.78f, 0.64f).x, p(0.78f, 0.64f).y)
                cubicTo(p(0.74f, 0.84f).x, p(0.74f, 0.84f).y, p(0.6f, 0.9f).x, p(0.6f, 0.9f).y, p(0.5f, 0.9f).x, p(0.5f, 0.9f).y)
                cubicTo(p(0.4f, 0.9f).x, p(0.4f, 0.9f).y, p(0.24f, 0.84f).x, p(0.24f, 0.84f).y, p(0.22f, 0.64f).x, p(0.22f, 0.64f).y)
                cubicTo(p(0.2f, 0.48f).x, p(0.2f, 0.48f).y, p(0.32f, 0.4f).x, p(0.32f, 0.4f).y, p(0.36f, 0.3f).x, p(0.36f, 0.3f).y)
                cubicTo(p(0.4f, 0.4f).x, p(0.4f, 0.4f).y, p(0.44f, 0.42f).x, p(0.44f, 0.42f).y, p(0.46f, 0.38f).x, p(0.46f, 0.38f).y)
                cubicTo(p(0.5f, 0.3f).x, p(0.5f, 0.3f).y, p(0.46f, 0.2f).x, p(0.46f, 0.2f).y, p(0.5f, 0.1f).x, p(0.5f, 0.1f).y)
                close()
            }
            drawCircle(Brush.radialGradient(listOf(Color(0x66FF6D00), Color.Transparent), center = p(0.5f, 0.65f), radius = s * 0.45f), s * 0.45f, p(0.5f, 0.65f))
            drawPath(outer, Brush.verticalGradient(listOf(Color(0xFFFFEB3B), Color(0xFFFF6D00), Color(0xFFD50000)), p(0f, 0.1f).y, p(0f, 0.9f).y))
            val inner = Path().apply {
                moveTo(p(0.5f, 0.45f).x, p(0.5f, 0.45f).y)
                cubicTo(p(0.62f, 0.6f).x, p(0.62f, 0.6f).y, p(0.66f, 0.7f).x, p(0.66f, 0.7f).y, p(0.6f, 0.82f).x, p(0.6f, 0.82f).y)
                cubicTo(p(0.55f, 0.88f).x, p(0.55f, 0.88f).y, p(0.45f, 0.88f).x, p(0.45f, 0.88f).y, p(0.4f, 0.82f).x, p(0.4f, 0.82f).y)
                cubicTo(p(0.34f, 0.72f).x, p(0.34f, 0.72f).y, p(0.42f, 0.6f).x, p(0.42f, 0.6f).y, p(0.5f, 0.45f).x, p(0.5f, 0.45f).y)
                close()
            }
            drawPath(inner, Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFFF176)), p(0f, 0.45f).y, p(0f, 0.88f).y))
        }
        "heart" -> {
            shadow(s, o)
            val h = Path().apply {
                moveTo(p(0.5f, 0.82f).x, p(0.5f, 0.82f).y)
                cubicTo(p(0.12f, 0.58f).x, p(0.12f, 0.58f).y, p(0.1f, 0.3f).x, p(0.1f, 0.3f).y, p(0.3f, 0.22f).x, p(0.3f, 0.22f).y)
                cubicTo(p(0.42f, 0.18f).x, p(0.42f, 0.18f).y, p(0.5f, 0.28f).x, p(0.5f, 0.28f).y, p(0.5f, 0.34f).x, p(0.5f, 0.34f).y)
                cubicTo(p(0.5f, 0.28f).x, p(0.5f, 0.28f).y, p(0.58f, 0.18f).x, p(0.58f, 0.18f).y, p(0.7f, 0.22f).x, p(0.7f, 0.22f).y)
                cubicTo(p(0.9f, 0.3f).x, p(0.9f, 0.3f).y, p(0.88f, 0.58f).x, p(0.88f, 0.58f).y, p(0.5f, 0.82f).x, p(0.5f, 0.82f).y)
                close()
            }
            drawPath(h, Brush.radialGradient(listOf(Color(0xFFFF8A80), Color(0xFFE91E63), Color(0xFF880E4F)), center = p(0.38f, 0.35f), radius = s * 0.5f))
            shine(p(0.3f, 0.33f), s * 0.08f)
            drawCircle(Color.White.copy(alpha = 0.5f), s * 0.02f, p(0.4f, 0.28f))
        }
        "planet" -> {
            shadow(s, o)
            val c = p(0.5f, 0.5f)
            rotate(-18f, c) {
                drawOval(Color(0xFFFFCC80).copy(alpha = 0.9f), p(0.08f, 0.43f), Size(s * 0.84f, s * 0.16f), style = Stroke(s * 0.035f))
            }
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE0B2), Color(0xFFFF7043), Color(0xFF6D1B0E)), center = p(0.4f, 0.38f), radius = s * 0.36f), s * 0.27f, c)
            listOf(0.42f, 0.52f, 0.6f).forEach { y -> drawLine(Color(0xFF8D2E12).copy(alpha = 0.35f), p(0.27f, y), p(0.73f, y + 0.02f), s * 0.025f, StrokeCap.Round) }
            rotate(-18f, c) {
                val front = Path().apply { addArc(androidx.compose.ui.geometry.Rect(p(0.08f, 0.43f), Size(s * 0.84f, s * 0.16f)), 0f, 180f) }
                drawPath(front, Color(0xFFFFE0B2), style = Stroke(s * 0.035f))
            }
            shine(p(0.4f, 0.37f), s * 0.07f)
        }
        "moon" -> {
            drawCircle(Brush.radialGradient(listOf(Color(0x5590CAF9), Color.Transparent), center = p(0.5f, 0.5f), radius = s * 0.48f), s * 0.48f, p(0.5f, 0.5f))
            val moon = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(p(0.18f, 0.15f), Size(s * 0.64f, s * 0.64f)))
            }
            val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(p(0.36f, 0.08f), Size(s * 0.6f, s * 0.6f))) }
            val crescent = Path().apply { op(moon, cut, androidx.compose.ui.graphics.PathOperation.Difference) }
            drawPath(crescent, Brush.linearGradient(listOf(Color(0xFFFFF9C4), Color(0xFFFFD54F), Color(0xFFF9A825)), p(0.2f, 0.2f), p(0.6f, 0.8f)))
            listOf(Triple(0.3f, 0.55f, 0.04f), Triple(0.38f, 0.7f, 0.025f), Triple(0.26f, 0.4f, 0.02f)).forEach { (x, y, r) ->
                drawCircle(Color(0xFFF57F17).copy(alpha = 0.35f), s * r, p(x, y))
            }
            listOf(0.78f to 0.25f, 0.85f to 0.6f, 0.68f to 0.82f).forEach { (x, y) -> drawCircle(Color.White, s * 0.015f, p(x, y)) }
        }
        "bolt" -> {
            drawCircle(Brush.radialGradient(listOf(Color(0x66FFEB3B), Color.Transparent), center = p(0.5f, 0.5f), radius = s * 0.45f), s * 0.45f, p(0.5f, 0.5f))
            val b = path(s, o, 0.58f to 0.08f, 0.24f to 0.55f, 0.47f to 0.55f, 0.38f to 0.92f, 0.76f to 0.4f, 0.52f to 0.4f)
            drawPath(b, Brush.linearGradient(listOf(Color(0xFFFFFDE7), Color(0xFFFFEB3B), Color(0xFFFF9800)), p(0.3f, 0.1f), p(0.6f, 0.9f)))
            drawPath(b, Color(0xFFE65100), style = Stroke(s * 0.014f))
            drawPath(path(s, o, 0.58f to 0.08f, 0.36f to 0.4f, 0.44f to 0.4f), Color.White.copy(alpha = 0.5f))
        }
        "cube" -> {
            shadow(s, o)
            val top = path(s, o, 0.5f to 0.14f, 0.84f to 0.32f, 0.5f to 0.5f, 0.16f to 0.32f)
            val left = path(s, o, 0.16f to 0.32f, 0.5f to 0.5f, 0.5f to 0.88f, 0.16f to 0.7f)
            val right = path(s, o, 0.5f to 0.5f, 0.84f to 0.32f, 0.84f to 0.7f, 0.5f to 0.88f)
            drawPath(top, Brush.linearGradient(listOf(Color(0xFFB2FF59), Color(0xFF64DD17)), p(0.2f, 0.2f), p(0.8f, 0.45f)))
            drawPath(left, Brush.verticalGradient(listOf(Color(0xFF00C853), Color(0xFF1B5E20)), p(0f, 0.32f).y, p(0f, 0.88f).y))
            drawPath(right, Brush.verticalGradient(listOf(Color(0xFF00E676), Color(0xFF00701A)), p(0f, 0.32f).y, p(0f, 0.88f).y))
            listOf(top, left, right).forEach { drawPath(it, Color.White.copy(alpha = 0.35f), style = Stroke(s * 0.008f)) }
            shine(p(0.45f, 0.26f), s * 0.06f)
        }
        else -> drawCircle(Color.Gray, s * 0.3f, p(0.5f, 0.5f))
    }
}

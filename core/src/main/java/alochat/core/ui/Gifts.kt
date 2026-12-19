package alochat.core.ui

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import alochat.core.Gift
import kotlin.math.cos
import kotlin.math.sin

/** Backdrop gradients for upgraded gifts: inner, outer. */
val GiftBackdrops = mapOf(
    "Midnight" to (Color(0xFF3B3F8F) to Color(0xFF14163A)),
    "Lavender" to (Color(0xFFB79BFF) to Color(0xFF4B2E8F)),
    "Ocean" to (Color(0xFF4FC3F7) to Color(0xFF0D3B66)),
    "Mint" to (Color(0xFF8EF0C6) to Color(0xFF14604A)),
    "Sunset" to (Color(0xFFFFB067) to Color(0xFF9C2F5B)),
    "Rose" to (Color(0xFFFF9EC4) to Color(0xFF8A1D4F)),
    "Ember" to (Color(0xFFFF7A3D) to Color(0xFF5A1206)),
    "Aurora" to (Color(0xFF7CFFCB) to Color(0xFF5B2A9E)),
    "Onyx" to (Color(0xFF5A5A62) to Color(0xFF050507)),
)

val GiftSymbols = mapOf(
    "Stars" to "⭐", "Hearts" to "❤️", "Sparkles" to "✨", "Moons" to "🌙", "Flowers" to "🌸",
    "Clovers" to "🍀", "Crowns" to "👑", "Diamonds" to "💎", "Skulls" to "💀",
)

/**
 * Renders a gift. Basic gifts float on a soft card; upgraded ones get a backdrop gradient,
 * a ring of symbols and a model finish (Gold, Neon, Holo, Ice, Fire, Shadow) with animation.
 */
@Composable
fun GiftView(gift: Gift, modifier: Modifier = Modifier, animate: Boolean = true) {
    val t = rememberInfiniteTransition(label = "gift")
    val float by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400), RepeatMode.Reverse), label = "float")
    val spin by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "spin")
    val phase = if (animate) float else 0.5f
    val sweep = if (animate) spin else 0f
    val backdrop = GiftBackdrops[gift.backdrop?.name]
    val shape = RoundedCornerShape(20.dp)
    BoxWithConstraints(
        modifier.aspectRatio(1f).clip(shape).background(
            if (gift.upgraded && backdrop != null) Brush.radialGradient(listOf(backdrop.first, backdrop.second))
            else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.surfaceContainerHigh))
        ),
        contentAlignment = Alignment.Center,
    ) {
        val size = maxWidth
        val density = LocalDensity.current
        val emojiSize = with(density) { (size * 0.46f).toSp() }
        // ring of symbols
        if (gift.upgraded) {
            val sym = GiftSymbols[gift.symbol?.name] ?: "✨"
            val symSize = with(density) { (size * 0.09f).toSp() }
            repeat(8) { i ->
                val a = (i / 8f + sweep * 0.05f) * 2 * Math.PI
                val r = size * 0.38f
                Text(
                    sym, fontSize = symSize,
                    modifier = Modifier.offset(x = r * cos(a).toFloat(), y = r * sin(a).toFloat()).alpha(0.35f),
                )
            }
        }
        val lift = (phase - 0.5f) * 8f
        val modelSize = size * 0.62f
        // the model itself: uploaded artwork, a drawn model or an emoji
        @Composable
        fun Model(m: Modifier) {
            val img = gift.type.image
            when {
                img != null -> coil3.compose.AsyncImage(img, gift.type.name, modifier = m.size(modelSize))
                isGiftArt(gift.type.emoji) -> GiftArt(gift.type.emoji, m.size(modelSize))
                else -> Text(gift.type.emoji, fontSize = emojiSize, textAlign = TextAlign.Center, modifier = m)
            }
        }
        val model = if (gift.upgraded) gift.model?.name ?: "Classic" else "Classic"
        // glow behind the model
        val glow = when (model) {
            "Gold" -> Color(0xFFFFD54F)
            "Neon" -> Color.hsv(300f + 60f * phase, 1f, 1f)
            "Holo" -> Color.hsv(360f * sweep, 0.6f, 1f)
            "Ice" -> Color(0xFF9BE7FF)
            "Fire" -> Color(0xFFFF6D00)
            "Shadow" -> Color(0xFF7C4DFF)
            else -> null
        }
        if (glow != null && Build.VERSION.SDK_INT >= 31) {
            Model(
                // Unbounded: the default edge treatment clips the blur to the layer and leaves a hard square
                Modifier.offset(y = lift.dp).blur(18.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded).alpha(0.55f + 0.25f * phase)
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent { drawContent(); drawRect(glow, blendMode = BlendMode.SrcAtop) },
            )
        }
        // the model with its finish: the colours multiply the model (shading and details stay),
        // and only where the model is opaque (Modulate keeps the alpha), so no square or flat wash
        val strength = when (model) { "Shadow" -> 0.85f; "Holo" -> 0.55f; "Neon" -> 0.6f; else -> 0.6f }
        fun tint(cs: List<Color>) = cs.map { androidx.compose.ui.graphics.lerp(Color.White, it, strength) }
        val finish: Brush? = when (model) {
            "Gold" -> Brush.linearGradient(tint(listOf(Color(0xFFFFF3B0), Color(0xFFFFC107), Color(0xFFB8860B))), start = Offset(0f, 0f), end = Offset(200f * (1 + sweep), 300f))
            "Neon" -> Brush.linearGradient(tint(listOf(Color(0xFF00E5FF), Color(0xFFFF00E5))))
            "Holo" -> Brush.sweepGradient(tint(listOf(Color(0xFFFF8A80), Color(0xFFFFFF8D), Color(0xFFA7FFEB), Color(0xFF82B1FF), Color(0xFFEA80FC), Color(0xFFFF8A80))))
            "Ice" -> Brush.verticalGradient(tint(listOf(Color(0xFFE1F5FE), Color(0xFF4FC3F7))))
            "Fire" -> Brush.verticalGradient(tint(listOf(Color(0xFFFFEB3B), Color(0xFFFF5722), Color(0xFFB71C1C))))
            "Shadow" -> Brush.verticalGradient(tint(listOf(Color(0xFF2A2A35), Color(0xFF000000))))
            else -> null
        }
        Model(
            Modifier.offset(y = lift.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen, rotationZ = if (gift.upgraded) (phase - 0.5f) * 6f else 0f)
                .drawWithContent {
                    drawContent()
                    if (finish != null) drawRect(finish, blendMode = BlendMode.Modulate)
                },
        )
        if (!gift.upgraded) Box(Modifier.fillMaxSize())
    }
}

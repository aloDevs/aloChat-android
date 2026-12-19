package alochat.app

import androidx.core.graphics.createBitmap

import alochat.core.ui.LocalSnack
import alochat.core.ui.act

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import alochat.core.Clip
import alochat.core.MediaItem
import alochat.core.json
import java.io.File
import kotlin.math.roundToInt

private val Backgrounds = listOf(
    0xFF3C3C3E.toInt(), 0xFF1C1B1F.toInt(), 0xFF4F378A.toInt(), 0xFF1E3A5F.toInt(),
    0xFF0F5132.toInt(), 0xFF7A1F2B.toInt(), 0xFF8A5A00.toInt(), 0xFFE6E0E9.toInt(),
)

private const val W = 1080
private const val H = 1920

/** Text-only story or photo post: a colored background with styled text. */
@Composable
fun TextModeScreen(story: Boolean, nav: Nav) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var bg by remember { mutableIntStateOf(Backgrounds[0]) }
    var overlay by remember { mutableStateOf(OverlayText(size = 0.06f, pos = Offset(0.5f, 0.5f))) }
    var editing by remember { mutableStateOf(true) }
    var posting by remember { mutableStateOf(false) }
    val bitmap = remember(overlay.copy(pos = Offset.Zero)) { renderOverlay(overlay, H) }

    Scaffold(
        topBar = { BackTopBar(if (story) "Text story" else "Text post", nav::back) },
        bottomBar = {
            Button(
                onClick = {
                    posting = true
                    scope.act(snack) {
                        try {
                            val file = withContext(Dispatchers.Default) { renderCard(ctx, bg, overlay) }
                            if (story) postStory(app, file, "image/webp") else {
                                val m: MediaItem = app.api.upload("/media", file, "image/webp", mapOf("clip" to "true"))
                                app.api.post<Clip>("/clips", json("kind" to "photo", "caption" to "", "media_ids" to listOf(m.id)))
                            }
                            file.delete()
                            nav.backToHome()
                        } finally {
                            posting = false
                        }
                    }
                },
                enabled = overlay.text.isNotBlank() && !posting,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp).height(52.dp),
            ) { if (posting) LoadingIndicator(Modifier.size(24.dp)) else Text(if (story) "Share story" else "Post") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            BoxWithConstraints(
                Modifier.fillMaxWidth(0.7f).aspectRatio(9f / 16f).align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(20.dp)).background(Color(bg))
                    .pointerInput(Unit) { detectTapGestures(onTap = { editing = true }) }
            ) {
                val density = LocalDensity.current
                val wPx = with(density) { maxWidth.toPx() }
                val hPx = with(density) { maxHeight.toPx() }
                val b = bitmap
                if (b == null) {
                    Text(localized(alochat.app.R.string.tap_to_type), color = Color.White.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.Center))
                } else {
                    val s = hPx / H
                    val bw = b.width * s
                    val bh = b.height * s
                    Image(
                        b.asImageBitmap(), "Text",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .offset { IntOffset((overlay.pos.x * wPx - bw / 2).roundToInt(), (overlay.pos.y * hPx - bh / 2).roundToInt()) }
                            .size(with(density) { bw.toDp() }, with(density) { bh.toDp() })
                            .pointerInput(Unit) { detectTapGestures(onTap = { editing = true }) }
                            .pointerInput(wPx, hPx) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    overlay = overlay.copy(
                                        size = (overlay.size * zoom).coerceIn(0.02f, 0.2f),
                                        pos = Offset((overlay.pos.x + pan.x / wPx).coerceIn(0.05f, 0.95f), (overlay.pos.y + pan.y / hPx).coerceIn(0.05f, 0.95f)),
                                    )
                                }
                            },
                    )
                }
            }
            Text(localized(alochat.app.R.string.background), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Backgrounds.forEach { c ->
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color(c))
                            .border(if (bg == c) 3.dp else 1.dp, if (bg == c) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.3f), CircleShape)
                            .clickable { bg = c }
                    )
                }
            }
            if (overlay.text.isNotEmpty()) TextStylePanel(overlay) { overlay = it }
        }
    }
    if (editing) {
        TextInputDialog(localized(alochat.app.R.string.text), overlay.text, maxLength = alochat.core.Limits.STORY_TEXT, allowEmpty = true, confirm = localized(alochat.app.R.string.done),
            onConfirm = { overlay = overlay.copy(text = it.trim()) }, onDismiss = { editing = false })
    }
    LaunchedEffect(Unit) { editing = true }
}

private fun renderCard(ctx: android.content.Context, bg: Int, overlay: OverlayText): File {
    val out = createBitmap(W, H)
    val c = Canvas(out)
    c.drawColor(bg)
    renderOverlay(overlay, H)?.let { ob -> c.drawBitmap(ob, overlay.pos.x * W - ob.width / 2f, overlay.pos.y * H - ob.height / 2f, null) }
    val f = File(ctx.cacheDir, "outbox/text_${System.nanoTime()}.webp").apply { parentFile?.mkdirs() }
    f.outputStream().use {
        @Suppress("DEPRECATION")
        out.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 90, it)
    }
    return f
}

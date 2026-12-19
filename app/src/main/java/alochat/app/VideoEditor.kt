@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package alochat.app

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import alochat.core.ApiException
import alochat.core.Clip
import alochat.core.Config
import alochat.core.MediaItem
import alochat.core.json
import alochat.core.ui.LocalSnack
import alochat.core.ui.act
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One piece of the video timeline: [start]..[end] of [file] (source ms), played at [speed].
 * Camera parts arrive as separate files; Split cuts a part in two.
 */
data class VideoPart(val key: Long, val file: File, val srcMs: Long, val start: Long, val end: Long, val speed: Float = 1f) {
    /** Length in the final video. */
    val outMs: Long get() = ((end - start) / speed).toLong()
}

private val SPEEDS = listOf(0.5f, 1f, 1.5f, 2f)
private const val MIN_PART_MS = 300L

private fun durationOf(f: File): Long = runCatching {
    alochat.core.withRetriever { it.setDataSource(f.path); it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() }
}.getOrDefault(0L)

/** Display width/height and short side of a video (rotation applied). */
private fun videoShape(f: File): Pair<Float, Int>? = runCatching {
    alochat.core.withRetriever {
        it.setDataSource(f.path)
        val w = it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
        val h = it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
        val rot = it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val (dw, dh) = if (rot % 180 != 0) h to w else w to h
        dw.toFloat() / dh to minOf(dw, dh)
    }
}.getOrNull()

/**
 * Output size keeping the source shape (like TikTok: a landscape video stays 16:9 and plays letterboxed in the
 * vertical player). Short side = the quality setting, never upscaled; even numbers for the encoder.
 */
private fun outputSize(aspect: Float, srcShort: Int, quality: Int): Pair<Int, Int> {
    val a = aspect.coerceIn(9f / 16f, 2f)
    val short = minOf(quality, srcShort.coerceAtLeast(360))
    val (w, h) = if (a < 1f) short to (short / a).roundToInt() else (short * a).roundToInt() to short
    return (w / 2 * 2) to (h / 2 * 2)
}

private fun VideoPart.item(): ExoItem = ExoItem.Builder()
    .setUri(Uri.fromFile(file))
    .setMediaId(key.toString())
    .setClippingConfiguration(ExoItem.ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(end).build())
    .build()

/**
 * Video editor. Videos (posts to Videos): parts timeline — trim, split, delete, reorder, speed — plus sound,
 * original sound on/off and text. Stories: trim and text only. [path] may hold several camera parts joined by "|".
 */
@Composable
fun VideoEditorScreen(path: String, nav: Nav, soundId: Long = 0, soundOffset: Long = 0, story: Boolean = false) {
    KeepScreenOn()
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val prefs by app.prefs.state.collectAsState()
    val quality = if (prefs.quality1080) 1080 else 720
    // stories are always vertical; Videos keep the source shape (first part)
    val shape = remember(path) { if (story) null else path.split("|").firstOrNull { it.isNotBlank() }?.let { videoShape(File(it)) } }
    val (outW, outH) = if (shape == null) quality to quality * 16 / 9 else outputSize(shape.first, shape.second, quality)
    val parts = remember {
        var k = 0L
        path.split("|").filter { it.isNotBlank() }.map { File(it) }.mapNotNull { f ->
            val d = durationOf(f)
            if (d <= 0) null else VideoPart(k++, f, d, 0, d)
        }.let { list ->
            // a single long video starts trimmed to the limit
            var left = MAX_CLIP_MS
            list.mapNotNull { p -> if (left <= 0) null else p.copy(end = p.start + minOf(p.end - p.start, left)).also { left -= it.outMs } }
        }.toMutableStateList()
    }
    var nextKey by remember { mutableLongStateOf(parts.size.toLong()) }
    var selected by remember { mutableIntStateOf(0) }
    val total = parts.sumOf { it.outMs }
    var muted by remember { mutableStateOf(false) }
    var overlay by remember { mutableStateOf(OverlayText()) }
    var editingText by remember { mutableStateOf(false) }
    var captionField by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    var progress by remember { mutableStateOf<Float?>(null) }
    val bitmap = remember(overlay.copy(pos = Offset.Zero, rotation = 0f), outH) { renderOverlay(overlay, outH) }
    var sound by remember { mutableStateOf<Pair<alochat.core.Sound, Long>?>(null) }
    var picking by remember { mutableStateOf(false) }
    val soundPlayer = remember { ExoPlayer.Builder(ctx).build() }
    DisposableEffect(Unit) { onDispose { soundPlayer.release() } }
    LaunchedEffect(soundId) {
        if (soundId > 0) runCatching { app.api.get<alochat.core.Sound>("/sounds/$soundId") }.onSuccess { sound = it to soundOffset; muted = true }
    }
    LaunchedEffect(sound) {
        val s = sound
        if (s == null) soundPlayer.stop() else { soundPlayer.setMediaItem(ExoItem.fromUri(s.first.url)); soundPlayer.prepare(); soundPlayer.seekTo(s.second) }
    }

    val player = remember { ExoPlayer.Builder(ctx).build().apply { playWhenReady = true } }
    DisposableEffect(Unit) { onDispose { player.release() } }
    alochat.core.ui.PauseInBackground(player) { progress == null }
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
    // rebuild the playlist whenever the parts change (order, trims, speed)
    val signature = parts.joinToString { "${it.key}:${it.start}:${it.end}:${it.speed}" }
    LaunchedEffect(signature) {
        val idx = selected.coerceIn(0, (parts.size - 1).coerceAtLeast(0))
        player.setMediaItems(parts.map { it.item() }, idx, 0)
        player.prepare()
        parts.getOrNull(idx)?.let { player.playbackParameters = PlaybackParameters(it.speed) }
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: ExoItem?, reason: Int) {
                val p = parts.firstOrNull { it.key.toString() == mediaItem?.mediaId } ?: return
                player.playbackParameters = PlaybackParameters(p.speed)
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    // position in the final video; keeps the added sound in sync and loops at the end
    var playhead by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            val i = player.currentMediaItemIndex
            val before = parts.take(i).sumOf { it.outMs }
            val p = parts.getOrNull(i)
            playhead = before + if (p != null) ((player.currentPosition) / p.speed).toLong() else 0L
            if (player.playbackState == Player.STATE_ENDED) { player.seekTo(0, 0); player.play() }
            val s = sound
            if (s != null) {
                soundPlayer.playWhenReady = player.isPlaying
                val want = s.second + playhead
                if (abs(soundPlayer.currentPosition - want) > 350) soundPlayer.seekTo(want)
            } else soundPlayer.playWhenReady = false
            delay(100)
        }
    }
    fun seekTo(index: Int) { player.seekTo(index, 0); selected = index }

    Scaffold(
        topBar = { BackTopBar(if (story) "Edit story" else "Edit video", { player.release(); nav.back() }) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().imePadding().padding(16.dp)) {
                progress?.let { LinearWavyProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) }
                val tooLong = total > MAX_CLIP_MS + 50
                Button(
                    onClick = {
                        progress = 0f
                        scope.act(snack) {
                            try {
                                player.pause()
                                val out = File(ctx.cacheDir, "clip_${System.nanoTime()}.mp4")
                                val soundFile = sound?.let { (s, _) ->
                                    withContext(Dispatchers.IO) {
                                        File(ctx.cacheDir, "sound_${s.id}").also { f ->
                                            if (!f.exists()) app.api.http.newCall(okhttp3.Request.Builder().url(s.url).build()).execute().use { r ->
                                                r.body.byteStream().use { i -> f.outputStream().use { i.copyTo(it) } }
                                            }
                                        }
                                    }
                                }
                                exportParts(ctx, parts.toList(), out, muted, bitmap, overlay, outW, outH, soundFile, sound?.second ?: 0L) { progress = it * 0.8f }
                                if (out.length() > Config.MAX_CLIP_UPLOAD) throw ApiException(413, "Video is larger than 20 MB. Make it shorter.")
                                progress = 0.85f
                                if (story) postStory(app, out, "video/mp4") else {
                                    val m: MediaItem = app.api.upload("/media", out, "video/mp4", mapOf("clip" to "true"))
                                    progress = 0.95f
                                    app.api.post<Clip>("/clips", json("kind" to "video", "caption" to captionField.text, "media_ids" to listOf(m.id), "sound_id" to sound?.first?.id))
                                }
                                out.delete()
                                nav.backToHome()
                            } finally {
                                progress = null
                            }
                        }
                    },
                    enabled = progress == null && parts.isNotEmpty() && !tooLong && total >= 500,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (tooLong) "Longer than ${MAX_CLIP_MS / 1000}s" else if (story) "Share story" else "Post") }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            BoxWithConstraints(
                Modifier.fillMaxWidth(if (outW < outH) 0.72f else 1f).aspectRatio(outW.toFloat() / outH).clip(RoundedCornerShape(20.dp)).background(Color.Black)
                    .align(Alignment.CenterHorizontally)
            ) {
                AndroidView(
                    factory = { PlayerView(it).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM; this.player = player } },
                    modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { if (player.isPlaying) player.pause() else player.play() }) },
                )
                val bmp = bitmap
                if (bmp != null) {
                    val density = LocalDensity.current
                    val wPx = with(density) { maxWidth.toPx() }
                    val hPx = with(density) { maxHeight.toPx() }
                    TextLayer(bmp, overlay, wPx, hPx, outH, onTap = { editingText = true }) { overlay = it }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "%.1fs / %ds".format(total / 1000f, MAX_CLIP_MS / 1000),
                style = MaterialTheme.typography.labelLarge,
                color = if (total > MAX_CLIP_MS + 50) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Timeline(parts, selected, playhead, total, onSelect = { seekTo(it) }) { ms ->
                // scrub: find the part under the finger and seek inside it
                var left = ms
                for ((i, p) in parts.withIndex()) {
                    if (left <= p.outMs || i == parts.lastIndex) {
                        player.seekTo(i, (left.coerceIn(0, p.outMs) * p.speed).toLong())
                        selected = i
                        playhead = ms
                        break
                    }
                    left -= p.outMs
                }
            }
            val sel = parts.getOrNull(selected)
            if (sel != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    (if (parts.size > 1) "Part ${selected + 1} · " else "") + "Trim · %.1fs".format(sel.outMs / 1000f),
                    style = MaterialTheme.typography.labelLarge,
                )
                RangeSlider(
                    value = sel.start.toFloat()..sel.end.toFloat(),
                    onValueChange = { r ->
                        val s = r.start.toLong()
                        val e = r.endInclusive.toLong()
                        if (e - s >= MIN_PART_MS) parts[selected] = sel.copy(start = s, end = e)
                    },
                    valueRange = 0f..sel.srcMs.toFloat().coerceAtLeast(1f),
                )
                if (!story) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // split at the playhead (it has to be inside the selected part)
                        FilledTonalIconButton(onClick = {
                            val i = player.currentMediaItemIndex
                            val p = parts.getOrNull(i) ?: return@FilledTonalIconButton
                            val cut = p.start + player.currentPosition
                            if (cut - p.start < MIN_PART_MS || p.end - cut < MIN_PART_MS) return@FilledTonalIconButton
                            parts[i] = p.copy(end = cut)
                            parts.add(i + 1, p.copy(key = nextKey++, start = cut))
                            selected = i + 1
                        }) { Icon(Icons.Rounded.ContentCut, "Split at playhead") }
                        FilledTonalIconButton(onClick = {
                            if (parts.size > 1) { parts.removeAt(selected); selected = selected.coerceAtMost(parts.lastIndex) }
                        }, enabled = parts.size > 1) { Icon(Icons.Rounded.Delete, "Delete part") }
                        FilledTonalIconButton(onClick = {
                            if (selected > 0) { parts.add(selected - 1, parts.removeAt(selected)); selected-- }
                        }, enabled = selected > 0) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Move left") }
                        FilledTonalIconButton(onClick = {
                            if (selected < parts.lastIndex) { parts.add(selected + 1, parts.removeAt(selected)); selected++ }
                        }, enabled = selected < parts.lastIndex) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Move right") }
                        SPEEDS.forEach { s ->
                            FilterChip(sel.speed == s, { parts[selected] = sel.copy(speed = s) }, label = { Text("${if (s % 1f == 0f) s.toInt() else s}x") })
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = { editingText = true }) { Icon(Icons.Rounded.TextFields, "Text") }
                if (!story) FilledTonalIconButton(
                    onClick = { picking = true },
                    colors = if (sound != null) IconButtonDefaults.filledIconButtonColors() else IconButtonDefaults.filledTonalIconButtonColors(),
                ) { Icon(Icons.Rounded.MusicNote, "Sound") }
                FilledTonalIconButton(
                    onClick = { muted = !muted },
                    colors = if (muted) IconButtonDefaults.filledIconButtonColors() else IconButtonDefaults.filledTonalIconButtonColors(),
                ) { Icon(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, if (muted) "Original sound off" else "Original sound on") }
                if (overlay.text.isNotEmpty()) {
                    FilledTonalIconButton(onClick = { overlay = overlay.copy(text = "") }) { Icon(Icons.Rounded.Delete, "Remove text") }
                }
            }
            sound?.let { (s, o) ->
                Text(
                    "♪ ${s.title}${if (s.artist.isNotBlank()) " · ${s.artist}" else ""} · from ${fmtMs(o)}" + if (muted) " · original sound off" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (overlay.text.isNotEmpty()) TextStylePanel(overlay) { overlay = it }
            Spacer(Modifier.height(12.dp))
            if (!story) FormatBar(captionField, { captionField = it })
            if (!story) OutlinedTextField(
                captionField, { if (it.text.length <= alochat.core.Limits.CAPTION) captionField = it },
                label = { Text(localized(alochat.app.R.string.description)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
    if (picking) SoundPicker(sound, onPick = { s, o -> sound = s to o; muted = true }, onClear = { sound = null }, onDismiss = { picking = false })
    if (editingText) {
        TextInputDialog(localized(alochat.app.R.string.text), overlay.text, maxLength = 120, allowEmpty = true, confirm = localized(alochat.app.R.string.done),
            onConfirm = { overlay = overlay.copy(text = it.trim()) }, onDismiss = { editingText = false })
    }
}

/** Parts as blocks sized by their final length; the selected one is outlined, the line is the playhead. */
@Composable
private fun Timeline(parts: List<VideoPart>, selected: Int, playhead: Long, total: Long, onSelect: (Int) -> Unit, onScrub: (Long) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(48.dp).pointerInput(total) {
        // drag along the track to move the playhead (the video follows)
        detectHorizontalDragGestures(
            onDragStart = { o -> onScrub((o.x / size.width * total).toLong().coerceIn(0, total)) },
        ) { change, _ ->
            change.consume()
            onScrub((change.position.x / size.width * total).toLong().coerceIn(0, total))
        }
    }) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            parts.forEachIndexed { i, p ->
                val sel = i == selected
                Box(
                    Modifier.weight(p.outMs.coerceAtLeast(1).toFloat()).fillMaxHeight().clip(RoundedCornerShape(8.dp))
                        .background(if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest)
                        .border(if (sel) 2.dp else 0.dp, if (sel) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${i + 1}" + if (p.speed != 1f) " · ${if (p.speed % 1f == 0f) p.speed.toInt() else p.speed}x" else "",
                        style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        color = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (total > 0) {
            val x = maxWidth * (playhead.toFloat() / total).coerceIn(0f, 1f)
            // playhead with a knob on top so it is easy to grab
            Box(Modifier.offset(x = x - 1.5.dp).width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(2.dp)))
            Box(Modifier.offset(x = x - 6.dp, y = (-4).dp).size(12.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape))
        }
    }
}

/** Text on a photo/video: drag to move, pinch to resize, twist to rotate, tap to edit. */
@Composable
fun TextLayer(bmp: Bitmap, overlay: OverlayText, wPx: Float, hPx: Float, frameH: Int, onTap: () -> Unit, onChange: (OverlayText) -> Unit) {
    val density = LocalDensity.current
    val s = hPx / frameH
    val bw = bmp.width * s
    val bh = bmp.height * s
    var cur by remember { mutableStateOf(overlay) }
    cur = overlay
    Image(
        bmp.asImageBitmap(), "Text",
        contentScale = ContentScale.FillBounds,
        modifier = Modifier
            .offset { IntOffset((overlay.pos.x * wPx - bw / 2).roundToInt(), (overlay.pos.y * hPx - bh / 2).roundToInt()) }
            .size(with(density) { bw.toDp() }, with(density) { bh.toDp() })
            .graphicsLayer { rotationZ = overlay.rotation }
            .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }) }
            .pointerInput(wPx, hPx) {
                detectTransformGestures { _, pan, zoom, rotation ->
                    val o = cur
                    // pan arrives in the rotated layer's space: turn it back into screen space
                    val r = Math.toRadians(o.rotation.toDouble())
                    val dx = (pan.x * kotlin.math.cos(r) - pan.y * kotlin.math.sin(r)).toFloat()
                    val dy = (pan.x * kotlin.math.sin(r) + pan.y * kotlin.math.cos(r)).toFloat()
                    val next = o.copy(
                        size = (o.size * zoom).coerceIn(0.02f, 0.25f),
                        rotation = ((o.rotation + rotation) % 360f),
                        pos = Offset((o.pos.x + dx / wPx).coerceIn(0.05f, 0.95f), (o.pos.y + dy / hPx).coerceIn(0.05f, 0.95f)),
                    )
                    cur = next
                    onChange(next)
                }
            },
    )
}

@Composable
fun TextStylePanel(o: OverlayText, onChange: (OverlayText) -> Unit) {
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(localized(alochat.app.R.string.drag_to_move_pinch_to_resize_twist_to_rotate), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextColors.forEach { c ->
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                        .border(if (o.color == c) 3.dp else 1.dp, if (o.color == c) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.3f), CircleShape)
                        .clickable { onChange(o.copy(color = c)) }
                )
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextStyleKind.entries.forEach { s -> FilterChip(o.style == s, { onChange(o.copy(style = s)) }, label = { Text(s.label) }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextFont.entries.forEach { f -> FilterChip(o.font == f, { onChange(o.copy(font = f)) }, label = { Text(f.label) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(localized(alochat.app.R.string.size), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(12.dp))
            Slider(o.size, { onChange(o.copy(size = it)) }, valueRange = 0.02f..0.25f, modifier = Modifier.weight(1f))
        }
        if (o.rotation != 0f) androidx.compose.material3.TextButton(onClick = { onChange(o.copy(rotation = 0f)) }) { Text(localized(alochat.app.R.string.straighten)) }
    }
}

/** Constant playback speed for an exported part. */
private class FixedSpeed(private val speed: Float) : SpeedProvider {
    override fun getSpeed(timeUs: Long) = speed
    override fun getNextSpeedChangeTimeUs(timeUs: Long) = androidx.media3.common.C.TIME_UNSET
}

/** Joins the parts (trimmed, sped up/down), burns in the text and scales/crops to [w]x[h] H.264. */
private suspend fun exportParts(
    ctx: android.content.Context,
    parts: List<VideoPart>,
    out: File,
    mute: Boolean,
    text: Bitmap?,
    overlay: OverlayText,
    w: Int,
    h: Int,
    soundFile: File?,
    soundOffset: Long,
    onProgress: (Float) -> Unit,
) {
    val video = mutableListOf<androidx.media3.common.Effect>(Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
    if (text != null) {
        val settings = StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor(overlay.pos.x * 2 - 1, 1 - overlay.pos.y * 2)
            .setRotationDegrees(-overlay.rotation)
            .build()
        video += OverlayEffect(ImmutableList.of<TextureOverlay>(BitmapOverlay.createStaticBitmapOverlay(text, settings)))
    }
    val items = parts.map { p ->
        EditedMediaItem.Builder(p.item())
            .setRemoveAudio(mute)
            .setEffects(Effects(listOf(), video))
            .apply { if (p.speed != 1f) setSpeed(FixedSpeed(p.speed)) }
            .build()
    }
    val totalMs = parts.sumOf { it.outMs }
    val sequences = mutableListOf(EditedMediaItemSequence.Builder(items).build())
    if (soundFile != null) {
        val audio = EditedMediaItem.Builder(
            ExoItem.Builder().setUri(Uri.fromFile(soundFile))
                .setClippingConfiguration(ExoItem.ClippingConfiguration.Builder().setStartPositionMs(soundOffset).setEndPositionMs(soundOffset + totalMs).build())
                .build()
        ).build()
        sequences += EditedMediaItemSequence.Builder(ImmutableList.of(audio)).build()
    }
    val bitrate = if (h >= 1920) 4_500_000 else 3_000_000
    withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(ctx)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(
                    DefaultEncoderFactory.Builder(ctx)
                        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build())
                        .build()
                )
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) = cont.resume(Unit)
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        android.util.Log.e("xdexport", "export failed", exportException)
                        cont.resumeWithException(ApiException(0, "Video processing failed"))
                    }
                })
                .build()
            transformer.start(Composition.Builder(sequences).build(), out.absolutePath)
            val holder = ProgressHolder()
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            val poll = object : Runnable {
                override fun run() {
                    if (!cont.isActive) return
                    if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                    handler.postDelayed(this, 200)
                }
            }
            handler.post(poll)
            cont.invokeOnCancellation { transformer.cancel() }
        }
    }
}

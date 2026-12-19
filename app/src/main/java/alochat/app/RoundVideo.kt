@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package alochat.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem as ExoItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

const val MAX_ROUND_MS = 60_000L
private const val MAX_VOICE_MS = 5 * 60_000L

enum class RecPhase { Idle, Recording, Preview }

/** What was recorded: a voice message (with waveform) or a round video message. */
data class RecResult(val file: File, val durationMs: Long, val wave: List<Int>?, val round: Boolean)

/**
 * Voice / round video recording for a composer. Tap the button switches the type, holding records,
 * releasing shows a preview (play, delete, send). Round videos can switch the camera while recording
 * (each camera run is a part; parts are joined for the preview).
 */
@Stable
class RecordCtl(private val ctx: Context, private val scope: CoroutineScope) {
    var round by mutableStateOf(false)
    var phase by mutableStateOf(RecPhase.Idle); private set
    var elapsed by mutableLongStateOf(0L); private set
    var front by mutableStateOf(true); private set
    var result by mutableStateOf<RecResult?>(null); private set
    var preparing by mutableStateOf(false); private set
    val voice = VoiceRecorder(ctx)
    val cam = CameraRecorder(ctx).apply { bitrate = 1_500_000 }
    private val parts = mutableListOf<File>()
    private var startedAt = 0L
    private var texture: SurfaceTexture? = null

    fun start() {
        cancel()
        startedAt = System.currentTimeMillis()
        elapsed = 0
        phase = RecPhase.Recording
        if (!round) runCatching { voice.start() }.onFailure { phase = RecPhase.Idle }
        // round: the camera starts when the preview surface is ready (onTexture)
    }

    /** Ticks the timer (and voice levels); stops at the limit. */
    suspend fun tick() {
        while (phase == RecPhase.Recording) {
            if (!round) voice.sample()
            elapsed = System.currentTimeMillis() - startedAt
            if (elapsed >= if (round) MAX_ROUND_MS else MAX_VOICE_MS) { stop(); break }
            delay(100)
        }
    }

    fun onTexture(t: SurfaceTexture) {
        texture = t
        if (phase != RecPhase.Recording || !round) return
        cam.open(t, front, want1080 = false, want60 = false, onReady = {
            runCatching { cam.start(File(ctx.cacheDir, "round_${System.nanoTime()}.mp4")) }
        }, onError = { scope.launch { cancel() } })
    }

    fun flip() {
        if (!round || phase != RecPhase.Recording) return
        cam.stop()?.let(parts::add)
        front = !front
        texture?.let(::onTexture)
    }

    fun stop() {
        if (phase != RecPhase.Recording) return
        val dur = System.currentTimeMillis() - startedAt
        if (!round) {
            val wave = voice.wave()
            val r = voice.stop()
            if (r == null || dur < 600) { r?.first?.delete(); phase = RecPhase.Idle; return }
            result = RecResult(r.first, r.second, wave, false)
            phase = RecPhase.Preview
            return
        }
        cam.stop()?.let(parts::add)
        cam.close()
        val ps = parts.toList()
        parts.clear()
        if (ps.isEmpty() || dur < 800) { ps.forEach { it.delete() }; phase = RecPhase.Idle; return }
        phase = RecPhase.Preview
        preparing = true
        scope.launch {
            val f = runCatching { if (ps.size == 1) ps[0] else joinVideos(ctx, ps).also { ps.forEach { p -> p.delete() } } }.getOrNull()
            preparing = false
            if (f == null) phase = RecPhase.Idle else result = RecResult(f, dur, null, true)
        }
    }

    /** Throws away whatever is being recorded or previewed. */
    fun cancel() {
        if (phase == RecPhase.Recording) {
            if (!round) voice.cancel() else { cam.stop()?.delete(); cam.close() }
        }
        parts.forEach { it.delete() }
        parts.clear()
        result?.file?.delete()
        result = null
        phase = RecPhase.Idle
    }

    /** The preview was sent: forget it (the caller removes the file after upload). */
    fun sent() { result = null; phase = RecPhase.Idle }

    fun release() { cancel(); cam.release() }
}

@Composable
fun rememberRecordCtl(): RecordCtl {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ctl = remember { RecordCtl(ctx, scope) }
    DisposableEffect(Unit) { onDispose { ctl.release() } }
    LaunchedEffect(ctl.phase) { if (ctl.phase == RecPhase.Recording) ctl.tick() }
    return ctl
}

/** Mic / round button: tap switches voice ↔ round, hold records, release stops (preview follows). */
@Composable
fun RecordButton(ctl: RecordCtl) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    fun granted(): Boolean {
        val need = if (ctl.round) listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else listOf(Manifest.permission.RECORD_AUDIO)
        val missing = need.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) perms.launch(missing.toTypedArray())
        return missing.isEmpty()
    }
    val recording = ctl.phase == RecPhase.Recording
    Box(
        Modifier.size(if (recording) 64.dp else 48.dp).clip(CircleShape)
            .background(if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val down = System.currentTimeMillis()
                    var started = false
                    val job = scope.launch {
                        delay(250)
                        if (granted()) { ctl.start(); started = true }
                    }
                    tryAwaitRelease()
                    job.cancel()
                    if (started || ctl.phase == RecPhase.Recording) ctl.stop()
                    else if (System.currentTimeMillis() - down < 250) ctl.round = !ctl.round  // short tap: switch type
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (ctl.round) Icons.Rounded.Videocam else Icons.Rounded.Mic,
            if (ctl.round) "Hold to record a video message, tap for voice" else "Hold to record a voice message, tap for video",
            tint = if (recording) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
        )
    }
    if (recording && ctl.round) RoundCameraPopup(ctl)
}

/** Replaces the text field while recording: red dot, time and voice levels. */
@Composable
fun RowScope.RecordingInfo(ctl: RecordCtl) {
    Row(Modifier.weight(1f).height(48.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.error, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(fmtMs(ctl.elapsed), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.width(12.dp))
        if (!ctl.round) Row(Modifier.weight(1f).height(28.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            ctl.voice.levels.takeLast(30).forEach { lv -> Box(Modifier.width(3.dp).height((4 + lv).dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))) }
        } else Text(localized(alochat.app.R.string.release_to_stop), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
    }
}

/** After recording: listen/watch, delete or send. */
@Composable
fun RecordPreview(ctl: RecordCtl, sending: Boolean, onSend: (RecResult) -> Unit) {
    val r = ctl.result
    val round = ctl.round
    Column(Modifier.fillMaxWidth()) {
        // a round video gets a big circle above the buttons, like it will look in the chat
        if (round) Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
            if (r == null) Box(Modifier.size(240.dp).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) { LoadingIndicator() }
            else RoundVideo(Uri.fromFile(r.file).toString(), 240.dp)
        }
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ctl::cancel, enabled = !sending) { Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                when {
                    round -> Text(r?.let { fmtMs(it.durationMs) } ?: "", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 4.dp))
                    r == null -> LoadingIndicator(Modifier.size(32.dp))
                    else -> VoiceBubble(r.file, r.durationMs, r.wave ?: List(48) { 3 }, MaterialTheme.colorScheme.onSurface)
                }
            }
            FilledIconButton(onClick = { r?.let(onSend) }, enabled = r != null && !sending) {
                if (sending) LoadingIndicator(Modifier.size(20.dp)) else Icon(Icons.AutoMirrored.Rounded.Send, "Send")
            }
        }
    }
}

/** Round camera over the chat while recording a video message, with a camera switch. */
@Composable
private fun RoundCameraPopup(ctl: RecordCtl) {
    // not focusable: the finger holding the record button keeps its gesture
    Popup(alignment = Alignment.Center, properties = PopupProperties(focusable = false)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                AndroidView(
                    factory = {
                        TextureView(it).apply {
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) { ctl.onTexture(s) }
                                override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) { cropToCircle(this@apply, ctl.cam.size.width, ctl.cam.size.height) }
                                override fun onSurfaceTextureDestroyed(s: SurfaceTexture) = true
                                override fun onSurfaceTextureUpdated(s: SurfaceTexture) { cropToCircle(this@apply, ctl.cam.size.width, ctl.cam.size.height) }
                            }
                        }
                    },
                    modifier = Modifier.size(260.dp).clip(CircleShape).background(Color.Black),
                )
                CircularProgressIndicator(
                    progress = { (ctl.elapsed.toFloat() / MAX_ROUND_MS).coerceIn(0f, 1f) },
                    modifier = Modifier.size(272.dp), strokeWidth = 4.dp,
                    color = MaterialTheme.colorScheme.error, trackColor = Color.Transparent,
                )
            }
            Spacer(Modifier.height(16.dp))
            FilledTonalIconButton(onClick = ctl::flip, modifier = Modifier.size(52.dp)) { Icon(Icons.Rounded.FlipCameraAndroid, "Switch camera") }
        }
    }
}

/** Center-crops the rotated camera buffer to fill a square view (shown as a circle). */
private fun cropToCircle(v: TextureView, bufW: Int, bufH: Int) {
    val vw = v.width.toFloat()
    val vh = v.height.toFloat()
    if (vw == 0f || vh == 0f) return
    val ratio = bufH.toFloat() / bufW // portrait width/height
    val m = Matrix()
    if (vw / vh > ratio) m.setScale(1f, (vw / ratio) / vh, vw / 2, vh / 2)
    else m.setScale((vh * ratio) / vw, 1f, vw / 2, vh / 2)
    v.setTransform(m)
}

/**
 * Round video message player: plays muted in a loop; tap plays it with sound from the start
 * (tap again to pause). A ring shows the progress.
 */
@Composable
fun RoundVideo(uri: String?, size: Dp = 220.dp) {
    val ctx = LocalContext.current
    var sound by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val player = remember(uri) {
        uri?.let { u ->
            ExoPlayer.Builder(ctx).build().apply {
                setMediaItem(ExoItem.fromUri(u))
                repeatMode = Player.REPEAT_MODE_ALL
                volume = 0f
                prepare()
                playWhenReady = true
            }
        }
    }
    DisposableEffect(player) { onDispose { player?.release() } }
    if (player == null) {
        alochat.core.ui.LoadingBox(Modifier.size(size))
        return
    }
    alochat.core.ui.PauseInBackground(player) { true }
    LaunchedEffect(player) {
        while (true) {
            if (player.duration > 0) progress = player.currentPosition.toFloat() / player.duration
            delay(100)
        }
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(Color.Black).clickable {
            if (!sound) { sound = true; player.volume = 1f; player.repeatMode = Player.REPEAT_MODE_OFF; player.seekTo(0); player.play() }
            else if (player.isPlaying) player.pause() else player.play()
        },
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { PlayerView(it).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM; this.player = player } },
            modifier = Modifier.fillMaxSize(),
        )
        if (sound) CircularProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxSize(), strokeWidth = 3.dp, color = Color.White, trackColor = Color.Transparent)
        if (!sound) Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.45f), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) {
            Icon(Icons.Rounded.VolumeOff, "Muted", tint = Color.White, modifier = Modifier.padding(4.dp).size(16.dp))
        }
    }
    // after the sound playthrough ends, go back to a silent loop
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) { sound = false; player.volume = 0f; player.repeatMode = Player.REPEAT_MODE_ALL; player.seekTo(0); player.play() }
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
}

/** Joins the round video parts (camera switches) into one file. */
private suspend fun joinVideos(ctx: Context, parts: List<File>): File {
    val out = File(ctx.cacheDir, "round_${System.nanoTime()}.mp4")
    val items = parts.map { androidx.media3.transformer.EditedMediaItem.Builder(ExoItem.fromUri(Uri.fromFile(it))).build() }
    withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val tr = androidx.media3.transformer.Transformer.Builder(ctx)
                .addListener(object : androidx.media3.transformer.Transformer.Listener {
                    override fun onCompleted(c: androidx.media3.transformer.Composition, r: androidx.media3.transformer.ExportResult) = cont.resume(Unit)
                    override fun onError(c: androidx.media3.transformer.Composition, r: androidx.media3.transformer.ExportResult, e: androidx.media3.transformer.ExportException) =
                        cont.resumeWithException(e)
                })
                .build()
            tr.start(
                androidx.media3.transformer.Composition.Builder(
                    ImmutableList.of(androidx.media3.transformer.EditedMediaItemSequence.Builder(items).build())
                ).build(),
                out.absolutePath,
            )
            cont.invokeOnCancellation { tr.cancel() }
        }
    }
    return out
}

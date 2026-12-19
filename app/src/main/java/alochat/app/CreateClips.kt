@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package alochat.app

import alochat.core.ui.LocalSnack
import alochat.core.ui.act

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.scale
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.os.Build
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem as ExoItem
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import alochat.core.Clip
import alochat.core.LocalMedia
import alochat.core.MediaItem
import alochat.core.MediaPrep
import alochat.core.json
import java.io.File
import kotlin.math.max

const val MAX_CLIP_MS = 30_000L
const val MAX_PHOTOS = 10

/** Photos collected for a photo post (from camera or gallery). */
object PhotoDraft {
    val items = mutableStateListOf<LocalMedia>()
    fun clear() {
        items.forEach { it.file.delete() }
        items.clear()
    }
}

// ---------------- camera ----------------

@Composable
fun CameraScreen(nav: Nav, photoMode: Boolean = false, story: Boolean = false, onVideo: (String, alochat.core.Sound?, Long) -> Unit) {
    KeepScreenOn()
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val prefs by app.prefs.state.collectAsState()
    val recorder = remember { CameraRecorder(ctx) }
    var granted by remember {
        mutableStateOf(
            listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                .all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
        )
    }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        granted = r.values.all { it }
    }
    LaunchedEffect(Unit) { if (!granted) perms.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }
    DisposableEffect(Unit) { onDispose { recorder.release() } }

    var photo by remember { mutableStateOf(photoMode) }
    var front by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var texture by remember { mutableStateOf<SurfaceTexture?>(null) }
    var view by remember { mutableStateOf<TextureView?>(null) }
    var info by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(false) }
    var zoomLabel by remember { mutableFloatStateOf(1f) }
    var paused by remember { mutableStateOf(false) }
    var sound by remember { mutableStateOf<Pair<alochat.core.Sound, Long>?>(null) }
    var picking by remember { mutableStateOf(false) }
    val soundPlayer = remember { ExoPlayer.Builder(ctx).build() }
    DisposableEffect(Unit) { onDispose { soundPlayer.release() } }
    LaunchedEffect(sound) {
        val s = sound ?: return@LaunchedEffect
        soundPlayer.setMediaItem(ExoItem.fromUri(s.first.url)); soundPlayer.prepare(); soundPlayer.seekTo(s.second)
    }

    val galleryVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val f = File(ctx.cacheDir, "pick_${System.nanoTime()}.mp4")
            ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { i.copyTo(it) } }
            onVideo(f.absolutePath, sound?.first, sound?.second ?: 0L)
        }
    }

    // each press of record/resume makes a new part (file); Back while paused drops the last part
    val parts = remember { mutableStateListOf<Pair<File, Long>>() }
    var partStart by remember { mutableLongStateOf(0L) }
    fun startPart(): Boolean = runCatching {
        recorder.start(File(ctx.cacheDir, "rec_${System.nanoTime()}.mp4"))
        partStart = elapsed
        recording = true
        paused = false
        sound?.let { soundPlayer.seekTo(it.second + elapsed); soundPlayer.play() }
    }.onFailure { info = "Recording failed" }.isSuccess
    fun endPart() {
        val f = recorder.stop()
        soundPlayer.pause()
        if (f != null) parts += f to (elapsed - partStart) else elapsed = partStart
    }
    fun dropLastPart() {
        val (f, ms) = parts.removeLastOrNull() ?: return
        f.delete()
        elapsed = (elapsed - ms).coerceAtLeast(0)
        if (parts.isEmpty()) { recording = false; paused = false; elapsed = 0 }
    }
    fun stop() {
        if (!paused) endPart()
        recording = false
        paused = false
        soundPlayer.pause()
        val files = parts.map { it.first }
        parts.clear()
        if (files.isNotEmpty()) onVideo(files.joinToString("|") { it.absolutePath }, sound?.first, sound?.second ?: 0L)
    }
    androidx.activity.compose.BackHandler(enabled = recording && paused && parts.isNotEmpty()) { dropLastPart() }

    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var posting by remember { mutableStateOf(false) }
    var storyEdit by remember { mutableStateOf<File?>(null) }
    fun postStoryFile(f: File, mime: String) {
        posting = true
        scope.act(snack) {
            try {
                postStory(app, f, mime)
                f.delete()
                nav.backToHome()
            } finally {
                posting = false
            }
        }
    }
    val storyGallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (ctx.contentResolver.getType(uri)?.startsWith("video/") == true) {
            val f = File(ctx.cacheDir, "pick_${System.nanoTime()}.mp4")
            ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { i.copyTo(it) } }
            onVideo(f.absolutePath, sound?.first, sound?.second ?: 0L)
        } else scope.act(snack) {
            storyEdit = MediaPrep.prepare(ctx, uri).file
        }
    }

    fun shoot() {
        val v = view ?: return
        if (!story && PhotoDraft.items.size >= MAX_PHOTOS) return
        val bmp = v.bitmap ?: return
        flash = true
        // scaling and encoding are slow: do them off the main thread
        scope.launch {
            val (f, out) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val scale = 1600f / max(bmp.width, bmp.height)
                val out = if (scale < 1f) bmp.scale((bmp.width * scale).toInt(), (bmp.height * scale).toInt()) else bmp
                val f = File(ctx.cacheDir, "outbox/shot_${System.nanoTime()}.webp").apply { parentFile?.mkdirs() }
                f.outputStream().use {
                    @Suppress("DEPRECATION")
                    out.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 88, it)
                }
                f to out
            }
            if (story) storyEdit = f
            else PhotoDraft.items.add(LocalMedia(f, "image/webp", "image", out.width, out.height))
        }
    }

    LaunchedEffect(texture, front, granted, prefs.quality1080, prefs.fps60) {
        val t = texture ?: return@LaunchedEffect
        if (!granted) return@LaunchedEffect
        ready = false
        zoomLabel = 1f
        recorder.open(t, front, prefs.quality1080, prefs.fps60, onReady = {
            ready = true
            info = "${recorder.size.height}p · ${recorder.fps} fps"
            view?.post { view?.let { v -> fitPreview(v, recorder.size.width, recorder.size.height) } }
        }, onError = { info = it })
    }
    LaunchedEffect(recording, paused) {
        if (!recording || paused) return@LaunchedEffect
        var last = System.currentTimeMillis()
        while (recording && !paused) {
            val now = System.currentTimeMillis()
            elapsed += now - last
            last = now
            if (elapsed >= MAX_CLIP_MS) { stop(); break }
            delay(50)
        }
    }
    LaunchedEffect(flash) { if (flash) { delay(120); flash = false } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            AndroidView(
                factory = {
                    TextureView(it).apply {
                        view = this
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) { texture = s }
                            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {
                                fitPreview(this@apply, recorder.size.width, recorder.size.height)
                            }
                            override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { texture = null; recorder.close(); return true }
                            override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            // pinch to zoom
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                detectTransformGestures { _, _, z, _ -> if (z != 1f) { recorder.setZoom(recorder.zoom * z); zoomLabel = recorder.zoom } }
            })
            if (flash) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.6f)))
        } else {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(localized(alochat.app.R.string.camera_and_microphone_access_is_needed), color = Color.White)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { perms.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }, shapes = ButtonDefaults.shapes()) {
                    Text(localized(alochat.app.R.string.allow))
                }
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { recorder.close(); nav.back() }) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            if (!photo && !recording) {
                Surface(onClick = { picking = true }, shape = RoundedCornerShape(16.dp), color = Color.Black.copy(alpha = 0.45f)) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(sound?.first?.title ?: "Add sound", color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            } else Text(if (photo) "" else info, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.weight(1f))
            IconToggleButton(torch, { torch = it; recorder.setTorch(it) }, enabled = recorder.hasFlash) {
                Icon(if (torch) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff, "Flash", tint = Color.White)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            if (ready && recorder.maxZoom > 1f) {
                Surface(
                    onClick = {
                        val next = if (zoomLabel < 1.9f) minOf(2f, recorder.maxZoom) else 1f
                        recorder.setZoom(next); zoomLabel = recorder.zoom
                    },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp).size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(localized(alochat.app.R.string.text_1fx).format(zoomLabel).replace(".0x", "x"), color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (recording && paused && parts.isNotEmpty()) {
                    // on pause: erase the last recorded part (same as the Back button)
                    FilledTonalIconButton(onClick = { dropLastPart() }, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.Backspace, "Delete last part")
                    }
                } else if (story) {
                    FilledTonalIconButton(
                        onClick = { storyGallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        enabled = !recording && !posting,
                        modifier = Modifier.size(52.dp),
                    ) { if (posting) LoadingIndicator(Modifier.size(24.dp)) else Icon(Icons.Rounded.PhotoLibrary, "Gallery") }
                } else if (photo) {
                    BadgedBox(badge = { if (PhotoDraft.items.isNotEmpty()) Badge { Text("${PhotoDraft.items.size}") } }) {
                        FilledTonalIconButton(onClick = { nav.photoClip() }, modifier = Modifier.size(52.dp)) {
                            Icon(Icons.Rounded.PhotoLibrary, "Photos")
                        }
                    }
                } else {
                    FilledTonalIconButton(
                        onClick = { galleryVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                        enabled = !recording,
                        modifier = Modifier.size(52.dp),
                    ) { Icon(Icons.Rounded.PhotoLibrary, "Gallery") }
                }
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(88.dp)) {
                    if (recording) CircularWavyProgressIndicator(progress = { elapsed / MAX_CLIP_MS.toFloat() }, modifier = Modifier.size(88.dp))
                    val shape = if (recording && !paused) RoundedCornerShape(14.dp) else CircleShape
                    Surface(
                        onClick = {
                            when {
                                !ready -> Unit
                                photo -> shoot()
                                recording && !paused -> { endPart(); paused = true }
                                recording && paused -> { if (elapsed < MAX_CLIP_MS) startPart() }
                                else -> {
                                    elapsed = 0
                                    parts.forEach { it.first.delete() }
                                    parts.clear()
                                    startPart()
                                }
                            }
                        },
                        shape = shape,
                        color = if (photo) Color.White else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(if (recording && !paused) 36.dp else 68.dp).border(4.dp, Color.White.copy(alpha = 0.7f), shape),
                    ) {}
                }
                if (recording) {
                    androidx.compose.material3.FilledIconButton(onClick = { stop() }, enabled = elapsed > 800 || parts.isNotEmpty(), modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Rounded.Check, "Done")
                    }
                } else {
                    FilledTonalIconButton(onClick = { front = !front; torch = false }, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Rounded.FlipCameraAndroid, "Switch camera")
                    }
                }
            }
            if (!recording) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center) {
                    listOf(false to "Video", true to "Photo").forEach { (p, label) ->
                        Text(
                            label,
                            color = if (photo == p) Color.White else Color.White.copy(alpha = 0.55f),
                            fontWeight = if (photo == p) FontWeight.Bold else null,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { photo = p }.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    Text(
                        "Text",
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { recorder.close(); nav.textMode(story) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
        if (picking) SoundPicker(sound, onPick = { s, o -> sound = s to o }, onClear = { sound = null }, onDismiss = { picking = false })
        storyEdit?.let { src ->
            ImageEditorDialog(src, doneLabel = "Share story", onDone = { edited -> storyEdit = null; src.delete(); postStoryFile(edited, "image/webp") }, onCancel = { storyEdit = null; src.delete() })
        }
        if (recording) {
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // recorded parts, like a segmented story bar; the live part grows at the end
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    parts.forEach { (_, ms) ->
                        Box(Modifier.weight(ms.coerceAtLeast(1).toFloat()).fillMaxSize().background(Color.White, RoundedCornerShape(2.dp)))
                    }
                    val live = if (paused) 0L else elapsed - partStart
                    if (live > 0) Box(Modifier.weight(live.toFloat()).fillMaxSize().background(MaterialTheme.colorScheme.error, RoundedCornerShape(2.dp)))
                    val left = (MAX_CLIP_MS - elapsed).coerceAtLeast(0)
                    if (left > 0) Box(Modifier.weight(left.toFloat()).fillMaxSize().background(Color.White.copy(alpha = 0.25f), RoundedCornerShape(2.dp)))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    (if (paused) "Paused · " else "") + "%d:%02d".format(elapsed / 60000, (elapsed / 1000) % 60),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.background(MaterialTheme.colorScheme.error, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                )
                if (paused && parts.isNotEmpty()) Text(
                    "Tap ⌫ or Back to delete the last part", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** Center-crops the rotated (portrait) camera buffer into the TextureView. */
private fun fitPreview(v: TextureView, bufW: Int, bufH: Int) {
    val vw = v.width.toFloat()
    val vh = v.height.toFloat()
    if (vw == 0f || vh == 0f) return
    val ratio = bufH.toFloat() / bufW // portrait width/height
    val m = Matrix()
    if (vw / vh > ratio) m.setScale(1f, (vw / ratio) / vh, vw / 2, vh / 2)
    else m.setScale((vh * ratio) / vw, 1f, vw / 2, vh / 2)
    v.setTransform(m)
}

// ---------------- photo mode ----------------

@Composable
fun PhotoClipScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val photos = PhotoDraft.items
    var captionField by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    val caption = captionField.text
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var editIndex by remember { mutableStateOf<Int?>(null) }
    editIndex?.let { i ->
        photos.getOrNull(i)?.let { p ->
            ImageEditorDialog(p.file, onDone = { f -> p.file.delete(); photos[i] = LocalMedia(f, "image/webp", "image", null, null); editIndex = null }, onCancel = { editIndex = null })
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
        scope.act(snack) {
            for (u in uris.take(MAX_PHOTOS - photos.size)) {
                val m = withContext(Dispatchers.IO) { MediaPrep.prepare(ctx, u) }
                if (m.kind == "image" || m.kind == "gif") photos.add(m)
            }
        }
    }
    Scaffold(
        topBar = { BackTopBar("Photo post", nav::back, subtitle = "${photos.size}/$MAX_PHOTOS") },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().imePadding().padding(16.dp)) {
                if (busy) LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
                Button(
                    onClick = {
                        busy = true
                        scope.act(snack) {
                            try {
                                val ids = photos.toList().mapIndexed { i, p ->
                                    progress = i / photos.size.toFloat()
                                    app.api.upload<MediaItem>("/media", p.file, p.mime, mapOf("clip" to "true")).id
                                }
                                app.api.post<Clip>("/clips", json("kind" to "photo", "caption" to caption, "media_ids" to ids))
                                PhotoDraft.clear()
                                nav.backToHome()
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = photos.isNotEmpty() && !busy,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text(localized(alochat.app.R.string.post)) }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(horizontal = 16.dp)) {
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(photos) { i, p ->
                    Box(Modifier.aspectRatio(0.75f).clip(RoundedCornerShape(12.dp)).clickable { editIndex = i }) {
                        AsyncImage(p.file, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        IconButton(onClick = { photos.remove(p); p.file.delete() }, modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
                            Icon(Icons.Rounded.Close, "Remove", tint = Color.White, modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(4.dp))
                        }
                    }
                }
                if (photos.size < MAX_PHOTOS) {
                    item {
                        AddTile(Icons.Rounded.PhotoCamera, "Camera") { nav.cameraPhoto() }
                    }
                    item {
                        AddTile(Icons.Rounded.PhotoLibrary, "Gallery") { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    }
                }
            }
            FormatBar(captionField, { captionField = it })
            OutlinedTextField(
                captionField, { if (it.text.length <= alochat.core.Limits.CAPTION) captionField = it },
                label = { Text(localized(alochat.app.R.string.description)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun AddTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.aspectRatio(0.75f)) {
        Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null)
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

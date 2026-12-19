@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package alochat.app

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import alochat.core.ApiException
import alochat.core.bytes
import alochat.core.ui.LocalSnack
import alochat.core.ui.tapOrHold
import alochat.core.ui.userMessage
import java.io.File

private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "amr", "3gp", "mka", "weba")

fun isAudioName(name: String?, mime: String? = null): Boolean =
    mime?.startsWith("audio/") == true || name?.substringAfterLast('.', "")?.lowercase() in AUDIO_EXT

/** Safe on-disk name that keeps the extension (other apps pick the viewer by it). */
private fun diskName(name: String): String =
    name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().ifEmpty { "file" }.take(100)

/** Where received chat files live; shared through the FileProvider ("files/"). */
fun fileCacheFor(ctx: Context, id: String, name: String): File = File(ctx.cacheDir, "files/$id/${diskName(name)}")

private val downloadLocks = HashMap<String, Mutex>()

/** Downloads a plain (group/channel) file once into the cache. */
suspend fun downloadPlainFile(app: AloApp, ctx: Context, id: String, name: String, url: String): File {
    val out = fileCacheFor(ctx, id, name)
    val lock = synchronized(downloadLocks) { downloadLocks.getOrPut(id) { Mutex() } }
    return lock.withLock {
        if (out.exists()) return@withLock out
        withContext(Dispatchers.IO) {
            out.parentFile?.mkdirs()
            val tmp = File(out.parentFile, ".part")
            app.api.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) throw ApiException(r.code, "Download failed")
                r.body.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            }
            tmp.renameTo(out)
            out
        }
    }
}

/** Copies a received file into the phone's Downloads/aloChat folder (app folder on Android 9). Returns where. */
suspend fun saveToDownloads(ctx: Context, f: File, name: String): String = withContext(Dispatchers.IO) {
    val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
        ?: "application/octet-stream"
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val cr = ctx.contentResolver
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/aloChat")
            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = cr.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw ApiException(0, "Can't save the file")
        cr.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
        cr.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        "Downloads/aloChat"
    } else {
        val dir = File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "aloChat").apply { mkdirs() }
        f.copyTo(File(dir, diskName(name)), overwrite = true)
        dir.path
    }
}

/** Opens a downloaded file in another app ("Open with…"). */
fun openFile(ctx: Context, f: File, name: String) {
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
        ?: "application/octet-stream"
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { ctx.startActivity(Intent.createChooser(view, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { android.widget.Toast.makeText(ctx, "No app can open this file", android.widget.Toast.LENGTH_SHORT).show() }
}

/**
 * A file attachment in a message: icon, name and size. Music plays right in the chat;
 * anything else downloads on tap and opens with another app. [fetch] returns the local file.
 */
@Composable
fun FileCard(name: String, size: Long, tint: Color, expired: Boolean = false, mediaId: String = "", fetch: suspend () -> File) {
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    if (!expired && mediaId.isNotEmpty() && isAudioName(name)) {
        AudioFileCard(name, size, tint, mediaId, fetch)
        return
    }
    Row(
        Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(14.dp))
            .tapOrHold(enabled = !busy && !expired) {
                busy = true
                scope.launch {
                    runCatching { fetch() }.onSuccess { openFile(ctx, it, name) }.onFailure { snack.showSnackbar(it.userMessage()) }
                    busy = false
                }
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            if (busy) LoadingIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary)
            else Icon(Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.onPrimary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(name, color = tint, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.MiddleEllipsis)
            Text(
                if (expired) "Expired" else bytes(size), style = MaterialTheme.typography.labelSmall,
                color = tint.copy(alpha = 0.7f),
            )
        }
        if (!expired) SaveFileButton(name, tint, fetch)
    }
}

/**
 * Plays chat audio through the app music player (background playback, mini player, queue).
 * Provided by chat screens: given an attachment id, loads the chat's audio files as the queue and starts it.
 */
val LocalAudioQueue = androidx.compose.runtime.staticCompositionLocalOf<(String) -> Unit> { {} }

/** Stable player id for a chat attachment (music library ids are positive). */
fun chatTrackId(mediaId: String): Long = -((mediaId.hashCode().toLong() and 0x7fffffff) + 1)

/** Chat audio as a queue entry. */
fun chatTrack(mediaId: String, name: String, artist: String, uri: String) =
    alochat.core.Sound(chatTrackId(mediaId), name.substringBeforeLast('.').ifBlank { name }, artist, uri)

/** Music file in a message: same player as Music — play/pause, seek, and it keeps playing in the background. */
@Composable
private fun AudioFileCard(name: String, size: Long, tint: Color, mediaId: String, fetch: suspend () -> File) {
    val app = LocalContext.current.xd
    val start = LocalAudioQueue.current
    val music by app.music.state.collectAsState()
    val current = music.current?.id == chatTrackId(mediaId)
    val playing = current && music.playing
    var loading by remember { mutableStateOf(false) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(current, playing) {
        if (current) loading = false
        while (current) {
            val (p, d) = app.music.position(); pos = p; dur = d
            delay(250)
        }
    }
    Row(Modifier.widthIn(min = 240.dp, max = 300.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                .clickable(enabled = !loading) { if (current) app.music.toggle() else { loading = true; start(mediaId) } },
            contentAlignment = Alignment.Center,
        ) {
            if (loading && !current) LoadingIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary)
            else Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = MaterialTheme.colorScheme.onPrimary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name.substringBeforeLast('.'), color = tint, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (current && dur > 0) {
                Slider(
                    value = dragging ?: (pos.toFloat() / dur).coerceIn(0f, 1f),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = { dragging?.let { v -> app.music.seek((v * dur).toLong()) }; dragging = null },
                    colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint, inactiveTrackColor = tint.copy(alpha = 0.25f)),
                    modifier = Modifier.height(20.dp),
                )
                Text("${fmtMs(pos)} / ${fmtMs(dur)}", style = MaterialTheme.typography.labelSmall, color = tint.copy(alpha = 0.7f))
            } else {
                Text(bytes(size), style = MaterialTheme.typography.labelSmall, color = tint.copy(alpha = 0.7f))
            }
        }
        SaveFileButton(name, tint, fetch)
    }
    // a failed start never reports back; stop the spinner after a while
    LaunchedEffect(loading) { if (loading) { delay(15_000); loading = false } }
}
/** Download icon on a file card: saves it to Downloads/aloChat. */
@Composable
private fun SaveFileButton(name: String, tint: Color, fetch: suspend () -> File) {
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    androidx.compose.material3.IconButton(onClick = {
        busy = true
        scope.launch {
            runCatching { saveToDownloads(ctx, fetch(), name) }
                .onSuccess { snack.showSnackbar("Saved to $it") }
                .onFailure { snack.showSnackbar(it.userMessage()) }
            busy = false
        }
    }, enabled = !busy) {
        if (busy) LoadingIndicator(Modifier.size(20.dp)) else Icon(Icons.Rounded.Download, "Save", tint = tint.copy(alpha = 0.8f))
    }
}
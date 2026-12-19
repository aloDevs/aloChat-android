package alochat.app

import alochat.core.ui.userMessage

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import alochat.core.Crypto
import alochat.core.LocalMedia
import alochat.core.MediaItem
import alochat.core.MediaPrep
import java.io.File

const val MAX_ATTACHMENTS = 4

/**
 * State for picking and previewing up to 4 attachments: photos/videos (system picker, built-in gallery, camera)
 * and files. [launch] opens the system photo picker, [pickFile] the document picker, [takePhoto] the camera.
 */
class AttachmentState(
    val items: SnapshotStateList<LocalMedia>,
    val launch: () -> Unit,
    val pickFile: () -> Unit,
    val takePhoto: () -> Unit,
    val addUris: (List<Uri>) -> Unit,
) {
    val full get() = items.size >= MAX_ATTACHMENTS
    val left get() = (MAX_ATTACHMENTS - items.size).coerceAtLeast(0)
    fun clear() {
        items.forEach { it.file.delete() }
        items.clear()
    }
}

@Composable
fun rememberAttachments(snack: SnackbarHostState): AttachmentState {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = remember { mutableStateListOf<LocalMedia>() }
    fun add(uris: List<Uri>) {
        scope.launch {
            for (uri in uris.take(MAX_ATTACHMENTS - items.size)) {
                try {
                    items.add(MediaPrep.prepare(ctx, uri))
                } catch (e: Exception) {
                    snack.showSnackbar(e.userMessage())
                }
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_ATTACHMENTS)) { uris -> add(uris) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch {
            for (uri in uris.take(MAX_ATTACHMENTS - items.size)) {
                try {
                    items.add(MediaPrep.prepareFile(ctx, uri))
                } catch (e: Exception) {
                    snack.showSnackbar(e.userMessage())
                }
            }
        }
    }
    // camera shot goes to cache/camera (shared with the camera app through the FileProvider)
    var shot by remember { androidx.compose.runtime.mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> shot?.let { if (ok) add(listOf(it)) } }
    fun launchCamera() {
        val f = File(ctx.cacheDir, "camera/${System.nanoTime()}.jpg").apply { parentFile?.mkdirs() }
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        shot = uri
        runCatching { camera.launch(uri) }.onFailure { scope.launch { snack.showSnackbar(localized(alochat.app.R.string.no_camera_app)) } }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) launchCamera() }
    return remember {
        AttachmentState(
            items,
            launch = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            pickFile = { files.launch(arrayOf("*/*")) },
            takePhoto = {
                if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) launchCamera()
                else cameraPermission.launch(android.Manifest.permission.CAMERA)
            },
            addUris = { add(it) },
        )
    }
}

@Composable
fun AttachmentStrip(state: AttachmentState, modifier: Modifier = Modifier) {
    if (state.items.isEmpty()) return
    var editing by remember { androidx.compose.runtime.mutableStateOf<LocalMedia?>(null) }
    editing?.let { m ->
        ImageEditorDialog(m.file, onDone = { f ->
            val i = state.items.indexOf(m)
            if (i >= 0) state.items[i] = LocalMedia(f, "image/webp", "image", null, null)
            m.file.delete(); editing = null
        }, onCancel = { editing = null })
    }
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.items.toList().forEach { m ->
            if (m.kind == "file") {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(Modifier.height(88.dp).widthIn(max = 220.dp).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (isAudioName(m.name, m.mime)) Icons.Rounded.MusicNote else Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f, fill = false)) {
                            Text(m.name ?: "file", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(alochat.core.bytes(m.file.length()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { state.items.remove(m); m.file.delete() }) { Icon(Icons.Rounded.Close, "Remove") }
                    }
                }
                return@forEach
            }
            Box(
                Modifier.size(88.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(enabled = m.kind == "image") { editing = m }
            ) {
                AsyncImage(m.file, null, contentScale = ContentScale.Crop, modifier = Modifier.size(88.dp))
                if (m.kind == "video") {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center))
                }
                Surface(
                    onClick = { state.items.remove(m); m.file.delete() },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp),
                ) { Icon(Icons.Rounded.Close, "Remove", tint = Color.White, modifier = Modifier.padding(4.dp)) }
            }
        }
    }
}

/** Uploads plain attachments; returns server media ids in order. */
suspend fun uploadPlain(app: AloApp, items: List<LocalMedia>): List<String> =
    items.map {
        if (it.kind == "file") app.api.upload<MediaItem>("/media", it.file, "application/octet-stream", mapOf("name" to (it.name ?: "file"))).id
        else app.api.upload<MediaItem>("/media", it.file, it.mime).id
    }

/** Encrypted attachment reference stored inside a DM payload. */
@kotlinx.serialization.Serializable
data class DmMedia(
    val id: String,
    val k: String,
    val mime: String,
    val kind: String,
    val w: Int? = null,
    val h: Int? = null,
    val d: Long? = null,
    val wv: List<Int>? = null,
    /** file name and size for kind "file" */
    val n: String? = null,
    val sz: Long? = null,
)

@kotlinx.serialization.Serializable
data class DmPayload(
    val t: String = "",
    val m: List<DmMedia> = emptyList(),
    val s: ShareRef? = null,
    val r: ReplyRef? = null,
    /** forwarded from (display name) */
    val f: String? = null,
    /** forwarded from (user id), so a forward into a group/channel keeps the original author */
    val fu: Long? = null,
)

/** Quoted message inside an encrypted payload. */
@kotlinx.serialization.Serializable
data class ReplyRef(val id: Long, val from: Long, val text: String)

/** Encrypts each file with its own key, uploads the ciphertext and returns the references. */
suspend fun uploadEncrypted(app: AloApp, ctx: Context, items: List<LocalMedia>): List<DmMedia> =
    items.map { m ->
        val key = Crypto.random(32)
        val enc = File(ctx.cacheDir, "outbox/${System.nanoTime()}.bin")
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            enc.parentFile?.mkdirs()
            enc.writeBytes(Crypto.seal(key, m.file.readBytes()))
        }
        try {
            val res = app.api.upload<MediaItem>("/media", enc, "application/octet-stream", mapOf("encrypted" to "true"))
            DmMedia(res.id, Crypto.b64(key), m.mime, m.kind, m.width, m.height,
                n = m.name, sz = if (m.kind == "file") m.file.length() else null)
        } finally {
            enc.delete()
        }
    }

@Suppress("unused")
private fun Uri.isVideo(ctx: Context) = ctx.contentResolver.getType(this)?.startsWith("video/") == true

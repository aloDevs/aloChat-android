@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package alochat.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/** A local attachment ready for upload. kind "file" = a document/audio sent as is, with its original [name]. */
data class LocalMedia(val file: File, val mime: String, val kind: String, val width: Int?, val height: Int?, val name: String? = null)

object MediaPrep {
    private const val MAX_SIDE = 1600

    /** Compresses photos to WebP; GIF and MP4 are passed through. Enforces the 5 MB limit. */
    suspend fun prepare(context: Context, uri: Uri): LocalMedia = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val mime = cr.getType(uri) ?: "application/octet-stream"
        val dir = File(context.cacheDir, "outbox").apply { mkdirs() }
        when {
            mime == "image/gif" -> copyRaw(context, uri, File(dir, "${System.nanoTime()}.gif"), "image/gif", "gif")
            mime.startsWith("video/") -> {
                val raw = copyRaw(context, uri, File(dir, "${System.nanoTime()}_raw.mp4"), "video/mp4", "video", limit = 200L * 1024 * 1024)
                val out = File(dir, "${System.nanoTime()}.mp4")
                val (w, h) = videoSize(raw.file)
                if (raw.file.length() > 2 * 1024 * 1024 || minOf(w, h) > 720 || mime != "video/mp4") {
                    compressVideo(context, raw.file, out, w, h)
                    raw.file.delete()
                } else raw.file.renameTo(out)
                if (out.length() > Config.MAX_UPLOAD) {
                    out.delete()
                    throw ApiException(413, "Video is larger than 5 MB even after compression. Make it shorter.")
                }
                LocalMedia(out, "video/mp4", "video", null, null)
            }
            mime.startsWith("image/") -> {
                val src = ImageDecoder.createSource(cr, uri)
                val bmp = ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val scale = MAX_SIDE.toFloat() / max(w, h)
                    if (scale < 1f) decoder.setTargetSize((w * scale).toInt(), (h * scale).toInt())
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
                val out = File(dir, "${System.nanoTime()}.webp")
                out.outputStream().use {
                    @Suppress("DEPRECATION")
                    val fmt = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                    bmp.compress(fmt, 85, it)
                }
                if (out.length() > Config.MAX_UPLOAD) throw ApiException(413, "File is larger than 5 MB")
                LocalMedia(out, "image/webp", "image", bmp.width, bmp.height).also { bmp.recycle() }
            }
            else -> throw ApiException(0, "Unsupported file")
        }
    }

    /** Max size of a document or music file sent in chats. */
    const val MAX_FILE = 20L * 1024 * 1024

    /** Copies any picked document as is (up to 20 MB), keeping its display name and type. */
    suspend fun prepareFile(context: Context, uri: Uri): LocalMedia = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.takeIf { it.isNotBlank() } ?: "file"
        val mime = cr.getType(uri) ?: android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
        val dir = File(context.cacheDir, "outbox").apply { mkdirs() }
        copyRaw(context, uri, File(dir, "${System.nanoTime()}.bin"), mime, "file", limit = MAX_FILE).copy(name = name.take(128))
    }

    private fun copyRaw(context: Context, uri: Uri, out: File, mime: String, kind: String, limit: Long = Config.MAX_UPLOAD.toLong()): LocalMedia {
        val size = context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) it.getLong(0) else null
        }
        val mb = limit / (1024 * 1024)
        if (size != null && size > limit) throw ApiException(413, "File is larger than $mb MB")
        context.contentResolver.openInputStream(uri)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
        if (out.length() > limit) {
            out.delete()
            throw ApiException(413, "File is larger than $mb MB")
        }
        return LocalMedia(out, mime, kind, null, null)
    }

    /** Display size (rotation applied). */
    private fun videoSize(f: File): Pair<Int, Int> = runCatching {
        withRetriever { r ->
            r.setDataSource(f.path)
            val w = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
            val h = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
            val rot = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) h to w else w to h
        }
    }.getOrDefault(1280 to 720)

    /** Re-encodes to H.264 with the short side at most 720 px and ~2.5 Mbit/s. */
    private suspend fun compressVideo(context: Context, src: File, out: File, w: Int, h: Int) {
        val scale = minOf(1f, 720f / minOf(w, h).coerceAtLeast(1))
        val tw = ((w * scale).toInt() / 2) * 2
        val th = ((h * scale).toInt() / 2) * 2
        val edited = androidx.media3.transformer.EditedMediaItem.Builder(androidx.media3.common.MediaItem.fromUri(Uri.fromFile(src)))
            .setEffects(
                androidx.media3.transformer.Effects(
                    listOf(),
                    listOf(androidx.media3.effect.Presentation.createForWidthAndHeight(tw, th, androidx.media3.effect.Presentation.LAYOUT_SCALE_TO_FIT)),
                )
            )
            .build()
        withContext(Dispatchers.Main) {
            kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                val tr = androidx.media3.transformer.Transformer.Builder(context)
                    .setVideoMimeType(androidx.media3.common.MimeTypes.VIDEO_H264)
                    .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(
                        androidx.media3.transformer.DefaultEncoderFactory.Builder(context)
                            .setRequestedVideoEncoderSettings(androidx.media3.transformer.VideoEncoderSettings.Builder().setBitrate(2_500_000).build())
                            .build()
                    )
                    .addListener(object : androidx.media3.transformer.Transformer.Listener {
                        override fun onCompleted(c: androidx.media3.transformer.Composition, r: androidx.media3.transformer.ExportResult) =
                            cont.resumeWith(Result.success(Unit))
                        override fun onError(c: androidx.media3.transformer.Composition, r: androidx.media3.transformer.ExportResult, e: androidx.media3.transformer.ExportException) =
                            cont.resumeWith(Result.failure(ApiException(0, "Couldn't process the video")))
                    })
                    .build()
                tr.start(edited, out.absolutePath)
                cont.invokeOnCancellation { tr.cancel() }
            }
        }
    }
}

/** MediaMetadataRetriever is AutoCloseable only from API 29 — release it by hand so Android 9 works. */
inline fun <T> withRetriever(block: (android.media.MediaMetadataRetriever) -> T): T {
    val r = android.media.MediaMetadataRetriever()
    try {
        return block(r)
    } finally {
        runCatching { r.release() }
    }
}
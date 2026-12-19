@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package alochat.app

import androidx.core.graphics.createBitmap

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.media3.common.MimeTypes
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Request
import alochat.core.ApiException
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import androidx.media3.common.MediaItem as ExoItem

/** Saves images/videos to the gallery, with an "aloChat · @author" watermark unless disabled. */
object SaveMedia {

    suspend fun save(app: AloApp, ctx: Context, source: Any?, kind: String, author: String) {
        val watermark = app.prefs.state.value.watermark
        val src: File = when (source) {
            is File -> source
            is String -> download(app, ctx, source, kind)
            else -> throw ApiException(0, "Nothing to save")
        }
        when (kind) {
            "video" -> {
                val out = if (watermark) {
                    File(ctx.cacheDir, "save_${System.nanoTime()}.mp4").also { stampVideo(ctx, src, it, author) }
                } else src
                insert(ctx, out, "video/mp4", isVideo = true)
                if (out != src) out.delete()
            }
            "gif" -> insert(ctx, src, "image/gif", isVideo = false)
            else -> {
                val out = withContext(Dispatchers.Default) {
                    val bmp = BitmapFactory.decodeFile(src.path) ?: throw ApiException(0, "Can't read image")
                    val mutable = bmp.copy(Bitmap.Config.ARGB_8888, true)
                    if (watermark) drawStamp(mutable, author)
                    File(ctx.cacheDir, "save_${System.nanoTime()}.jpg").also { f ->
                        f.outputStream().use { mutable.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    }
                }
                insert(ctx, out, "image/jpeg", isVideo = false)
                out.delete()
            }
        }
        if (source is String) src.delete()
    }

    private suspend fun download(app: AloApp, ctx: Context, url: String, kind: String): File = withContext(Dispatchers.IO) {
        val ext = when (kind) { "video" -> "mp4"; "gif" -> "gif"; else -> "img" }
        val f = File(ctx.cacheDir, "dl_${System.nanoTime()}.$ext")
        app.api.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw ApiException(r.code, "Download failed")
            r.body.byteStream().use { i -> f.outputStream().use { i.copyTo(it) } }
        }
        f
    }

    private fun stampBitmap(width: Int, author: String): Bitmap {
        val px = (width * 0.035f).coerceAtLeast(14f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = px
            color = android.graphics.Color.WHITE
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setShadowLayer(px * 0.2f, 0f, px * 0.05f, 0xAA000000.toInt())
        }
        val text = "aloChat · @$author"
        val w = (paint.measureText(text) + px).toInt()
        val h = (px * 1.8f).toInt()
        val b = createBitmap(w, h)
        Canvas(b).drawText(text, px / 2, h - px * 0.55f, paint)
        return b
    }

    private fun drawStamp(bmp: Bitmap, author: String) {
        val s = stampBitmap(bmp.width, author)
        val margin = bmp.width * 0.03f
        Canvas(bmp).drawBitmap(s, bmp.width - s.width - margin, bmp.height - s.height - margin, null)
    }

    private suspend fun stampVideo(ctx: Context, src: File, out: File, author: String) {
        val stamp = stampBitmap(720, author)
        val settings = StaticOverlaySettings.Builder()
            .setOverlayFrameAnchor(1f, -1f)
            .setBackgroundFrameAnchor(0.95f, -0.95f)
            .build()
        val edited = EditedMediaItem.Builder(ExoItem.fromUri(Uri.fromFile(src)))
            .setEffects(Effects(listOf(), listOf(OverlayEffect(ImmutableList.of<TextureOverlay>(BitmapOverlay.createStaticBitmapOverlay(stamp, settings))))))
            .build()
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val t = Transformer.Builder(ctx)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) = cont.resume(Unit)
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            cont.resumeWithException(ApiException(0, "Couldn't save video"))
                        }
                    })
                    .build()
                t.start(edited, out.absolutePath)
                cont.invokeOnCancellation { t.cancel() }
            }
        }
    }

    private suspend fun insert(ctx: Context, file: File, mime: String, isVideo: Boolean) = withContext(Dispatchers.IO) {
        val cr = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "alochat_${System.currentTimeMillis()}.${file.extension}")
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, (if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/aloChat")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = cr.insert(collection, values) ?: throw ApiException(0, "Couldn't save")
        cr.openOutputStream(uri)!!.use { o -> file.inputStream().use { it.copyTo(o) } }
        if (Build.VERSION.SDK_INT >= 29) {
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }
    }
}

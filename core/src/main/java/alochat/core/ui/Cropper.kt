package alochat.core.ui

import alochat.core.R

import androidx.compose.ui.res.stringResource

import androidx.core.graphics.createBitmap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen pan/zoom cropper. [aspect] is width/height of the crop window (1 = circle avatar, 3 = header).
 * Produces a WebP file of [outWidth] px wide.
 */
@Composable
fun ImageCropper(
    uri: Uri,
    aspect: Float,
    circle: Boolean,
    outWidth: Int,
    onDone: (File) -> Unit,
    onCancel: () -> Unit,
) {
    val ctx = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                    val s = 2048f / max(info.size.width, info.size.height)
                    if (s < 1f) d.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull()
        }
        if (bitmap == null) onCancel()
    }
    Dialog(onCancel, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val bmp = bitmap
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (bmp == null) {
                LoadingBox()
            } else {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    val w = with(density) { maxWidth.toPx() }
                    val h = with(density) { maxHeight.toPx() }
                    val cropW = w - with(density) { 32.dp.toPx() }
                    val cropH = cropW / aspect
                    val crop = Rect(Offset((w - cropW) / 2, (h - cropH) / 2), Size(cropW, cropH))
                    // base scale so the image covers the crop window
                    val base = max(cropW / bmp.width, cropH / bmp.height)
                    var zoom by remember { mutableFloatStateOf(1f) }
                    var offset by remember { mutableStateOf(Offset.Zero) }

                    fun clampOffset(o: Offset, z: Float): Offset {
                        val iw = bmp.width * base * z
                        val ih = bmp.height * base * z
                        // float error can make these slightly negative (image exactly as wide as the window): coerceIn would throw
                        val maxX = max(0f, (iw - cropW) / 2)
                        val maxY = max(0f, (ih - cropH) / 2)
                        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
                    }

                    val img = remember(bmp) { bmp.asImageBitmap() }
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, z, _ ->
                                    zoom = (zoom * z).coerceIn(1f, 6f)
                                    offset = clampOffset(offset + pan, zoom)
                                }
                            }
                    ) {
                        val s = base * zoom
                        drawContext.transform.translate(center.x + offset.x, center.y + offset.y)
                        drawContext.transform.scale(s, s, Offset.Zero)
                        drawImage(img, topLeft = Offset(-bmp.width / 2f, -bmp.height / 2f))
                        drawContext.transform.scale(1 / s, 1 / s, Offset.Zero)
                        drawContext.transform.translate(-(center.x + offset.x), -(center.y + offset.y))
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        val path = Path().apply {
                            if (circle) addOval(crop) else addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(crop, CornerRadius(12.dp.toPx()))
                            )
                        }
                        clipPath(path, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.6f)) }
                        drawPath(path, Color.White.copy(alpha = 0.8f), style = Stroke(1.5.dp.toPx()))
                    }
                    Row(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(onClick = onCancel) { Text(stringResource(alochat.core.R.string.cancel), color = Color.White) }
                        Button(
                            onClick = {
                                // map crop window back to bitmap coordinates
                                val scale = base * zoom
                                val cx = bmp.width / 2f - offset.x / scale
                                val cy = bmp.height / 2f - offset.y / scale
                                val sw = min(cropW / scale, bmp.width.toFloat())
                                val sh = min(cropH / scale, bmp.height.toFloat())
                                val left = (cx - sw / 2).coerceIn(0f, max(0f, bmp.width - sw))
                                val top = (cy - sh / 2).coerceIn(0f, max(0f, bmp.height - sh))
                                val outH = (outWidth / aspect).toInt()
                                val out = createBitmap(outWidth, outH)
                                val m = Matrix().apply {
                                    postTranslate(-left, -top)
                                    postScale(outWidth / sw, outH / sh)
                                }
                                Canvas(out).drawBitmap(bmp, m, Paint(Paint.FILTER_BITMAP_FLAG))
                                val f = File(ctx.cacheDir, "crop_${System.nanoTime()}.webp")
                                f.outputStream().use {
                                    @Suppress("DEPRECATION")
                                    out.compress(
                                        if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP,
                                        90, it,
                                    )
                                }
                                out.recycle()
                                onDone(f)
                            },
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(stringResource(alochat.core.R.string.done)) }
                    }
                    Text(
                        stringResource(alochat.core.R.string.move_and_zoom),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp),
                    )
                }
            }
        }
    }
}

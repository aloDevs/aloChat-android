package alochat.app

import androidx.core.graphics.withRotation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Brush
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import alochat.core.ui.ImageCropper
import java.io.File
import kotlin.math.max

/**
 * Photo editor: rotate, crop (with aspect presets), brush drawing, styled text (drag, pinch, twist). Returns a new WebP file.
 * Used for post/comment/message attachments, photo posts and photo stories.
 */
@Composable
fun ImageEditorDialog(source: File, doneLabel: String = "Done", onDone: (File) -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var base by remember { mutableStateOf<Bitmap?>(null) }
    var overlay by remember { mutableStateOf(OverlayText()) }
    var editingText by remember { mutableStateOf(false) }
    var cropAspect by remember { mutableStateOf<Float?>(null) }
    var cropMenu by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val strokes = remember { androidx.compose.runtime.mutableStateListOf<Stroke>() }
    var drawing by remember { mutableStateOf(false) }
    var brushColor by remember { androidx.compose.runtime.mutableIntStateOf(TextColors[2]) }
    var brushWidth by remember { androidx.compose.runtime.mutableFloatStateOf(0.012f) }
    // rotate/crop work on pixels: burn the drawing in first so it stays where it was drawn
    fun bake() { val b = base ?: return; if (strokes.isNotEmpty()) { base = withStrokes(b, strokes); strokes.clear() } }

    LaunchedEffect(source) {
        base = withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.path, opts)
            var sample = 1
            while (max(opts.outWidth, opts.outHeight) / sample > 2048) sample *= 2
            BitmapFactory.decodeFile(source.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        if (base == null) onCancel()
    }

    Dialog(onCancel, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, "Cancel", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        val b = base ?: return@Button
                        saving = true
                        scope.launch {
                            val drawn = strokes.toList()
                            val out = withContext(Dispatchers.Default) { renderFinal(ctx, withStrokes(b, drawn), overlay) }
                            saving = false
                            onDone(out)
                        }
                    },
                    enabled = base != null && !saving,
                    shapes = ButtonDefaults.shapes(),
                ) { if (saving) LoadingIndicator(Modifier.size(20.dp)) else Text(doneLabel) }
            }
            val b = base
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (b == null) LoadingIndicator()
                else {
                    val density = LocalDensity.current
                    val boxW = with(density) { maxWidth.toPx() }
                    val boxH = with(density) { maxHeight.toPx() }
                    val scale = minOf(boxW / b.width, boxH / b.height)
                    val w = b.width * scale
                    val h = b.height * scale
                    Box(Modifier.size(with(density) { w.toDp() }, with(density) { h.toDp() })) {
                        Image(b.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                        DrawLayer(strokes, drawing, brushColor, brushWidth)
                        val ob = remember(overlay.copy(pos = Offset.Zero, rotation = 0f), b.height) { renderOverlay(overlay, b.height) }
                        if (ob != null && !drawing) TextLayer(ob, overlay, w, h, b.height, onTap = { editingText = true }) { overlay = it }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().navigationBarsPadding().background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp).verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(onClick = { bake(); base = base?.let { rotate(it) } }) { Icon(Icons.Rounded.RotateRight, "Rotate") }
                    Box {
                        FilledTonalIconButton(onClick = { bake(); cropMenu = true }) { Icon(Icons.Rounded.Crop, "Crop") }
                        DropdownMenu(cropMenu, { cropMenu = false }) {
                            listOf("Original" to 0f, "Square" to 1f, "4:5" to 0.8f, "16:9" to 16f / 9f, "9:16" to 9f / 16f).forEach { (label, a) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = {
                                    cropMenu = false
                                    val bb = base ?: return@DropdownMenuItem
                                    cropAspect = if (a == 0f) bb.width.toFloat() / bb.height else a
                                })
                            }
                        }
                    }
                    androidx.compose.material3.FilledIconToggleButton(drawing, { drawing = it }) { Icon(Icons.Rounded.Brush, "Draw") }
                    FilledTonalIconButton(onClick = { drawing = false; editingText = true }) { Icon(Icons.Rounded.TextFields, "Text") }
                    if (overlay.text.isNotEmpty()) FilledTonalIconButton(onClick = { overlay = overlay.copy(text = "") }) { Icon(Icons.Rounded.Delete, "Remove text") }
                }
                if (drawing) BrushPanel(brushColor, brushWidth, canUndo = strokes.isNotEmpty(), onColor = { brushColor = it }, onWidth = { brushWidth = it }) { strokes.removeLastOrNull() }
                else if (overlay.text.isNotEmpty()) TextStylePanel(overlay) { overlay = it }
            }
        }
    }
    if (editingText) {
        TextInputDialog(localized(alochat.app.R.string.text), overlay.text, maxLength = 120, allowEmpty = true, confirm = localized(alochat.app.R.string.done),
            onConfirm = { overlay = overlay.copy(text = it.trim()) }, onDismiss = { editingText = false })
    }
    cropAspect?.let { aspect ->
        val bb = base
        if (bb != null) {
            val tmp = remember(bb) {
                File(ctx.cacheDir, "edit_src_${System.nanoTime()}.png").also { f -> f.outputStream().use { bb.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            }
            ImageCropper(
                Uri.fromFile(tmp), aspect = aspect, circle = false,
                outWidth = minOf(2048, bb.width),
                onDone = { f ->
                    base = BitmapFactory.decodeFile(f.path)
                    f.delete(); tmp.delete(); cropAspect = null
                },
                onCancel = { tmp.delete(); cropAspect = null },
            )
        }
    }
}

private fun rotate(b: Bitmap): Bitmap = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(90f) }, true)

private fun renderFinal(ctx: android.content.Context, base: Bitmap, overlay: OverlayText): File {
    val out = base.copy(Bitmap.Config.ARGB_8888, true)
    renderOverlay(overlay, out.height)?.let { ob ->
        val cx = overlay.pos.x * out.width
        val cy = overlay.pos.y * out.height
        Canvas(out).withRotation(overlay.rotation, cx, cy) { drawBitmap(ob, cx - ob.width / 2f, cy - ob.height / 2f, null) }
    }
    val scale = 1600f / max(out.width, out.height)
    val final = if (scale < 1f) Bitmap.createScaledBitmap(out, (out.width * scale).toInt(), (out.height * scale).toInt(), true) else out
    val f = File(ctx.cacheDir, "outbox/edit_${System.nanoTime()}.webp").apply { parentFile?.mkdirs() }
    f.outputStream().use {
        @Suppress("DEPRECATION")
        final.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 88, it)
    }
    return f
}

/** A brush line; points are 0..1 of the photo, [width] is a fraction of the photo height. */
data class Stroke(val color: Int, val width: Float, val points: List<Offset>)

/** Paints [strokes] onto a copy of [b]. */
fun withStrokes(b: Bitmap, strokes: List<Stroke>): Bitmap {
    if (strokes.isEmpty()) return b
    val out = b.copy(Bitmap.Config.ARGB_8888, true)
    val c = Canvas(out)
    strokes.forEach { s ->
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = s.color; style = android.graphics.Paint.Style.STROKE; strokeWidth = s.width * out.height
            strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
        }
        val path = android.graphics.Path()
        s.points.forEachIndexed { i, pt -> if (i == 0) path.moveTo(pt.x * out.width, pt.y * out.height) else path.lineTo(pt.x * out.width, pt.y * out.height) }
        if (s.points.size == 1) path.lineTo(s.points[0].x * out.width + 0.1f, s.points[0].y * out.height)
        c.drawPath(path, p)
    }
    return out
}

/** Shows the drawing; while [active], dragging adds a new line. */
@Composable
private fun DrawLayer(strokes: androidx.compose.runtime.snapshots.SnapshotStateList<Stroke>, active: Boolean, color: Int, width: Float) {
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    androidx.compose.foundation.Canvas(
        Modifier.fillMaxSize().then(
            if (active) Modifier.pointerInput(color, width) {
                detectDragGestures(
                    onDragStart = { o -> current = listOf(Offset(o.x / size.width, o.y / size.height)) },
                    onDragEnd = { if (current.isNotEmpty()) strokes += Stroke(color, width, current); current = emptyList() },
                    onDragCancel = { current = emptyList() },
                ) { change, _ ->
                    change.consume()
                    current = current + Offset(change.position.x / size.width, change.position.y / size.height)
                }
            } else Modifier
        )
    ) {
        fun draw(s: Stroke) {
            if (s.points.isEmpty()) return
            val path = androidx.compose.ui.graphics.Path()
            s.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x * size.width, p.y * size.height) else path.lineTo(p.x * size.width, p.y * size.height) }
            drawPath(
                path, Color(s.color),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = s.width * size.height, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round,
                ),
            )
        }
        strokes.forEach(::draw)
        if (current.isNotEmpty()) draw(Stroke(color, width, current))
    }
}

@Composable
private fun BrushPanel(color: Int, width: Float, canUndo: Boolean, onColor: (Int) -> Unit, onWidth: (Float) -> Unit, onUndo: () -> Unit) {
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextColors.forEach { c ->
                Box(
                    Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(c))
                        .border(if (color == c) 3.dp else 1.dp, if (color == c) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.3f), androidx.compose.foundation.shape.CircleShape)
                        .clickable { onColor(c) }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(localized(alochat.app.R.string.brush), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(12.dp))
            androidx.compose.material3.Slider(width, onWidth, valueRange = 0.004f..0.04f, modifier = Modifier.weight(1f))
            IconButton(onClick = onUndo, enabled = canUndo) { Icon(Icons.AutoMirrored.Rounded.Undo, "Undo") }
        }
    }
}
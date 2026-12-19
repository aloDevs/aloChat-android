package alochat.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/** One action in a chat's long-press sheet. */
data class ChatAction(val label: String, val icon: ImageVector, val destructive: Boolean = false, val run: () -> Unit)

/** Long press on a chat in the list: who it is on top, then the actions (destructive ones last, in red). */
@Composable
fun ChatActionsSheet(header: @Composable () -> Unit, actions: List<ChatAction>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            header()
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            actions.forEach { a ->
                val color = if (a.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                ListItem(
                    leadingContent = { Icon(a.icon, null, tint = color) },
                    headlineContent = { Text(a.label, color = color) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onDismiss(); a.run() },
                )
            }
        }
    }
}

/** A pinned chat in the reorder sheet. */
data class PinnedRow(val key: String, val kind: String, val id: Long, val title: String, val avatar: @Composable () -> Unit)

/**
 * Reorder pinned chats: drag a row by its handle (or use the arrows); Save sends the new order.
 * Rows are keyed, their real heights are measured, and a row swaps with a neighbour once the dragged
 * row's center crosses the neighbour's center. Neighbours slide into place; the sheet itself does not
 * react to drags so it can't steal the gesture.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ReorderPinsSheet(rows: List<PinnedRow>, onSave: (List<PinnedRow>) -> Unit, onDismiss: () -> Unit) {
    val items = remember { mutableStateListOf<PinnedRow>().apply { addAll(rows) } }
    val heights = remember { HashMap<String, Int>() }
    val shifts = remember { HashMap<String, Animatable<Float, AnimationVector1D>>() }
    var dragged by remember { mutableStateOf<String?>(null) }
    var dy by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    fun shift(k: String) = shifts.getOrPut(k) { Animatable(0f) }
    fun h(i: Int) = heights[items[i].key] ?: 0

    /** Moves row [from] to the neighbouring slot [to]; the row being moved by hand isn't animated. */
    fun swap(from: Int, to: Int, byHand: Boolean) {
        if (from == to || from !in items.indices || to !in items.indices) return
        val moving = items[from]
        val other = items[to]
        val hMoving = heights[moving.key] ?: 0
        val hOther = heights[other.key] ?: 0
        val down = to > from
        items.add(to, items.removeAt(from))
        // each row jumps by the other's height in layout; start it where it was and slide to rest
        scope.launch { shift(other.key).run { snapTo(value + if (down) hMoving else -hMoving); animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) } }
        if (byHand) dy += if (down) -hOther else hOther
        else scope.launch { shift(moving.key).run { snapTo(value + if (down) -hOther else hOther); animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) } }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun drag(delta: Float) {
        val k = dragged ?: return
        dy += delta
        val i = items.indexOfFirst { it.key == k }
        if (i < 0) return
        val center = dy + h(i) / 2f
        // distances are relative to the dragged row's own slot
        if (dy > 0 && i < items.lastIndex && center > h(i) + h(i + 1) / 2f) swap(i, i + 1, byHand = true)
        else if (dy < 0 && i > 0 && center < -h(i - 1) / 2f) swap(i, i - 1, byHand = true)
    }

    fun drop() {
        val k = dragged ?: return
        scope.launch {
            shift(k).snapTo(dy)
            dragged = null
            dy = 0f
            shift(k).animateTo(0f, tween(180))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = false,
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(localized(alochat.app.R.string.pinned_chats), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState(), enabled = dragged == null)) {
                items.forEachIndexed { i, r ->
                    key(r.key) {
                        val active = dragged == r.key
                        val anim = shift(r.key)
                        Row(
                            Modifier
                                .zIndex(if (active) 1f else 0f)
                                .onSizeChanged { heights[r.key] = it.height }
                                .graphicsLayer { translationY = if (active) dy else anim.value }
                                .padding(horizontal = 8.dp)
                                .then(
                                    if (active) Modifier.shadow(6.dp, RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(16.dp))
                                    else Modifier
                                )
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .padding(start = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { r.avatar() }
                            Spacer(Modifier.width(12.dp))
                            Text(r.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = { swap(i, i - 1, byHand = false) }, enabled = i > 0 && dragged == null) {
                                Icon(Icons.Rounded.KeyboardArrowUp, "Move up")
                            }
                            IconButton(onClick = { swap(i, i + 1, byHand = false) }, enabled = i < items.lastIndex && dragged == null) {
                                Icon(Icons.Rounded.KeyboardArrowDown, "Move down")
                            }
                            Icon(
                                Icons.Rounded.DragHandle, "Drag to reorder",
                                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp).pointerInput(r.key) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            if (dragged == null) {
                                                dragged = r.key; dy = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        },
                                        onDragEnd = { drop() },
                                        onDragCancel = { drop() },
                                    ) { change, amount ->
                                        change.consume()
                                        if (dragged == r.key) drag(amount)
                                    }
                                }.padding(12.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { onDismiss(); onSave(items.toList()) },
                enabled = dragged == null,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(52.dp),
            ) { Text(localized(alochat.app.R.string.save)) }
        }
    }
}

package alochat.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Swipe left/right over a tabbed screen to switch tabs. The content follows the finger a little;
 * a swipe past the threshold moves to the next/previous tab. Inner horizontal scrollers (photo pagers,
 * chip rows) get the gesture first, so they keep working.
 */
fun Modifier.swipeTabs(index: Int, count: Int, onChange: (Int) -> Unit): Modifier = composed {
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    val current by rememberUpdatedState(index)
    val change by rememberUpdatedState(onChange)
    val shift = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    this
        .pointerInput(count) {
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f },
                onDragEnd = {
                    val next = when {
                        total < -threshold && current < count - 1 -> current + 1
                        total > threshold && current > 0 -> current - 1
                        else -> null
                    }
                    if (next != null) change(next)
                    scope.launch { shift.animateTo(0f) }
                },
                onDragCancel = { scope.launch { shift.animateTo(0f) } },
            ) { ev, dx ->
                total += dx
                // no rubber band past the first/last tab
                val blocked = (total > 0 && current == 0) || (total < 0 && current == count - 1)
                if (!blocked) {
                    ev.consume()
                    scope.launch { shift.snapTo(total / 4f) }
                }
            }
        }
        .graphicsLayer {
            translationX = shift.value
            alpha = 1f - (abs(shift.value) / (size.width.coerceAtLeast(1f))).coerceIn(0f, 0.4f)
        }
}

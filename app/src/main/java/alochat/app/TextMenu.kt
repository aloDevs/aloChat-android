package alochat.app

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/** The text field that currently accepts formatting from the selection menu. */
private class FormatTarget(val value: () -> TextFieldValue, val onChange: (TextFieldValue) -> Unit)

private object Formatting {
    var target by mutableStateOf<FormatTarget?>(null)
}

/** Our own selection menu: formatting + copy/cut/paste/select all, replacing the system one. */
private class AloTextToolbar : TextToolbar {
    var rect by mutableStateOf<Rect?>(null)
    var copy: (() -> Unit)? = null
    var paste: (() -> Unit)? = null
    var cut: (() -> Unit)? = null
    var selectAll: (() -> Unit)? = null

    override var status by mutableStateOf(TextToolbarStatus.Hidden)
        private set

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        copy = onCopyRequested; paste = onPasteRequested; cut = onCutRequested; selectAll = onSelectAllRequested
        this.rect = rect
        status = TextToolbarStatus.Shown
    }

    override fun hide() {
        rect = null
        status = TextToolbarStatus.Hidden
    }
}

private val Markers = listOf(
    "**" to Icons.Rounded.FormatBold,
    "*" to Icons.Rounded.FormatItalic,
    "__" to Icons.Rounded.FormatUnderlined,
    "~~" to Icons.Rounded.FormatStrikethrough,
    "`" to Icons.Rounded.Code,
)

@Composable
fun AloTextMenuHost(content: @Composable () -> Unit) {
    val toolbar = remember { AloTextToolbar() }
    CompositionLocalProvider(LocalTextToolbar provides toolbar) {
        content()
        val r = toolbar.rect
        if (r != null) {
            val target = Formatting.target
            val canFormat = target != null && !target.value().selection.collapsed
            Popup(
                popupPositionProvider = remember(r) { AboveSelection(r) },
                onDismissRequest = { toolbar.hide() },
                properties = PopupProperties(focusable = false, clippingEnabled = true),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shadowElevation = 6.dp,
                    tonalElevation = 3.dp,
                ) {
                    Row(Modifier.padding(horizontal = 4.dp)) {
                        if (canFormat) {
                            Markers.forEach { (mk, icon) ->
                                MenuIcon(icon, mk) {
                                    val t = Formatting.target ?: return@MenuIcon
                                    t.onChange(t.value().wrapWith(mk))
                                    toolbar.hide()
                                }
                            }
                            VerticalDivider(Modifier.height(48.dp).padding(vertical = 12.dp))
                        }
                        toolbar.cut?.let { f -> MenuIcon(Icons.Rounded.ContentCut, "Cut") { f(); toolbar.hide() } }
                        toolbar.copy?.let { f -> MenuIcon(Icons.Rounded.ContentCopy, "Copy") { f(); toolbar.hide() } }
                        toolbar.paste?.let { f -> MenuIcon(Icons.Rounded.ContentPaste, "Paste") { f(); toolbar.hide() } }
                        toolbar.selectAll?.let { f -> MenuIcon(Icons.Rounded.SelectAll, "Select all") { f() } }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.width(44.dp)) {
        Icon(icon, label, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** Centers the menu above the selection, or below it if there is no room. */
private class AboveSelection(private val sel: Rect) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val gap = 24
        val x = (sel.center.x - popupContentSize.width / 2f).toInt().coerceIn(8, (windowSize.width - popupContentSize.width - 8).coerceAtLeast(8))
        val above = sel.top.toInt() - popupContentSize.height - gap
        val y = if (above > 80) above else (sel.bottom.toInt() + gap).coerceAtMost(windowSize.height - popupContentSize.height - 8)
        return IntOffset(x, y)
    }
}

/**
 * Makes [value] the target of the selection menu's formatting buttons while it has a selection.
 * Renders nothing: formatting lives in the selection menu.
 */
@Composable
fun FormatBar(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, @Suppress("UNUSED_PARAMETER") modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val target = remember { FormatTarget({ current }, { change(it) }) }
    androidx.compose.runtime.SideEffect {
        if (!current.selection.collapsed) Formatting.target = target
        else if (Formatting.target === target) Formatting.target = null
    }
    DisposableEffect(Unit) { onDispose { if (Formatting.target === target) Formatting.target = null } }
}

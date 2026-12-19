package alochat.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Shortcut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Selected messages of one chat. Selection mode is on while anything is selected. */
@Stable
class Selection {
    val ids = mutableStateListOf<Long>()
    val active: Boolean get() = ids.isNotEmpty()
    operator fun contains(id: Long) = id in ids
    fun toggle(id: Long) { if (!ids.remove(id)) ids.add(id) }
    fun clear() = ids.clear()
    /** Drops ids that are no longer in the chat (deleted messages). */
    fun keepOnly(present: Collection<Long>) { if (ids.any { it !in present }) ids.retainAll(present.toSet()) }
}

/** Round check mark of a selectable message: outline when not selected, filled with a check when selected. */
@Composable
fun SelectCircle(selected: Boolean, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier.size(22.dp).clip(CircleShape)
            .then(if (selected) Modifier.background(primary) else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
    }
}

/**
 * A message row that can be selected: in selection mode it shows the check circle at its side, a light tint when
 * selected, and a tap anywhere on it toggles it (the message's own buttons don't get the tap).
 */
@Composable
fun SelectableMessage(selection: Selection?, id: Long, content: @Composable () -> Unit) {
    if (selection == null) { content(); return }
    val active = selection.active
    val selected = id in selection
    val tint by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent, label = localized(alochat.app.R.string.select))
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(tint)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(active, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                SelectCircle(selected, Modifier.padding(start = 6.dp, end = 8.dp))
            }
            Box(Modifier.weight(1f)) { content() }
        }
        if (active) Box(
            Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selection.toggle(id) }
        )
    }
}

/** Top bar while messages are selected: count + Copy / Forward / Delete. Back leaves selection mode. */
@Composable
fun SelectionTopBar(count: Int, onClose: () -> Unit, onCopy: (() -> Unit)?, onForward: (() -> Unit)?, onDelete: (() -> Unit)?) {
    androidx.activity.compose.BackHandler(onBack = onClose)
    TopAppBar(
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Cancel selection") } },
        title = { Text("$count selected") },
        actions = {
            if (onCopy != null) IconButton(onClick = onCopy) { Icon(Icons.Rounded.ContentCopy, "Copy") }
            if (onForward != null) IconButton(onClick = onForward) { Icon(Icons.Rounded.Shortcut, "Forward") }
            if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "Delete") }
        },
    )
}

/** Confirms deleting several messages; [forEveryone] adds the "for everyone" choice (private chats). */
@Composable
fun DeleteSelectedDialog(count: Int, forMeOption: Boolean, forEveryone: Boolean, onDismiss: () -> Unit, onDelete: (forAll: Boolean) -> Unit) {
    val title = if (count == 1) "Delete message?" else "Delete $count messages?"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = if (forMeOption) ({
            androidx.compose.foundation.layout.Column {
                TextButton(onClick = { onDismiss(); onDelete(false) }, modifier = Modifier.fillMaxWidth()) { Text(localized(alochat.app.R.string.delete_for_me)) }
                if (forEveryone) TextButton(
                    onClick = { onDismiss(); onDelete(true) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(localized(alochat.app.R.string.delete_for_everyone)) }
            }
        }) else null,
        confirmButton = {
            if (!forMeOption) TextButton(
                onClick = { onDismiss(); onDelete(true) },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(localized(alochat.app.R.string.delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}

package alochat.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import alochat.core.PollVoters
import alochat.core.UserBrief
import alochat.core.plural
import alochat.core.ui.Avatar
import alochat.core.ui.UserName
import alochat.core.ui.userMessage

/** A bottom sheet listing people, loaded on open ("Seen by", reactions etc.). */
@Composable
fun UsersSheet(
    title: String,
    empty: String,
    load: suspend () -> List<UserBrief>,
    onOpenUser: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var users by remember { mutableStateOf<List<UserBrief>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { load() }.onSuccess { users = it }.onFailure { error = it.userMessage() } }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetTitle(title + (users?.let { " · ${it.size}" } ?: ""))
        val list = users
        when {
            error != null -> SheetNote(error!!)
            list == null -> SheetNote("Loading…")
            list.isEmpty() -> SheetNote(empty)
            else -> LazyColumn(Modifier.heightIn(max = 520.dp).padding(bottom = 24.dp)) {
                items(list, key = { it.id }) { u -> PersonRow(u) { onDismiss(); onOpenUser(u.id) } }
            }
        }
    }
}

/** Who voted for each option, grouped under the option text. */
@Composable
fun PollVotersSheet(
    options: List<String>,
    load: suspend () -> List<PollVoters>,
    onOpenUser: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var data by remember { mutableStateOf<List<PollVoters>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { load() }.onSuccess { data = it }.onFailure { error = it.userMessage() } }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetTitle("Votes")
        val d = data
        when {
            error != null -> SheetNote(error!!)
            d == null -> SheetNote("Loading…")
            d.all { it.users.isEmpty() } -> SheetNote("No votes yet")
            else -> LazyColumn(Modifier.heightIn(max = 560.dp).padding(bottom = 24.dp)) {
                d.filter { it.users.isNotEmpty() }.forEach { o ->
                    item(key = "o${o.option}") {
                        Text(
                            "${options.getOrNull(o.option) ?: "Option ${o.option + 1}"} · ${plural(o.users.size, "vote")}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(o.users, key = { "o${o.option}u${it.id}" }) { u -> PersonRow(u) { onDismiss(); onOpenUser(u.id) } }
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) = Text(
    text, style = MaterialTheme.typography.titleMedium,
    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
)

@Composable
private fun SheetNote(text: String) = Box(Modifier.fillMaxWidth().padding(24.dp).padding(bottom = 24.dp), contentAlignment = Alignment.Center) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PersonRow(u: UserBrief, onClick: () -> Unit) = ListItem(
    leadingContent = { Avatar(u.avatar, 40.dp) },
    headlineContent = { UserName(u) },
    supportingContent = { Text("@${u.handle}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = Modifier.clickable(onClick = onClick),
)

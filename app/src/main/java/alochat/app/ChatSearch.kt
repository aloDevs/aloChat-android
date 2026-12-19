package alochat.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import alochat.core.ui.MessageBox

/** One found message. */
data class SearchHit(val key: Long, val title: String, val text: String, val time: String?)

/** Top bar while searching a chat: a field, back closes the search. */
@Composable
fun ChatSearchBar(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    androidx.activity.compose.BackHandler(onBack = onClose)
    TopAppBar(
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Close search") } },
        title = {
            TextField(
                query, onQuery,
                placeholder = { Text(localized(alochat.app.R.string.search_messages)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(),
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, "Clear") } },
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp).focusRequester(focus),
            )
        },
    )
}

/** Results over the chat; the matching part is bold. Tap opens the message in the chat. */
@Composable
fun ChatSearchResults(query: String, hits: List<SearchHit>, busy: Boolean, onOpen: (SearchHit) -> Unit, modifier: Modifier = Modifier) {
    if (query.isBlank()) return
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxSize()) {
        when {
            hits.isEmpty() && busy -> Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }
            hits.isEmpty() -> MessageBox(Icons.Rounded.SearchOff, "Nothing found", Modifier.fillMaxSize())
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(hits, key = { it.key }) { h ->
                    ListItem(
                        headlineContent = { Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall) },
                        supportingContent = { Text(highlight(h.text, query), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        trailingContent = { Text(alochat.core.listTime(h.time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                        modifier = Modifier.clickable { onOpen(h) },
                    )
                }
                if (busy) item { Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { LoadingIndicator() } }
            }
        }
    }
}

private fun highlight(text: String, q: String) = buildAnnotatedString {
    val flat = text.replace('\n', ' ')
    val i = flat.indexOf(q, ignoreCase = true)
    if (i < 0 || q.isBlank()) { append(flat); return@buildAnnotatedString }
    // show the match near the start of the line
    val from = (i - 30).coerceAtLeast(0)
    if (from > 0) append("…")
    append(flat.substring(from, i))
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(flat.substring(i, i + q.length)) }
    append(flat.substring(i + q.length))
}

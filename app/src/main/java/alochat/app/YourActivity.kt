package alochat.app

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import alochat.core.MyComment
import alochat.core.Ok
import alochat.core.relativeTime
import alochat.core.ui.LocalSnack
import alochat.core.ui.MessageBox
import alochat.core.ui.act
import alochat.core.ui.swipeTabs
import alochat.core.ui.userMessage

/**
 * "Your activity" (profile menu): my comments on posts and on videos. Tap opens where it was left,
 * the bin deletes it; long press selects several to delete at once.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun YourActivityScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val kind = if (tab == 0) "posts" else "videos"
    val items = remember(tab) { mutableStateListOf<MyComment>() }
    var loading by remember(tab) { mutableStateOf(true) }
    var end by remember(tab) { mutableStateOf(false) }
    var error by remember(tab) { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val selected = remember(tab) { mutableStateListOf<Long>() }
    var confirm by remember { mutableStateOf<List<Long>?>(null) }

    suspend fun page(reset: Boolean) {
        val before = if (reset) null else items.lastOrNull()?.id
        loading = true
        try {
            val list: List<MyComment> = app.api.get("/me/comments?kind=$kind" + (before?.let { "&before=$it" } ?: ""))
            if (reset) items.clear()
            items.addAll(list.filter { n -> items.none { it.id == n.id } })
            end = list.size < 30
            error = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (items.isEmpty()) error = e.userMessage()
        } finally { loading = false }
    }
    LaunchedEffect(tab) { page(reset = true) }
    androidx.activity.compose.BackHandler(selected.isNotEmpty()) { selected.clear() }

    val state = rememberLazyListState()
    LaunchedEffect(state, tab) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (!loading && !end && items.isNotEmpty() && last >= items.size - 5) page(reset = false)
        }
    }

    Scaffold(topBar = {
        Column {
            if (selected.isNotEmpty()) TopAppBar(
                title = { Text("${selected.size} selected") },
                navigationIcon = { IconButton(onClick = { selected.clear() }) { Icon(Icons.Rounded.Close, "Cancel") } },
                actions = { IconButton(onClick = { confirm = selected.toList() }) { Icon(Icons.Rounded.Delete, "Delete") } },
            ) else TopAppBar(
                title = { Text(localized(alochat.app.R.string.your_activity)) },
                navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            )
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text(localized(alochat.app.R.string.comments_on_posts)) })
                Tab(tab == 1, { tab = 1 }, text = { Text(localized(alochat.app.R.string.comments_on_videos)) })
            }
        }
    }) { pad ->
        alochat.core.ui.RefreshBox(refreshing, {
            refreshing = true
            scope.launch { try { page(reset = true) } finally { refreshing = false } }
        }, Modifier.padding(pad).swipeTabs(tab, 2) { tab = it }) {
            when {
                items.isEmpty() && loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }
                items.isEmpty() && error != null -> alochat.core.ui.ScrollFill { alochat.core.ui.ErrorBox(error!!) { scope.launch { page(reset = true) } } }
                items.isEmpty() -> alochat.core.ui.ScrollFill {
                    MessageBox(Icons.Rounded.ChatBubbleOutline, "No comments yet", Modifier.fillMaxWidth().padding(top = 64.dp),
                        text = if (tab == 0) "Comments you leave on posts show up here" else "Comments you leave on videos show up here")
                }
                else -> LazyColumn(Modifier.fillMaxSize(), state = state) {
                    items(items, key = { it.id }) { c ->
                        val on = c.id in selected
                        Row(
                            Modifier.fillMaxWidth()
                                .background(if (on) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f) else Color.Transparent)
                                .combinedClickable(
                                    onClick = {
                                        when {
                                            selected.isNotEmpty() -> if (on) selected.remove(c.id) else selected.add(c.id)
                                            c.target?.type == "clip" -> nav.clip(c.target!!.id)
                                            c.target != null -> nav.post(c.target!!.id)
                                        }
                                    },
                                    onLongClick = { if (!on) selected.add(c.id) },
                                )
                                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            if (selected.isNotEmpty()) {
                                Icon(
                                    if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                                    tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.padding(end = 12.dp, top = 2.dp),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                val t = c.target
                                Text(
                                    when {
                                        t == null -> "Deleted ${if (tab == 0) "post" else "video"}"
                                        t.author != null -> "On @${t.author!!.handle}'s ${if (t.type == "clip") "video" else "post"}"
                                        else -> if (t.type == "clip") "On a video" else "On a post"
                                    } + " · " + relativeTime(c.createdAt),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(4.dp))
                                if (c.blocked) Text(localized(alochat.app.R.string.hidden_by_alochat), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                                Text(
                                    c.text.ifBlank { if (c.media.isNotEmpty()) "Photo" else "" },
                                    maxLines = 4, overflow = TextOverflow.Ellipsis,
                                )
                                if (c.likeCount > 0 || c.replyCount > 0) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (c.likeCount > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Favorite, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.width(4.dp))
                                        Text("${c.likeCount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (c.replyCount > 0) Text(
                                        if (c.replyCount == 1) "1 reply" else "${c.replyCount} replies",
                                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                t?.text?.takeIf { it.isNotBlank() }?.let {
                                    Text("“$it”", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                                }
                            }
                            c.target?.thumb?.takeIf { it.url != null && !it.expired }?.let { m ->
                                Box(Modifier.padding(start = 12.dp).size(52.dp, if (c.target?.type == "clip") 72.dp else 52.dp).clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                                    AsyncImage(m.url, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                                    if (m.kind == "video") Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center))
                                }
                            }
                            if (selected.isEmpty()) IconButton(onClick = { confirm = listOf(c.id) }) {
                                Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (!end) item { Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { if (loading) LoadingIndicator(Modifier.size(32.dp)) } }
                }
            }
        }
    }

    confirm?.let { ids ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (ids.size == 1) "Delete comment?" else "Delete ${ids.size} comments?") },
            text = { Text("Replies to ${if (ids.size == 1) "it" else "them"} are deleted too. This can't be undone.") },
            confirmButton = {
                Button(onClick = {
                    confirm = null
                    scope.act(snack) {
                        var failed = 0
                        for (id in ids) {
                            runCatching { app.api.delete<Ok>("/comments/$id") }
                                .onSuccess { items.removeAll { it.id == id }; selected.remove(id) }
                                .onFailure { e -> if (e is kotlinx.coroutines.CancellationException) throw e; failed++ }
                        }
                        snack.showSnackbar(if (failed == 0) (if (ids.size == 1) "Comment deleted" else "${ids.size} comments deleted") else "Couldn't delete $failed")
                    }
                }, shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text(localized(alochat.app.R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(localized(alochat.app.R.string.cancel)) } },
        )
    }
}

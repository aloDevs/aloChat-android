package alochat.app

import alochat.core.ui.tapOrHold
import alochat.core.ui.LocalSnack
import alochat.core.ui.userMessage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import alochat.core.ApiException
import alochat.core.Clip
import alochat.core.Config
import alochat.core.Conversation
import alochat.core.Message
import alochat.core.Ok
import alochat.core.Post
import alochat.core.json
import alochat.core.name
import alochat.core.ui.Avatar
import alochat.core.ui.UserName

/** Reference to a post or clip sent inside an encrypted DM. */
@Serializable
data class ShareRef(val type: String, val id: Long, val a: Long? = null)

suspend fun sendShare(app: AloApp, conv: Conversation, ref: ShareRef) {
    val key = Dm.key(app, conv) ?: throw ApiException(0, "Messages can't be encrypted on this device")
    val body = withContext(Dispatchers.Default) { Dm.encode(key, DmPayload(s = ref)) }
    app.api.post<Message>("/dm/${conv.id}/messages", json("body" to body, "media_ids" to emptyList<String>()))
    if (ref.type != "story") runCatching { app.api.post<Ok>("/${if (ref.type == "post") "posts" else "clips"}/${ref.id}/shared") }
}

/**
 * Share a post/clip/story: tap people and groups to select them, then Send.
 * Sending runs in the app scope, so it finishes even though the sheet closes right away.
 */
@Composable
fun ShareSheet(ref: ShareRef, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    var query by remember { mutableStateOf("") }
    var targets by remember { mutableStateOf<List<alochat.core.ShareTarget>?>(null) }
    var rooms by remember { mutableStateOf<List<alochat.core.ChatBrief>>(emptyList()) }
    // selection survives searching: keyed by id, the objects are kept for sending
    val selUsers = remember { androidx.compose.runtime.mutableStateMapOf<Long, alochat.core.ShareTarget>() }
    val selRooms = remember { androidx.compose.runtime.mutableStateMapOf<Long, alochat.core.ChatBrief>() }
    LaunchedEffect(Unit) { if (ref.type != "story") rooms = runCatching { app.api.get<List<alochat.core.ChatBrief>>("/share/chats") }.getOrDefault(emptyList()) }
    LaunchedEffect(query) {
        if (query.isNotBlank()) kotlinx.coroutines.delay(250)
        targets = runCatching { app.api.get<List<alochat.core.ShareTarget>>("/share/targets?q=${java.net.URLEncoder.encode(query.trim(), "UTF-8")}") }.getOrDefault(emptyList())
    }
    fun send() {
        val users = selUsers.values.toList()
        val chats = selRooms.values.toList()
        onDismiss()
        app.scope.launch {
            var ok = 0
            var lastError: String? = null
            for (c in chats) runCatching {
                app.api.post<alochat.core.ChatMsg>("/chats/${c.id}/messages", json("share" to json("type" to ref.type, "id" to ref.id)))
            }.onSuccess { ok++ }.onFailure { lastError = it.userMessage() }
            for (p in users) runCatching {
                val conv: Conversation = app.api.post("/dm/with/${p.id}")
                val key = Dm.key(app, conv) ?: throw ApiException(0, "Messages can't be encrypted on this device")
                val body = withContext(Dispatchers.Default) { Dm.encode(key, DmPayload(s = ref)) }
                app.api.post<Message>("/dm/${conv.id}/messages", json("body" to body, "media_ids" to emptyList<String>()))
            }.onSuccess { ok++ }.onFailure { lastError = it.userMessage() }
            if (ok > 0 && ref.type != "story") runCatching { app.api.post<Ok>("/${if (ref.type == "post") "posts" else "clips"}/${ref.id}/shared") }
            val total = users.size + chats.size
            snack.currentSnackbarData?.dismiss()
            snack.showSnackbar(when {
                ok == total -> "Sent"
                ok == 0 -> lastError ?: "Couldn't send"
                else -> "Sent to $ok of $total"
            })
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(localized(alochat.app.R.string.share), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        androidx.compose.material3.OutlinedTextField(
            query, { if (it.length <= 40) query = it },
            placeholder = { Text(localized(alochat.app.R.string.search_people)) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (ref.type != "story") ListItem(
            leadingContent = { Icon(Icons.Rounded.Link, null) },
            headlineContent = { Text(localized(alochat.app.R.string.copy_link)) },
            modifier = Modifier.clickable {
                ctx.copyText(if (ref.type == "post") Config.postLink(ref.id) else Config.clipLink(ref.id), "Link copied")
                onDismiss()
            },
        )
        val list = targets
        when {
            list == null -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { LoadingIndicator() }
            list.isEmpty() && rooms.isEmpty() -> Text(
                if (query.isBlank()) "Follow people to share with them" else "No one found",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
            else -> LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 460.dp)) {
                val shownRooms = rooms.filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
                items(shownRooms, key = { "r${it.id}" }) { c ->
                    val on = c.id in selRooms
                    ListItem(
                        leadingContent = { ChatAvatar(c.avatar, c.channel, 40.dp) },
                        headlineContent = { Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(if (c.channel) "Channel" else "Group") },
                        trailingContent = { SelectMark(on) },
                        modifier = Modifier.clickable { if (on) selRooms.remove(c.id) else selRooms[c.id] = c },
                    )
                }
                items(list, key = { it.id }) { p ->
                    val on = p.id in selUsers
                    ListItem(
                        leadingContent = { Avatar(p.avatar, 40.dp) },
                        headlineContent = { UserName(p.brief()) },
                        supportingContent = { Text("@${p.handle}" + if (p.friend) " · Friend" else "") },
                        trailingContent = { SelectMark(on) },
                        modifier = Modifier.clickable { if (on) selUsers.remove(p.id) else selUsers[p.id] = p },
                    )
                }
            }
        }
        val count = selUsers.size + selRooms.size
        androidx.compose.animation.AnimatedVisibility(count > 0) {
            androidx.compose.material3.Button(
                onClick = ::send,
                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(52.dp),
            ) { Text(if (count > 1) "Send · $count" else "Send") }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Round check on the right of a selectable row. */
@Composable
fun SelectMark(selected: Boolean) {
    if (selected) Icon(Icons.Rounded.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary)
    else Icon(Icons.Rounded.RadioButtonUnchecked, null, tint = MaterialTheme.colorScheme.outline)
}
/** Card shown inside a chat bubble for a shared post/clip. */
@Composable
fun SharedCard(ref: ShareRef, onOpen: () -> Unit) {
    if (ref.type == "story") { StoryCard(ref, onOpen); return }
    val app = LocalContext.current.xd
    var post by remember { mutableStateOf<Post?>(null) }
    var clip by remember { mutableStateOf<Clip?>(null) }
    var gone by remember { mutableStateOf(false) }
    LaunchedEffect(ref) {
        runCatching {
            if (ref.type == "post") post = app.api.get("/posts/${ref.id}") else clip = app.api.get("/clips/${ref.id}")
        }.onFailure { gone = true }
    }
    Column(
        Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .tapOrHold(enabled = !gone, onClick = onOpen)
    ) {
        val author = post?.author ?: clip?.author
        val thumb = (post?.media ?: clip?.media)?.firstOrNull { !it.expired }
        if (thumb?.url != null) {
            Box {
                AsyncImage(thumb.url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(if (clip != null) 220.dp else 140.dp))
                if (thumb.kind == "video") Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(40.dp))
            }
        }
        Column(Modifier.padding(10.dp)) {
            when {
                gone -> Text(localized(alochat.app.R.string.content_unavailable), color = MaterialTheme.colorScheme.onSurfaceVariant)
                author == null -> LoadingIndicator(Modifier.size(24.dp))
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(author.avatar, 20.dp)
                        Spacer(Modifier.width(6.dp))
                        alochat.core.ui.UserName(author, style = MaterialTheme.typography.labelLarge)
                    }
                    val text = post?.text ?: clip?.caption ?: ""
                    if (text.isNotBlank()) Text(text, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** A story someone replied to; unavailable once it expires. */
@Composable
private fun StoryCard(ref: ShareRef, onOpen: () -> Unit) {
    val app = LocalContext.current.xd
    var story by remember { mutableStateOf<alochat.core.Story?>(null) }
    var gone by remember { mutableStateOf(false) }
    LaunchedEffect(ref.id) { runCatching { story = app.api.get("/stories/${ref.id}") }.onFailure { gone = true } }
    Row(
        Modifier.padding(6.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .tapOrHold(enabled = !gone && story != null, onClick = onOpen).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val m = story?.media?.firstOrNull()
        Box(Modifier.size(44.dp, 72.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            if (m?.url != null && m.kind != "video") AsyncImage(m.url, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            if (m?.kind == "video") Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(localized(alochat.app.R.string.story), style = MaterialTheme.typography.labelLarge)
            Text(
                when { gone -> "Story unavailable"; story == null -> "…"; else -> story!!.author.name() },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
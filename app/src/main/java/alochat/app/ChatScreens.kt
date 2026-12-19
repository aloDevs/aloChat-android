package alochat.app

import androidx.compose.material.icons.rounded.Search
import alochat.core.ui.LocalSnack
import alochat.core.ui.act
import alochat.core.ui.userMessage

import androidx.compose.material.icons.rounded.Shortcut

import androidx.compose.material.icons.rounded.Groups

import androidx.compose.material.icons.rounded.Campaign

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.Request
import alochat.core.ApiException
import alochat.core.Conversation
import alochat.core.Crypto
import alochat.core.JsonX
import alochat.core.MediaItem
import alochat.core.Message
import alochat.core.Ok
import alochat.core.clockTime
import alochat.core.json
import alochat.core.name
import alochat.core.relativeTime
import alochat.core.type
import alochat.core.ui.Avatar
import alochat.core.ui.ErrorBox
import alochat.core.ui.LoadingBox
import alochat.core.ui.MEDIA_EXPIRED_TEXT
import alochat.core.ui.MediaGrid
import alochat.core.ui.MediaViewer
import alochat.core.ui.MessageBox
import alochat.core.ui.OnNearEnd
import alochat.core.ui.UserName
import alochat.core.ui.ViewerItem
import java.io.File

// ---------- crypto helpers ----------

object Dm {
    private val keys = HashMap<String, ByteArray>()

    fun key(app: AloApp, conv: Conversation): ByteArray? {
        val priv = app.store.privateKey ?: return null
        val pub = conv.peer.publicKey ?: return null
        val me = app.store.me.value?.id ?: return null
        val id = "$me:${conv.peer.id}:$pub"
        synchronized(keys) { keys[id]?.let { return it } }
        // a malformed peer key must never crash the app: treat it as "can't decrypt"
        val k = runCatching { Crypto.conversationKey(priv, pub, me, conv.peer.id) }.getOrNull() ?: return null
        return synchronized(keys) { keys.getOrPut(id) { k } }
    }

    fun decode(key: ByteArray?, body: String): DmPayload? {
        if (key == null) return null
        val plain = Crypto.decryptText(key, body) ?: return null
        return runCatching { JsonX.decodeFromString(DmPayload.serializer(), plain) }.getOrNull()
    }

    fun encode(key: ByteArray, p: DmPayload): String = Crypto.encryptText(key, JsonX.encodeToString(DmPayload.serializer(), p))

    fun preview(p: DmPayload?): String = when {
        p == null -> "Encrypted message"
        p.s != null -> if (p.s.type == "post") "Shared a post" else "Shared a video"
        p.m.any { it.kind == "voice" } -> "Voice message"
        p.m.any { it.kind == "round" } -> "Video message"
        p.t.isNotBlank() -> p.t
        p.m.any { it.kind == "file" } -> p.m.first { it.kind == "file" }.n ?: "File"
        p.m.any { it.kind == "video" } -> "Video"
        p.m.isNotEmpty() -> "Photo"
        else -> ""
    }

    private val locks = HashMap<String, Mutex>()

    /** Downloads and decrypts an attachment into the cache; returns the plain file. */
    suspend fun file(app: AloApp, ctx: Context, ref: DmMedia, url: String): File {
        val ext = when (ref.kind) { "video", "round" -> "mp4"; "gif" -> "gif"; "voice" -> "m4a"; else -> "webp" }
        // documents keep their name (other apps open them by extension) and live in the shared files/ cache
        val out = if (ref.kind == "file") fileCacheFor(ctx, ref.id, ref.n ?: "file") else File(ctx.cacheDir, "dm/${ref.id}.$ext")
        val lock = synchronized(locks) { locks.getOrPut(ref.id) { Mutex() } }
        return lock.withLock {
            if (out.exists()) return@withLock out
            withContext(Dispatchers.IO) {
                val bytes = app.api.http.newCall(Request.Builder().url(url).build()).execute().use {
                    if (!it.isSuccessful) throw ApiException(it.code, "Download failed")
                    it.body.bytes()
                }
                out.parentFile?.mkdirs()
                out.writeBytes(Crypto.open(Crypto.unb64(ref.k), bytes))
                out
            }
        }
    }
}

// ---------- chats list ----------

/** A row of the merged chat list. */
data class ChatEntry(val pinned: Boolean, val pinPos: Long, val time: String, val item: Any)

class ChatsVm(private val app: AloApp) : ViewModel() {
    val items = mutableStateListOf<Conversation>()
    var loaded by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var refreshing by mutableStateOf(false)
    val rooms = mutableStateListOf<alochat.core.ChatInfo>()
    /** The aloChat service chat (login codes, important notices). */
    var service by mutableStateOf<alochat.core.ServicePage?>(null)

    fun loadService() {
        viewModelScope.launch { runCatching { app.api.get<alochat.core.ServicePage>("/me/service") }.onSuccess { service = it } }
    }

    init {
        load()
        viewModelScope.launch {
            app.realtime.events.collect {
                if (it.type in setOf("dm.message", "dm.read", "dm.delete", "dm.update", "ws.open", "user.banned", "profile.update", "dm.chat_deleted", "dm.cleared")) load()
                if (it.type.startsWith("chat.") && it.type !in setOf("chat.reaction", "chat.poll", "chat.comments")) loadRooms()
                if (it.type.startsWith("service.") || it.type == "ws.open") loadService()
            }
        }
    }

    fun loadRooms() {
        viewModelScope.launch {
            runCatching { app.api.get<List<alochat.core.ChatInfo>>("/chats") }.onSuccess { rooms.clear(); rooms.addAll(it) }
        }
    }

    fun roomFlag(c: alochat.core.ChatInfo, name: String, value: Boolean) {
        viewModelScope.launch {
            runCatching {
                when (name) {
                    "leave" -> app.api.post<Ok>("/chats/${c.id}/leave")
                    else -> app.api.post<kotlinx.serialization.json.JsonObject>("/chats/${c.id}/$name", json("value" to value))
                }
            }
            loadRooms()
        }
    }

    fun load(pull: Boolean = false) {
        refreshing = pull
        loadRooms()
        loadService()
        viewModelScope.launch {
            try {
                val list: List<Conversation> = app.api.get("/dm")
                items.clear()
                items.addAll(list)
                error = null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (items.isEmpty()) error = e.userMessage()
            }
            loaded = true
            refreshing = false
        }
    }

    /** Saves the order of pinned chats (top first), optimistic. */
    fun savePinOrder(order: List<PinnedRow>) {
        order.forEachIndexed { pos, r ->
            if (r.kind == "dm") items.indexOfFirst { it.id == r.id }.takeIf { it >= 0 }?.let { items[it] = items[it].copy(pinPos = pos.toLong()) }
            else rooms.indexOfFirst { it.id == r.id }.takeIf { it >= 0 }?.let { rooms[it] = rooms[it].copy(me = rooms[it].me.copy(pinPos = pos.toLong())) }
        }
        viewModelScope.launch {
            runCatching { app.api.put<Ok>("/pins", json("items" to order.map { json("kind" to it.kind, "id" to it.id) })) }
            load()
        }
    }

    fun flag(c: Conversation, name: String, value: Boolean) {
        viewModelScope.launch {
            runCatching {
                when (name) {
                    "delete_me" -> app.api.delete<Ok>("/dm/${c.id}?scope=me")
                    "delete_all" -> app.api.delete<Ok>("/dm/${c.id}?scope=all")
                    "clear_me" -> app.api.post<Ok>("/dm/${c.id}/clear?scope=me")
                    "clear_all" -> app.api.post<Ok>("/dm/${c.id}/clear?scope=all")
                    else -> app.api.post<Conversation>("/dm/${c.id}/$name", json("value" to value))
                }
            }
            load()
        }
    }
}

@Composable
fun ChatsScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val vm: ChatsVm = viewModel { ChatsVm(app) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("all") }
    var newMenu by remember { mutableStateOf(false) }
    Scaffold(topBar = {
        Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
            TopAppBar(title = { Text(localized(alochat.app.R.string.messages)) }, actions = {
                IconButton(onClick = { vm.load(pull = true) }) { Icon(Icons.Rounded.Refresh, "Refresh") }
                Box {
                    IconButton(onClick = { newMenu = true }) { Icon(Icons.Rounded.Edit, "New") }
                    DropdownMenu(newMenu, { newMenu = false }) {
                        if (LocalContext.current.xd.flags.collectAsState().value.newChats) {
                            MenuItem("New group", Icons.Rounded.Groups) { newMenu = false; nav.newChat("group") }
                            MenuItem("New channel", Icons.Rounded.Campaign) { newMenu = false; nav.newChat("channel") }
                        }
                    }
                }
            })
            Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "All", "chats" to "Chats", "groups" to "Groups", "channels" to "Channels").forEach { (k, l) ->
                    androidx.compose.material3.FilterChip(filter == k, { filter = k }, label = { Text(l) })
                }
            }
        }
    }) { pad ->
        // one list for private chats, groups and channels; pinned first (in your order), then by last activity
        val entries = buildList {
            if (filter == "all" || filter == "chats") vm.items.forEach { add(ChatEntry(it.pinned, it.pinPos, it.lastMessage?.createdAt ?: "", it)) }
            vm.rooms.filter { r -> filter == "all" || (filter == "groups" && !r.channel) || (filter == "channels" && r.channel) }
                .forEach { add(ChatEntry(it.me.pinned, it.me.pinPos, it.lastMessage?.createdAt ?: "", it)) }
        }.sortedWith(compareByDescending<ChatEntry> { it.pinned }.thenBy { if (it.pinned) it.pinPos else 0L }.thenByDescending { it.time })
        var reordering by remember { mutableStateOf(false) }
        // the order is one list across chats, groups and channels, so always reorder all pins (not just the filtered tab)
        if (reordering) ReorderPinsSheet(
            (vm.items.filter { it.pinned }.map { ChatEntry(true, it.pinPos, it.lastMessage?.createdAt ?: "", it) } +
                vm.rooms.filter { it.me.pinned }.map { ChatEntry(true, it.me.pinPos, it.lastMessage?.createdAt ?: "", it) })
                .sortedWith(compareBy<ChatEntry> { it.pinPos }.thenByDescending { it.time })
                .map { e ->
                when (val x = e.item) {
                    is Conversation -> PinnedRow("d${x.id}", "dm", x.id, if (x.saved) "Saved messages" else x.peer.name()) {
                        if (x.saved) SavedAvatar(40.dp) else Avatar(x.peer.avatar, 40.dp)
                    }
                    is alochat.core.ChatInfo -> PinnedRow("r${x.id}", "chat", x.id, x.title) { ChatAvatar(x.avatar, x.channel, 40.dp) }
                    else -> error("unknown")
                }
            },
            onSave = { order -> vm.savePinOrder(order) },
            onDismiss = { reordering = false },
        )
        alochat.core.ui.RefreshBox(vm.refreshing, { vm.load(pull = true) }, indicatorTop = pad.calculateTopPadding()) {
        when {
            !vm.loaded -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            vm.error != null && entries.isEmpty() -> alochat.core.ui.ScrollFill(Modifier.padding(pad)) { ErrorBox(vm.error!!) { vm.load(pull = true) } }
            // the aloChat chat is always there in All / Chats, so the list is never empty there
            entries.isEmpty() && filter != "all" && filter != "chats" -> alochat.core.ui.ScrollFill(Modifier.padding(pad)) {
                MessageBox(
                    Icons.Outlined.ChatBubbleOutline,
                    when (filter) { "groups" -> "No groups yet"; "channels" -> "No channels yet"; else -> "No messages yet" },
                    text = if (filter == "chats" || filter == "all") "Start a chat from someone's profile" else "Create one with the pencil button or find one in search",
                )
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 96.dp)) {
                // the aloChat chat (security alerts) is always on top, above pinned chats, even while empty
                if (filter == "all" || filter == "chats") item(key = "service") { ServiceRow(vm.service ?: alochat.core.ServicePage()) { nav.service() } }
                if (entries.isEmpty()) item(key = "empty") {
                    MessageBox(Icons.Outlined.ChatBubbleOutline, "No messages yet", Modifier.fillMaxWidth().padding(top = 48.dp),
                        text = "Start a chat from someone's profile")
                }
                val canReorder = vm.items.count { it.pinned } + vm.rooms.count { it.me.pinned } > 1
                items(entries, key = { e -> (e.item as? Conversation)?.let { "d${it.id}" } ?: "r${(e.item as alochat.core.ChatInfo).id}" }) { e ->
                    when (val x = e.item) {
                        is Conversation -> ChatRow(app, x, canReorder, onReorder = { reordering = true }, onFlag = { name, v -> vm.flag(x, name, v) }) { nav.chat(x.id) }
                        is alochat.core.ChatInfo -> RoomRow(x, canReorder, onReorder = { reordering = true }, onFlag = { name, v -> vm.roomFlag(x, name, v) }) { nav.room(x.id) }
                    }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoomRow(c: alochat.core.ChatInfo, canReorder: Boolean, onReorder: () -> Unit, onFlag: (String, Boolean) -> Unit, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val last = c.lastMessage
    val preview = when {
        last == null -> if (c.channel) "Channel created" else "Group created"
        c.channel || last.sender == null -> last.preview()
        last.mine -> "You: ${last.preview()}"
        else -> "${last.sender!!.name()}: ${last.preview()}"
    }
    ListItem(
        leadingContent = { ChatAvatar(c.avatar, c.channel, 52.dp) },
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (c.channel) Icons.Rounded.Campaign else Icons.Rounded.Groups, null, Modifier.padding(end = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                alochat.core.ui.VerifiedTitle(c.title, c.verified, Modifier.weight(1f, fill = false))
                if (c.me.muted) Icon(Icons.Rounded.NotificationsOff, "Muted", Modifier.padding(start = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                if (c.me.pinned) Icon(Icons.Rounded.PushPin, "Pinned", Modifier.padding(start = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (menu) ChatActionsSheet(
                header = { ListItem(leadingContent = { ChatAvatar(c.avatar, c.channel, 44.dp) }, headlineContent = { Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(alochat.core.memberLabel(c.memberCount, c.channel)) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent)) },
                actions = listOfNotNull(
                    ChatAction(if (c.me.pinned) "Unpin" else "Pin", Icons.Rounded.PushPin) { onFlag("pin", !c.me.pinned) },
                    if (c.me.pinned && canReorder) ChatAction("Reorder pinned", Icons.Rounded.SwapVert, run = onReorder) else null,
                    ChatAction(if (c.me.muted) "Unmute" else "Mute", if (c.me.muted) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff) { onFlag("mute", !c.me.muted) },
                    if (c.me.role != "owner") ChatAction(if (c.channel) "Leave channel" else "Leave group", Icons.AutoMirrored.Rounded.Logout, destructive = true) { onFlag("leave", true) } else null,
                ),
                onDismiss = { menu = false },
            )
        },
        supportingContent = {
            Text(
                preview, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (c.unread > 0) FontWeight.SemiBold else null,
                color = if (c.unread > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(alochat.core.listTime(last?.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (c.unread > 0) {
                    Spacer(Modifier.height(6.dp))
                    Badge(containerColor = if (c.me.muted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary) {
                        Text(if (c.unread > 99) "99+" else "${c.unread}")
                    }
                }
            }
        },
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = { menu = true }),
    )
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(app: AloApp, c: Conversation, canReorder: Boolean, onReorder: () -> Unit, onFlag: (String, Boolean) -> Unit, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var deleteAsk by remember { mutableStateOf(false) }
    var clearAsk by remember { mutableStateOf(false) }
    val preview = remember(c.lastMessage?.id, c.lastMessage?.editedAt) {
        c.lastMessage?.let { m ->
            val text = Dm.preview(Dm.decode(Dm.key(app, c), m.body))
            if (m.senderId == app.store.me.value?.id) "You: $text" else text
        } ?: ""
    }
    ListItem(
        leadingContent = {
            if (c.saved) SavedAvatar(52.dp) else Box {
                Avatar(c.peer.avatar, 52.dp)
                if (c.peer.online) OnlineDot(Modifier.align(Alignment.BottomEnd))
            }
        },
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (c.saved) Text(localized(alochat.app.R.string.saved_messages), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                else UserName(c.peer, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium)
                if (c.muted) Icon(Icons.Rounded.NotificationsOff, "Muted", Modifier.padding(start = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                if (c.pinned) Icon(Icons.Rounded.PushPin, "Pinned", Modifier.padding(start = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (menu) ChatActionsSheet(
                header = {
                    ListItem(
                        leadingContent = { if (c.saved) SavedAvatar(44.dp) else Avatar(c.peer.avatar, 44.dp) },
                        headlineContent = { if (c.saved) Text(localized(alochat.app.R.string.saved_messages)) else UserName(c.peer) },
                        supportingContent = { if (!c.saved) Text("@${c.peer.handle}", maxLines = 1) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                },
                actions = listOfNotNull(
                    ChatAction(if (c.pinned) "Unpin" else "Pin", Icons.Rounded.PushPin) { onFlag("pin", !c.pinned) },
                    if (c.pinned && canReorder) ChatAction("Reorder pinned", Icons.Rounded.SwapVert, run = onReorder) else null,
                    if (!c.saved) ChatAction(if (c.muted) "Unmute" else "Mute", if (c.muted) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff) { onFlag("mute", !c.muted) } else null,
                    ChatAction("Clear history", Icons.Rounded.CleaningServices, destructive = true) { clearAsk = true },
                    ChatAction("Delete chat", Icons.Rounded.Delete, destructive = true) { deleteAsk = true },
                ),
                onDismiss = { menu = false },
            )
            if (deleteAsk) DeleteChatDialog(saved = c.saved, onDismiss = { deleteAsk = false }) { forAll -> onFlag(if (forAll) "delete_all" else "delete_me", true) }
            if (clearAsk) ClearHistoryDialog(peer = if (c.saved) null else c.peer.name(), onDismiss = { clearAsk = false }) { forAll -> onFlag(if (forAll) "clear_all" else "clear_me", true) }
        },
        supportingContent = {
            Text(
                preview,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (c.unread > 0) FontWeight.SemiBold else null,
                color = if (c.unread > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(alochat.core.listTime(c.lastMessage?.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (c.unread > 0) {
                    Spacer(Modifier.height(6.dp))
                    Badge(containerColor = if (c.muted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary) { Text(if (c.unread > 99) "99+" else "${c.unread}") }
                }
            }
        },
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = { menu = true }),
    )
}

@Composable
fun SavedAvatar(size: androidx.compose.ui.unit.Dp) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(size * 0.5f))
        }
    }
}

@Composable
fun OnlineDot(modifier: Modifier = Modifier) {
    Box(
        modifier.size(14.dp).background(MaterialTheme.colorScheme.background, CircleShape).padding(2.dp)
            .background(Color(0xFF4CAF50), CircleShape)
    )
}

fun presenceText(online: Boolean, lastSeen: String?): String? = when {
    online -> "online"
    lastSeen != null -> "last seen ${relativeTime(lastSeen)}${if (alochat.core.DisplayPrefs.absoluteTime) "" else " ago"}".replace("now ago", "just now")
    else -> null
}

// ---------- chat ----------

class ChatVm(private val app: AloApp, val cid: Long) : ViewModel() {
    var conv by mutableStateOf<Conversation?>(null)
    var error by mutableStateOf<String?>(null)
    val messages = mutableStateListOf<Message>() // newest first
    val payloads = mutableStateMapOf<Long, DmPayload?>()
    var peerRead by androidx.compose.runtime.mutableLongStateOf(0L)
    var typing by mutableStateOf(false)
    var replyTo by mutableStateOf<Message?>(null)
    var peerOnline by mutableStateOf(false)
    var peerLastSeen by mutableStateOf<String?>(null)
    var end by mutableStateOf(false)
    var key: ByteArray? = null
    private var typingJob: Job? = null
    private var lastTypingSent = 0L
    private var loadingMore = false
    /** Your messages waiting to be sent here, soonest first (only you see them). */
    val scheduled = mutableStateListOf<Message>()
    var scheduledCount by androidx.compose.runtime.mutableIntStateOf(0)
    var queueVersion by androidx.compose.runtime.mutableIntStateOf(0)

    init {
        load()
        viewModelScope.launch { app.realtime.events.collect { handle(it) } }
    }

    fun load() {
        viewModelScope.launch {
            try {
                val c: Conversation = app.api.get("/dm/$cid")
                scheduledCount = c.scheduled
                conv = c
                peerRead = c.peerRead
                peerOnline = c.peer.online
                peerLastSeen = c.peer.lastSeen
                key = withContext(Dispatchers.Default) { Dm.key(app, c) }
                val page: List<Message> = app.api.get("/dm/$cid/messages")
                messages.clear()
                add(page)
                end = page.size < 50
                error = null
                markRead()
            } catch (e: ApiException) {
                error = e.message
            }
        }
    }

    private fun add(list: List<Message>, front: Boolean = false) {
        list.forEach { payloads[it.id] = Dm.decode(key, it.body) }
        if (front) messages.addAll(0, list) else messages.addAll(list)
    }

    fun loadMore() {
        if (end || loadingMore || messages.isEmpty()) return
        loadingMore = true
        viewModelScope.launch {
            runCatching { app.api.get<List<Message>>("/dm/$cid/messages?before=${messages.last().id}") }
                .onSuccess { add(it); end = it.size < 50 }
            loadingMore = false
        }
    }

    private fun handle(ev: JsonObject) {
        when (ev.type) {
            "dm.message", "dm.update" -> {
                val m = JsonX.decodeFromJsonElement(Message.serializer(), ev["message"]!!)
                if (m.conversationId != cid) return
                payloads[m.id] = Dm.decode(key, m.body)
                val i = messages.indexOfFirst { it.id == m.id }
                if (i >= 0) messages[i] = m else if (ev.type == "dm.message") messages.add(0, m)
                if (m.senderId != app.store.me.value?.id) {
                    typing = false
                    markRead()
                }
            }
            "dm.delete" -> if (ev.long("conversation_id") == cid) messages.removeAll { it.id == ev.long("message_id") }
            "dm.read" -> if (ev.long("conversation_id") == cid && ev.long("user_id") != app.store.me.value?.id) {
                peerRead = maxOf(peerRead, ev.long("message_id"))
            }
            "dm.typing" -> if (ev.long("conversation_id") == cid) {
                typing = true
                typingJob?.cancel()
                typingJob = viewModelScope.launch { delay(4000); typing = false }
            }
            "dm.reaction" -> if (ev.long("conversation_id") == cid) {
                val i = messages.indexOfFirst { it.id == ev.long("message_id") }
                if (i >= 0) messages[i] = messages[i].copy(
                    reactions = JsonX.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(alochat.core.Reaction.serializer()), ev["reactions"]!!)
                )
            }
            "presence" -> if (ev.long("user_id") == conv?.peer?.id) {
                peerOnline = ev["online"].toString() == "true"
                if (!peerOnline) peerLastSeen = java.time.OffsetDateTime.now().toString()
            }
            "dm.chat_deleted", "dm.cleared" -> if (ev.long("conversation_id") == cid) {
                messages.clear()
                payloads.clear()
                load()
            }
            "dm.scheduled" -> if (ev.long("conversation_id") == cid) { scheduledCount = ev.int("count"); queueVersion++ }
            "ws.open" -> load()
        }
    }

    /** Loads the queue and decrypts it (the key is shared, so your own messages decrypt too). */
    suspend fun loadScheduled(): List<Message> {
        val list: List<Message> = app.api.get("/dm/$cid/scheduled")
        list.forEach { payloads[it.id] = Dm.decode(key, it.body) }
        scheduled.clear(); scheduled.addAll(list)
        scheduledCount = list.size
        return list
    }

    suspend fun sendNow(m: Message) { app.api.post<Message>("/messages/${m.id}/send-now") }

    suspend fun editScheduled(m: Message, text: String) {
        val k = key ?: throw ApiException(0, "Messages can't be encrypted on this device")
        val old = payloads[m.id] ?: throw ApiException(0, "This message can't be decrypted")
        val body = withContext(Dispatchers.Default) { Dm.encode(k, old.copy(t = text)) }
        app.api.patch<Message>("/messages/${m.id}", json("body" to body))
    }

    suspend fun reschedule(m: Message, at: String) { app.api.patch<Message>("/messages/${m.id}", json("schedule_at" to at)) }

    suspend fun deleteScheduled(m: Message) { app.api.delete<Ok>("/messages/${m.id}") }

    /** Toggles one of your reactions (up to 3 different ones per message); the list comes back over the socket. */
    fun react(m: Message, emoji: String) {
        val cur = messages.firstOrNull { it.id == m.id } ?: m
        viewModelScope.launch {
            runCatching {
                val (remove, path) = alochat.core.ui.reactionCall("/messages/${m.id}", cur.reactions, app.store.me.value?.id ?: 0L, emoji)
                if (remove) app.api.delete<JsonObject>(path) else app.api.put<JsonObject>(path, json("emoji" to emoji))
            }
        }
    }

    fun flag(name: String, value: Boolean) {
        viewModelScope.launch { runCatching { conv = app.api.post("/dm/$cid/$name", json("value" to value)) } }
    }

    fun markRead() {
        val me = app.store.me.value?.id
        val latest = messages.firstOrNull { it.senderId != me } ?: return
        viewModelScope.launch { runCatching { app.api.post<Ok>("/dm/$cid/read", json("message_id" to latest.id)) } }
    }

    fun onTyping() {
        val now = System.currentTimeMillis()
        if (now - lastTypingSent > 3000) {
            lastTypingSent = now
            app.realtime.sendTyping(cid)
        }
    }

    suspend fun send(ctx: Context, text: String, att: AttachmentState, scheduleAt: String? = null) {
        val k = key ?: throw ApiException(0, "Messages can't be encrypted on this device")
        val refs = uploadEncrypted(app, ctx, att.items.toList())
        val reply = replyTo?.let { r -> ReplyRef(r.id, r.senderId, Dm.preview(payloads[r.id]).take(120)) }
        val payload = DmPayload(text.trim(), refs, r = reply)
        val body = withContext(Dispatchers.Default) { Dm.encode(k, payload) }
        val m: Message = app.api.post("/dm/$cid/messages", json("body" to body, "media_ids" to refs.map { it.id }, "schedule_at" to scheduleAt))
        if (m.scheduledAt != null) {
            payloads[m.id] = payload
            scheduledCount = maxOf(scheduledCount, scheduled.size + 1)
        } else if (messages.none { it.id == m.id }) {
            payloads[m.id] = payload
            messages.add(0, m)
        }
        replyTo = null
        att.clear()
    }

    suspend fun sendVoice(ctx: Context, file: File, durationMs: Long, wave: List<Int>) {
        val k = key ?: throw ApiException(0, "Messages can't be encrypted on this device")
        val ref = uploadEncrypted(app, ctx, listOf(alochat.core.LocalMedia(file, "audio/mp4", "voice", null, null)))
            .first().copy(d = durationMs, wv = wave)
        val reply = replyTo?.let { r -> ReplyRef(r.id, r.senderId, Dm.preview(payloads[r.id]).take(120)) }
        val payload = DmPayload("", listOf(ref), r = reply)
        val body = withContext(Dispatchers.Default) { Dm.encode(k, payload) }
        val m: Message = app.api.post("/dm/$cid/messages", json("body" to body, "media_ids" to listOf(ref.id)))
        if (messages.none { it.id == m.id }) {
            payloads[m.id] = payload
            messages.add(0, m)
        }
        replyTo = null
        file.delete()
    }

    /** Round video message (encrypted like any DM media; kind "round"). */
    suspend fun sendRound(ctx: Context, file: File, durationMs: Long) {
        val k = key ?: throw ApiException(0, "Messages can't be encrypted on this device")
        val ref = uploadEncrypted(app, ctx, listOf(alochat.core.LocalMedia(file, "video/mp4", "round", null, null))).first().copy(d = durationMs)
        val reply = replyTo?.let { r -> ReplyRef(r.id, r.senderId, Dm.preview(payloads[r.id]).take(120)) }
        val payload = DmPayload("", listOf(ref), r = reply)
        val body = withContext(Dispatchers.Default) { Dm.encode(k, payload) }
        val m: Message = app.api.post("/dm/$cid/messages", json("body" to body, "media_ids" to listOf(ref.id)))
        if (messages.none { it.id == m.id }) {
            payloads[m.id] = payload
            messages.add(0, m)
        }
        replyTo = null
        file.delete()
    }

    suspend fun edit(m: Message, text: String) {
        val k = key ?: return
        val old = payloads[m.id] ?: return
        val body = Dm.encode(k, old.copy(t = text.trim()))
        app.api.patch<Message>("/messages/${m.id}", json("body" to body))
    }

    suspend fun delete(m: Message, forAll: Boolean) {
        app.api.delete<Ok>("/messages/${m.id}?scope=${if (forAll) "all" else "me"}")
        messages.removeAll { it.id == m.id }
    }

    /**
     * Plays an encrypted audio file through the music player. The tapped track is decrypted and starts at once;
     * the newer audio files of this chat are decrypted after it and appended to the queue.
     */
    fun playAudio(ctx: Context, mediaId: String, nameOf: (Long) -> String) {
        val all = messages.reversed().flatMap { m ->
            payloads[m.id]?.m.orEmpty().filter { it.kind == "file" && isAudioName(it.n) }
                .mapNotNull { r -> m.media.firstOrNull { it.id == r.id }?.url?.let { url -> Triple(r, url, nameOf(m.senderId)) } }
        }
        val start = all.indexOfFirst { it.first.id == mediaId }
        if (start < 0) return
        viewModelScope.launch {
            suspend fun track(t: Triple<DmMedia, String, String>) =
                chatTrack(t.first.id, t.first.n ?: "Audio", t.third, android.net.Uri.fromFile(Dm.file(app, ctx, t.first, t.second)).toString())
            runCatching { app.music.play(listOf(track(all[start])), 0) }.onFailure { return@launch }
            for (t in all.drop(start + 1)) runCatching { app.music.append(listOf(track(t))) }
        }
    }

    var gone by mutableStateOf(false)

    /** Clear history: the chat stays. forAll deletes the messages for both people. */
    suspend fun clearHistory(forAll: Boolean) {
        app.api.post<Ok>("/dm/$cid/clear?scope=${if (forAll) "all" else "me"}")
        messages.clear(); payloads.clear()
    }

    suspend fun deleteChat(forAll: Boolean) {
        app.api.delete<Ok>("/dm/$cid?scope=${if (forAll) "all" else "me"}")
        if (forAll) gone = true else { messages.clear(); payloads.clear() }
    }
}

@Composable
fun ChatWithScreen(userId: Long, nav: Nav) {
    val app = LocalContext.current.xd
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(userId) {
        runCatching { app.api.post<Conversation>("/dm/with/$userId") }
            .onSuccess { nav.replaceWithChat(it.id) }
            .onFailure { error = it.userMessage() }
    }
    if (error != null) {
        Scaffold(topBar = { BackTopBar("", nav::back) }) { MessageBox(Icons.Rounded.PersonOff, error!!, Modifier.padding(it)) }
    } else LoadingBox()
}

@Composable
fun ChatScreen(cid: Long, nav: Nav) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val vm: ChatVm = viewModel(key = "chat-$cid") { ChatVm(app, cid) }
    val att = rememberAttachments(snack)
    var attachSheet by remember { mutableStateOf(false) }
    if (attachSheet) AttachSheet(att, onPoll = null) { attachSheet = false }
    val hideVoice = app.prefs.state.observed().hideVoice
    val sel = remember(cid) { Selection() }
    LaunchedEffect(vm.messages.size) { sel.keepOnly(vm.messages.map { it.id }) }
    /** selected messages, oldest first */
    fun picked() = vm.messages.filter { it.id in sel }.reversed()
    var deleteSelected by remember { mutableStateOf(false) }
    var forwardingDm by remember { mutableStateOf<List<Message>?>(null) }
    forwardingDm?.let { fms ->
        val meNow = currentMe()
        val items = remember(fms) {
            fms.mapNotNull { fm ->
                val p = vm.payloads[fm.id] ?: return@mapNotNull null
                val from = if (fm.senderId == meNow?.id) (meNow?.let { it.displayName ?: it.handle } ?: "") else (vm.conv?.peer?.name() ?: "")
                dmFwd(app, fm, p, from)
            }
        }
        ForwardTargetsSheet(
            count = items.size,
            onChat = { c -> forwardToRoom(app, c.id, items) },
            onUser = { u -> forwardToUser(app, u.id, items) },
            onDismiss = { forwardingDm = null; sel.clear() },
        )
    }
    if (deleteSelected) {
        val ms = picked()
        DeleteSelectedDialog(ms.size, forMeOption = true, forEveryone = vm.conv?.saved != true && ms.all { it.senderId == currentMe()?.id },
            onDismiss = { deleteSelected = false }) { forAll ->
            sel.clear()
            scope.act(snack) { deleteAll(ms) { vm.delete(it, forAll) } }
        }
    }
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    val text = field.text
    fun setText(v: String) { field = androidx.compose.ui.text.input.TextFieldValue(v, androidx.compose.ui.text.TextRange(v.length)) }
    var sending by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Message?>(null) }
    fun doSend(at: String?) {
        sending = true
        val target = editing
        scope.act(snack) {
            try {
                if (target != null) vm.edit(target, text) else vm.send(ctx, text, att, at)
                setText("")
                editing = null
                if (at != null) snack.showSnackbar(localized(alochat.app.R.string.scheduled))
            } finally {
                sending = false
            }
        }
    }
    var scheduling by remember { mutableStateOf(false) }
    if (scheduling) ScheduleDialog(onDismiss = { scheduling = false }) { at -> doSend(at) }
    var queueOpen by remember { mutableStateOf(false) }
    if (queueOpen) ScheduledQueueSheet(
        title = localized(alochat.app.R.string.scheduled),
        refreshKey = vm.queueVersion,
        load = { vm.loadScheduled().map { m -> QueueItem(m.id, m.scheduledAt, Dm.preview(vm.payloads[m.id]), vm.payloads[m.id]?.t) } },
        onSendNow = { item -> vm.scheduled.firstOrNull { it.id == item.id }?.let { vm.sendNow(it) } },
        onEdit = { item, t -> vm.scheduled.firstOrNull { it.id == item.id }?.let { vm.editScheduled(it, t) } },
        onReschedule = { item, at -> vm.scheduled.firstOrNull { it.id == item.id }?.let { vm.reschedule(it, at) } },
        onDelete = { item -> vm.scheduled.firstOrNull { it.id == item.id }?.let { vm.deleteScheduled(it) } },
        onDismiss = { queueOpen = false },
    )
    val rec = rememberRecordCtl()
    val meId = currentMe()?.id
    val list = rememberLazyListState()
    list.OnNearEnd { vm.loadMore() }

    DisposableEffect(cid) {
        app.openChatId = cid
        Notifs.clearDm(ctx, cid)
        onDispose { if (app.openChatId == cid) app.openChatId = null }
    }
    LaunchedEffect(vm.messages.firstOrNull()?.id) { if (list.firstVisibleItemIndex < 3) list.animateScrollToItem(0) }
    LaunchedEffect(vm.gone) { if (vm.gone) nav.back() }
    var chatDelete by remember { mutableStateOf(false) }
    if (chatDelete) DeleteChatDialog(saved = vm.conv?.saved == true, onDismiss = { chatDelete = false }) { forAll ->
        scope.act(snack) { vm.deleteChat(forAll); if (forAll) nav.back() }
    }
    var chatClear by remember { mutableStateOf(false) }
    if (chatClear) ClearHistoryDialog(peer = vm.conv?.takeIf { !it.saved }?.peer?.name(), onDismiss = { chatClear = false }) { forAll ->
        scope.act(snack) { vm.clearHistory(forAll); snack.showSnackbar(localized(alochat.app.R.string.history_cleared)) }
    }

    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(searching, query.isNotBlank()) {
        var guard = 0
        while (searching && query.isNotBlank() && !vm.end && guard++ < 40) { vm.loadMore(); delay(400) }
    }
    val conv = vm.conv
    Scaffold(
        topBar = {
            if (sel.active) SelectionTopBar(
                sel.ids.size,
                onClose = sel::clear,
                onCopy = { copySelected(ctx, picked().map { vm.payloads[it.id]?.t.orEmpty() }); sel.clear() },
                onForward = { forwardingDm = picked() },
                onDelete = { deleteSelected = true },
            ) else if (searching) ChatSearchBar(query, { query = it }) { searching = false; query = "" }
            else
            TopAppBar(
                title = {
                    if (conv != null) {
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = !conv.saved) { nav.profile(conv.peer.id) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (conv.saved) SavedAvatar(36.dp) else Avatar(conv.peer.avatar, 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                if (conv.saved) Text(localized(alochat.app.R.string.saved_messages), style = MaterialTheme.typography.titleMedium)
                                else UserName(conv.peer, style = MaterialTheme.typography.titleMedium)
                                val sub = when {
                                    conv.saved -> null
                                    vm.typing -> "typing…"
                                    else -> presenceText(vm.peerOnline, vm.peerLastSeen) ?: "@${conv.peer.handle}"
                                }
                                if (sub != null) Text(
                                    sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (vm.typing || vm.peerOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                },
                navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    if (conv != null) {
                        var menu by remember { mutableStateOf(false) }
                        val callsOn = ctx.xd.flags.collectAsState().value.calls
                        val callPerms =rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { res ->
                            if (res[android.Manifest.permission.RECORD_AUDIO] == true) ctx.xd.calls.call(conv.peer)
                        }
                        fun startCall() {
                            val need = buildList { add(android.Manifest.permission.RECORD_AUDIO); if (android.os.Build.VERSION.SDK_INT >= 33) add(android.Manifest.permission.POST_NOTIFICATIONS) }
                            callPerms.launch(need.toTypedArray())
                        }
                        if (!conv.saved && conv.peer.canCall && callsOn) IconButton(onClick = { startCall() }) { Icon(Icons.Rounded.Call, "Call") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                            DropdownMenu(menu, { menu = false }) {
                                // order: search → profile → notifications → pin → delete
                                MenuItem("Search", Icons.Rounded.Search) { menu = false; searching = true }
                                if (!conv.saved) MenuItem("View profile", Icons.Rounded.Person) { menu = false; nav.profile(conv.peer.id) }
                                if (!conv.saved) MenuItem(if (conv.muted) "Unmute" else "Mute", if (conv.muted) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff) { menu = false; vm.flag("mute", !conv.muted) }
                                MenuItem(if (conv.pinned) "Unpin chat" else "Pin chat", Icons.Rounded.PushPin) { menu = false; vm.flag("pin", !conv.pinned) }
                                MenuItem("Clear history", Icons.Rounded.CleaningServices) { menu = false; chatClear = true }
                                MenuItem("Delete chat", Icons.Rounded.Delete) { menu = false; chatDelete = true }
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            val c = vm.conv
            if (c != null) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.navigationBarsPadding().imePadding()) {
                        when {
                            c.peer.banned -> Note("This account is banned")
                            c.peer.publicKey == null -> Note("This user can't receive messages yet")
                            vm.key == null -> Note("Messages can't be decrypted on this device. Sign in again with your password.")
                            else -> {
                                ScheduledPill(vm.scheduledCount) { queueOpen = true }
                                vm.replyTo?.let { r ->
                                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.AutoMirrored.Rounded.Reply, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(8.dp))
                                        Column(Modifier.weight(1f)) {
                                            if (r.senderId == meId) Text(localized(alochat.app.R.string.you), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                                            else alochat.core.ui.UserName(c.peer, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, small = true)
                                            Text(Dm.preview(vm.payloads[r.id]), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        IconButton(onClick = { vm.replyTo = null }) { Icon(Icons.Rounded.Close, "Cancel reply") }
                                    }
                                }
                                if (editing != null) {
                                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(8.dp))
                                        Text(localized(alochat.app.R.string.editing), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                        TextAction("Cancel", { editing = null; setText("") })
                                    }
                                }
                                AttachmentStrip(att, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
                                FormatBar(field, { field = it })
                                if (rec.phase == RecPhase.Preview) RecordPreview(rec, sending) { r ->
                                    sending = true
                                    scope.act(snack) {
                                        try {
                                            if (r.round) vm.sendRound(ctx, r.file, r.durationMs) else vm.sendVoice(ctx, r.file, r.durationMs, r.wave ?: List(48) { 3 })
                                            rec.sent()
                                        } finally { sending = false }
                                    }
                                } else
                                Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (rec.phase == RecPhase.Recording) RecordingInfo(rec)
                                    if (rec.phase != RecPhase.Recording) TextField(
                                        value = field,
                                        onValueChange = { if (it.text.length <= alochat.core.Limits.MESSAGE) { field = it; vm.onTyping() } },
                                        placeholder = { Text(localized(alochat.app.R.string.message)) },
                                        trailingIcon = {
                                            IconButton(onClick = { attachSheet = true }, enabled = !att.full && !sending && editing == null) {
                                                Icon(Icons.Rounded.AttachFile, "Attach")
                                            }
                                        },
                                        maxLines = 6,
                                        shape = RoundedCornerShape(24.dp),
                                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                        colors = TextFieldDefaults.colors(
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent,
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    // tap: voice <-> round video; hold: record; release: preview
                                    if (rec.phase == RecPhase.Recording || (text.isBlank() && att.items.isEmpty() && editing == null && !sending && !hideVoice)) {
                                        RecordButton(rec)
                                    } else
                                    SendButton(
                                        enabled = !sending && (text.isNotBlank() || (editing == null && att.items.isNotEmpty())) && text.length <= alochat.core.Limits.MESSAGE,
                                        sending = sending,
                                        onClick = { doSend(null) },
                                        // hold to send later
                                        onLongClick = if (editing == null) ({ scheduling = true }) else null,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize()) {
        when {
            conv == null && vm.error != null -> ErrorBox(vm.error!!, Modifier.padding(pad)) { vm.load() }
            conv == null -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                state = list,
                reverseLayout = true,
                contentPadding = PaddingValues(
                    top = pad.calculateTopPadding() + 8.dp,
                    bottom = pad.calculateBottomPadding() + 8.dp,
                    start = 12.dp,
                    end = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(vm.messages, key = { _, it -> it.id }) { i, m ->
                    // newest first + reverse layout: show the date above the first message of each day
                    val older = vm.messages.getOrNull(i + 1)
                    Column {
                    if (if (older == null) vm.end else !alochat.core.sameDay(older.createdAt, m.createdAt)) alochat.core.ui.DateChip(m.createdAt)
                    androidx.compose.runtime.CompositionLocalProvider(LocalAudioQueue provides { mid -> vm.playAudio(ctx, mid) { id -> if (id == meId) "You" else conv.peer.name() } }) {
                    SelectableMessage(sel, m.id) {
                    Bubble(
                        app = app,
                        m = m,
                        payload = vm.payloads[m.id],
                        mine = m.senderId == meId,
                        read = m.id <= vm.peerRead,
                        onEdit = { editing = m; setText(vm.payloads[m.id]?.t ?: "") },
                        onReply = { vm.replyTo = m; editing = null },
                        onReact = { e -> vm.react(m, e) },
                        meId = meId ?: 0,
                        nameOf = { id -> if (id == meId) "You" else conv.peer.name() },
                        onOpenUser = nav::profile,
                        onForward = { forwardingDm = listOf(m) },
                        onOpenShare = { r -> when (r.type) { "post" -> nav.post(r.id); "story" -> r.a?.let(nav::stories); else -> nav.clip(r.id) } },
                        onDelete = { forAll -> scope.act(snack) { vm.delete(m, forAll) } },
                        selecting = sel.active,
                        onSelect = { sel.toggle(m.id) },
                    )
                    }
                    }
                    }
                }
                if (vm.end) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Lock, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "End-to-end encrypted",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        // search over decrypted messages (E2E: only this device can read them); older pages load while searching
        if (searching && conv != null) {
            val q = query.trim()
            val hits = if (q.isEmpty()) emptyList() else vm.messages.mapNotNull { m ->
                val tx = vm.payloads[m.id]?.t ?: return@mapNotNull null
                if (!tx.contains(q, ignoreCase = true)) null
                else SearchHit(m.id, if (m.senderId == meId) "You" else conv.peer.name(), tx, m.createdAt)
            }
            ChatSearchResults(q, hits, busy = !vm.end, onOpen = { h ->
                searching = false; query = ""
                scope.launch { vm.messages.indexOfFirst { it.id == h.key }.takeIf { it >= 0 }?.let { list.animateScrollToItem(it) } }
            }, modifier = Modifier.padding(top = pad.calculateTopPadding()))
        }
        // date of what is on screen while scrolling
        alochat.core.ui.FloatingDate(list, { k -> vm.messages.firstOrNull { it.id == k }?.createdAt },
            Modifier.align(Alignment.TopCenter).padding(top = pad.calculateTopPadding() + 8.dp),
            hasChip = { k ->
                val i = vm.messages.indexOfFirst { it.id == k }
                i >= 0 && vm.messages.getOrNull(i + 1).let { o -> if (o == null) vm.end else !alochat.core.sameDay(o.createdAt, vm.messages[i].createdAt) }
            })
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(20.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(
    app: AloApp,
    m: Message,
    payload: DmPayload?,
    mine: Boolean,
    read: Boolean,
    onEdit: () -> Unit,
    onDelete: (Boolean) -> Unit,
    onOpenShare: (ShareRef) -> Unit,
    onReply: () -> Unit,
    onReact: (String) -> Unit,
    meId: Long,
    nameOf: (Long) -> String = { "" },
    onOpenUser: (Long) -> Unit = {},
    onForward: () -> Unit = {},
    selecting: Boolean = false,
    onSelect: () -> Unit = {},
) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<Int?>(null) }
    val container = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(20.dp, 20.dp, if (mine) 6.dp else 20.dp, if (mine) 20.dp else 6.dp)

    // Map encrypted refs to server media rows (for expiry state) and decrypted local files.
    val voice = payload?.m.orEmpty().filter { it.kind == "voice" }
    val refs = payload?.m.orEmpty().filter { it.kind != "voice" && it.kind != "file" && it.kind != "round" }
    val roundFiles = payload?.m.orEmpty().filter { it.kind == "round" }.map { r ->
        val row = m.media.firstOrNull { it.id == r.id }
        produceState<File?>(null, r.id, row?.url) { value = row?.url?.let { url -> runCatching { Dm.file(app, ctx, r, url) }.getOrNull() } }
    }
    val fileRefs = payload?.m.orEmpty().filter { it.kind == "file" }
    val voiceFiles = voice.map { r ->
        val row = m.media.firstOrNull { it.id == r.id }
        r to produceState<File?>(null, r.id, row?.url) { value = row?.url?.let { url -> runCatching { Dm.file(app, ctx, r, url) }.getOrNull() } }
    }
    val rows = refs.map { r -> m.media.firstOrNull { it.id == r.id } ?: MediaItem(r.id, r.kind, expired = true) }
    val files = refs.mapIndexed { i, r ->
        val row = rows[i]
        produceState<File?>(null, r.id, row.url) {
            value = row.url?.let { url -> runCatching { Dm.file(app, ctx, r, url) }.getOrNull() }
        }
    }
    val items = rows.mapIndexed { i, row -> row.copy(width = refs[i].w, height = refs[i].h, kind = refs[i].kind) }

    alochat.core.ui.SwipeToReply(onReply = onReply, modifier = Modifier.fillMaxWidth(), enabled = !selecting) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
    // inner box = the bubble itself, so the menu pops up next to it (not at the screen edge)
    Box {
    // tap = menu, long press (also on photos, cards and files inside) = select
    androidx.compose.runtime.CompositionLocalProvider(alochat.core.ui.LocalLongPress provides onSelect) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .clip(shape)
                .background(container)
                .combinedClickable(onClick = { menu = true }, onLongClick = onSelect)
                .padding(4.dp)
        ) {
            val t = payload?.t.orEmpty()
            alochat.core.ui.BubbleLayout(top = { Column {
            payload?.f?.let { from ->
                Text("Forwarded from $from", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp))
            }
            if (items.isNotEmpty()) {
                MediaGrid(items, model = { item -> files[items.indexOf(item)].value }, onOpen = { viewer = it })
            }
            payload?.r?.let { r ->
                Row(
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp))
                        .background(content.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Box(Modifier.width(3.dp).height(36.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(nameOf(r.from), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        Text(r.text.ifBlank { "Message" }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.8f))
                    }
                }
            }
            payload?.s?.let { ref -> SharedCard(ref) { onOpenShare(ref) } }
            fileRefs.forEach { r ->
                val row = m.media.firstOrNull { it.id == r.id }
                FileCard(r.n ?: "file", r.sz ?: row?.size ?: 0L, content, expired = row?.url == null, mediaId = r.id) {
                    Dm.file(app, ctx, r, row?.url ?: throw alochat.core.ApiException(410, "File expired"))
                }
            }
            roundFiles.forEach { f -> RoundVideo(f.value?.let { android.net.Uri.fromFile(it).toString() }) }
            voiceFiles.forEach { (r, f) ->
                if (m.media.firstOrNull { it.id == r.id }?.expired != false && f.value == null) {
                    Text(localized(alochat.app.R.string.voice_message_unavailable), style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.7f), modifier = Modifier.padding(10.dp))
                } else VoiceBubble(f.value, r.d ?: 0L, r.wv ?: List(48) { 3 }, content)
            }
            } }, footer = {
            // text on the left, time pinned to the right edge of the bubble
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = if (t.isEmpty()) Arrangement.End else Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                if (t.isNotEmpty()) {
                    alochat.core.ui.ExpandableText(
                        if (payload == null) androidx.compose.ui.text.AnnotatedString(t) else alochat.core.ui.linkify(t),
                        Modifier.weight(1f, fill = false),
                        collapsedLines = alochat.core.ui.Collapse.MESSAGE,
                        color = if (payload == null) content.copy(alpha = 0.6f) else content,
                    )
                }
                Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        (if (m.editedAt != null) "edited · " else "") + clockTime(m.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = content.copy(alpha = 0.7f),
                    )
                    if (mine) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            if (read) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                            if (read) "Read" else "Sent",
                            tint = content.copy(alpha = if (read) 1f else 0.7f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            }, bottom = { Column {
            alochat.core.ui.ReactionChips(
                m.reactions, meId, content,
                onToggle = { emoji, _ -> onReact(emoji) },
                onOpenUser = onOpenUser,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
            if (rows.any { it.expired }) {
                Text(
                    MEDIA_EXPIRED_TEXT,
                    style = MaterialTheme.typography.labelSmall,
                    color = content.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            } })
        }
        }
        alochat.core.ui.MessageMenu(menu, { menu = false }, onReact = { e -> menu = false; onReact(e) }) {
            MenuItem("Reply", Icons.AutoMirrored.Rounded.Reply) { menu = false; onReply() }
            if (payload != null) MenuItem("Forward", Icons.Rounded.Shortcut) { menu = false; onForward() }
            if (!payload?.t.isNullOrEmpty()) MenuItem("Copy", Icons.Rounded.ContentCopy) { menu = false; ctx.copyText(payload!!.t) }
            if (mine && payload != null) MenuItem("Edit", Icons.Rounded.Edit) { menu = false; onEdit() }
            MenuItem("Select", Icons.Rounded.CheckCircle) { menu = false; onSelect() }
            MenuItem("Delete", Icons.Rounded.Delete) { menu = false; confirmDelete = true }
        }
    }
    }
    }
    if (confirmDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(localized(alochat.app.R.string.delete_message)) },
            text = { Column {
                androidx.compose.material3.TextButton(onClick = { confirmDelete = false; onDelete(false) }, modifier = Modifier.fillMaxWidth()) { Text(localized(alochat.app.R.string.delete_for_me)) }
                androidx.compose.material3.TextButton(
                    onClick = { confirmDelete = false; onDelete(true) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(localized(alochat.app.R.string.delete_for_everyone)) }
            } },
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmDelete = false }) { Text(localized(alochat.app.R.string.cancel)) } },
        )
    }
    viewer?.let { start ->
        MediaViewer(items.mapIndexed { i, it -> ViewerItem(files[i].value?.let { f -> if (it.kind == "video") android.net.Uri.fromFile(f).toString() else f }, it.kind == "video") }, start) { viewer = null }
    }
}

@Composable
fun TextAction(text: String, onClick: () -> Unit) = alochat.core.ui.TextAction(text, onClick)

@Suppress("unused")
private val unusedShape = CircleShape

@Composable
fun DeleteChatDialog(saved: Boolean, onDismiss: () -> Unit, onDelete: (forAll: Boolean) -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localized(alochat.app.R.string.delete_chat)) },
        text = { Column {
            androidx.compose.material3.TextButton(onClick = { onDismiss(); onDelete(false) }, modifier = Modifier.fillMaxWidth()) { Text(localized(alochat.app.R.string.delete_for_me)) }
            if (!saved) androidx.compose.material3.TextButton(
                onClick = { onDismiss(); onDelete(true) },
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(localized(alochat.app.R.string.delete_for_both)) }
        } },
        confirmButton = {},
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}
/** Clear history (the chat stays in the list). [peer] null = Saved messages (only "for me"). */
@Composable
fun ClearHistoryDialog(peer: String?, onDismiss: () -> Unit, onClear: (forAll: Boolean) -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localized(alochat.app.R.string.clear_history)) },
        text = { Column {
            Text(localized(alochat.app.R.string.all_messages_in_this_chat_will_be_removed_the_chat_stays_in_your_list), color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp))
            androidx.compose.material3.TextButton(onClick = { onDismiss(); onClear(false) }, modifier = Modifier.fillMaxWidth()) { Text(localized(alochat.app.R.string.clear_for_me)) }
            if (peer != null) androidx.compose.material3.TextButton(
                onClick = { onDismiss(); onClear(true) },
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Clear for me and $peer") }
        } },
        confirmButton = {},
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}

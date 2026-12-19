package alochat.app

import androidx.compose.material.icons.rounded.Search
import alochat.core.ui.LocalSnack
import alochat.core.ui.act
import alochat.core.ui.userMessage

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shortcut
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import alochat.core.ApiException
import alochat.core.ChatInfo
import alochat.core.ChatMsg
import alochat.core.ChatRights
import alochat.core.CommentsPage
import alochat.core.JsonX
import alochat.core.LocalMedia
import alochat.core.Ok
import alochat.core.clockTime
import alochat.core.compactCount
import alochat.core.json
import alochat.core.name
import alochat.core.type
import alochat.core.ui.Avatar
import alochat.core.ui.ErrorBox
import alochat.core.ui.LoadingBox
import alochat.core.ui.MediaGrid
import alochat.core.ui.MediaViewer
import alochat.core.ui.MessageBox
import alochat.core.ui.OnNearEnd
import alochat.core.ui.ReactionChips
import alochat.core.ui.SwipeToReply
import alochat.core.ui.ViewerItem
import alochat.core.ui.linkify
import java.io.File

// =====================================================================
// shared helpers
// =====================================================================

fun chatMsgFrom(ev: JsonObject): ChatMsg = JsonX.decodeFromJsonElement(ChatMsg.serializer(), ev["message"]!!)

fun ChatMsg.preview(): String = when {
    mirror != null -> mirror!!.message.preview()
    text.isNotBlank() -> text.replace(Regex("[*_~`]"), "").take(120)
    voice -> "Voice message"
    round -> "Video message"
    poll != null -> "Poll: ${poll!!.question}"
    share != null -> if (share!!.type == "post") "Post" else "Video"
    media.any { it.kind == "file" } -> media.first { it.kind == "file" }.name ?: "File"
    media.isNotEmpty() -> if (media.first().kind == "video") "Video" else "Photo"
    else -> "Message"
}

@Composable
fun ChatAvatar(url: String?, channel: Boolean, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    if (url != null) Avatar(url, size, modifier, onClick)
    else Surface(
        shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = modifier.size(size).let { if (onClick != null) it.clickable(onClick = onClick) else it },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(if (channel) Icons.Rounded.Campaign else Icons.Rounded.Groups, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(size * 0.5f))
        }
    }
}

/** Downloads a (plain) voice message once and plays it with the regular voice bubble. */
@Composable
fun VoiceFromUrl(url: String?, durationMs: Long, wave: List<Int>, tint: Color) {
    val ctx = LocalContext.current
    val file by produceState<File?>(null, url) {
        value = url?.let { u ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(ctx.cacheDir, "voice/" + u.hashCode().toString(16) + ".m4a").apply { parentFile?.mkdirs() }
                    if (!f.exists() || f.length() == 0L) java.net.URL(u).openStream().use { i -> f.outputStream().use { i.copyTo(it) } }
                    f
                }.getOrNull()
            }
        }
    }
    VoiceBubble(file, durationMs, wave, tint)
}

private val nameColors = listOf(
    Color(0xFFFF8A80), Color(0xFFFFB74D), Color(0xFFFFF176), Color(0xFF81C784),
    Color(0xFF4FC3F7), Color(0xFF9575CD), Color(0xFFF06292), Color(0xFF4DB6AC),
)

fun nameColor(id: Long) = nameColors[(id % nameColors.size).toInt().let { if (it < 0) -it else it }]

// =====================================================================
// room view model
// =====================================================================

class RoomVm(private val app: AloApp, val cid: Long) : ViewModel() {
    var info by mutableStateOf<ChatInfo?>(null)
    var error by mutableStateOf<String?>(null)
    var gone by mutableStateOf(false)
    val messages = mutableStateListOf<ChatMsg>()
    var end by mutableStateOf(false)
    var replyTo by mutableStateOf<ChatMsg?>(null)
    var refreshing by mutableStateOf(false)
    private var loadingMore = false
    private val pendingViews = mutableSetOf<Long>()
    private val sentViews = mutableSetOf<Long>()
    private var viewJob: Job? = null
    /** Scheduled posts in the queue (admins only); [queueVersion] bumps on every change so an open queue reloads. */
    var scheduledCount by androidx.compose.runtime.mutableIntStateOf(0)
    var queueVersion by androidx.compose.runtime.mutableIntStateOf(0)

    init {
        load()
        viewModelScope.launch { app.realtime.events.collect { handle(it) } }
    }

    fun load(pull: Boolean = false) {
        refreshing = pull
        viewModelScope.launch {
            try {
                info = app.api.get<ChatInfo>("/chats/$cid").also { scheduledCount = it.scheduled }
                val page: List<ChatMsg> = app.api.get("/chats/$cid/messages")
                messages.clear(); messages.addAll(page)
                end = page.size < 50
                error = null
                markRead()
            } catch (e: ApiException) {
                if (e.code == 404 || e.code == 403) { if (info == null) error = e.message } else if (info == null) error = e.message
            } finally {
                refreshing = false
            }
        }
    }

    fun refreshInfo() {
        viewModelScope.launch {
            try { info = app.api.get<ChatInfo>("/chats/$cid").also { scheduledCount = it.scheduled } } catch (e: ApiException) { if (e.code == 404) gone = true }
        }
    }

    fun more() {
        if (end || loadingMore || messages.isEmpty()) return
        loadingMore = true
        viewModelScope.launch {
            runCatching { app.api.get<List<ChatMsg>>("/chats/$cid/messages?before=${messages.last().id}") }.onSuccess {
                messages.addAll(it.filter { m -> messages.none { x -> x.id == m.id } }); end = it.size < 50
            }
            loadingMore = false
        }
    }

    fun markRead() {
        val top = messages.firstOrNull()?.id ?: return
        if (info?.me?.member != true) return
        viewModelScope.launch { runCatching { app.api.post<Ok>("/chats/$cid/read", json("message_id" to top)) } }
    }

    private fun upsert(m: ChatMsg) {
        val i = messages.indexOfFirst { it.id == m.id }
        if (i >= 0) messages[i] = m.copy(mine = messages[i].mine || m.mine) else {
            val pos = messages.indexOfFirst { it.id < m.id }.let { if (it < 0) messages.size else it }
            messages.add(pos, m)
        }
    }

    private inline fun patch(id: Long, f: (ChatMsg) -> ChatMsg) {
        val i = messages.indexOfFirst { it.id == id }
        if (i >= 0) messages[i] = f(messages[i])
    }

    private fun handle(ev: JsonObject) {
        val evChat = ev["chat_id"]?.jsonPrimitive?.content?.toLongOrNull() ?: (ev["chat"] as? JsonObject)?.get("id")?.jsonPrimitive?.content?.toLongOrNull()
        when (ev.type) {
            "ws.open" -> load()
            "chat.message" -> if (evChat == cid) { upsert(chatMsgFrom(ev)); markRead() }
            "chat.message_update" -> if (evChat == cid) chatMsgFrom(ev).let { m -> patch(m.id) { old -> m.copy(mine = old.mine) } }
            "chat.message_delete" -> if (evChat == cid) {
                val ids = ev["message_ids"]!!.jsonArray.map { it.jsonPrimitive.long }.toSet()
                messages.removeAll { it.id in ids }
            }
            "chat.reaction" -> if (evChat == cid) {
                val rx = JsonX.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(alochat.core.Reaction.serializer()), ev["reactions"]!!)
                val by = ev["by"]?.jsonPrimitive?.content?.toLongOrNull()
                val byEmojis = (ev["by_emojis"] as? kotlinx.serialization.json.JsonArray)?.map { it.jsonPrimitive.content }
                val me = app.store.me.value?.id ?: 0L
                patch(ev.long("message_id")) { it.copy(reactions = alochat.core.ui.withMine(rx, it.reactions, me, by, byEmojis)) }
            }
            "chat.comments" -> if (evChat == cid) patch(ev.long("message_id")) { it.copy(commentCount = ev.int("comment_count")) }
            "chat.poll" -> if (evChat == cid) reloadMessage(ev.long("message_id"))
            "chat.update" -> if (evChat == cid) refreshInfo()
            "chat.scheduled" -> if (evChat == cid) { scheduledCount = ev.int("count"); queueVersion++ }
            "chat.removed" -> if (evChat == cid) refreshInfo()
            "chat.deleted" -> if (evChat == cid) gone = true
        }
    }

    fun reloadMessage(id: Long) {
        viewModelScope.launch { runCatching { app.api.get<ChatMsg>("/chat-messages/$id") }.onSuccess { m -> patch(id) { m } } }
    }

    suspend fun send(text: String, media: List<LocalMedia>, scheduleAt: String? = null) {
        val ids = uploadPlain(app, media)
        val m: ChatMsg = app.api.post(
            "/chats/$cid/messages",
            json("text" to text.trim(), "media_ids" to ids, "reply_to" to replyTo?.id, "schedule_at" to scheduleAt),
        )
        media.forEach { it.file.delete() }
        replyTo = null
        if (m.scheduledAt == null) upsert(m)
    }

    suspend fun sendVoice(file: File, ms: Long, wave: List<Int>) {
        val media: alochat.core.MediaItem = app.api.upload("/media", file, "audio/mp4")
        val m: ChatMsg = app.api.post("/chats/$cid/messages", json("media_ids" to listOf(media.id), "voice" to true, "voice_ms" to ms, "wave" to wave, "reply_to" to replyTo?.id))
        file.delete()
        replyTo = null
        upsert(m)
    }

    /** Round video message: uploaded as a video (larger limit), flagged "round". */
    suspend fun sendRound(file: File, ms: Long) {
        val media: alochat.core.MediaItem = app.api.upload("/media", file, "video/mp4", mapOf("clip" to "true"))
        val m: ChatMsg = app.api.post("/chats/$cid/messages", json("media_ids" to listOf(media.id), "round" to true, "voice_ms" to ms, "reply_to" to replyTo?.id))
        file.delete()
        replyTo = null
        upsert(m)
    }

    suspend fun sendPoll(question: String, options: List<String>, multiple: Boolean) {
        val m: ChatMsg = app.api.post("/chats/$cid/messages", json("poll" to json("question" to question, "options" to options, "multiple" to multiple)))
        upsert(m)
    }

    suspend fun edit(m: ChatMsg, text: String) {
        val out: ChatMsg = app.api.patch("/chat-messages/${m.id}", json("text" to text.trim()))
        patch(m.id) { out.copy(mine = it.mine) }
    }

    suspend fun delete(m: ChatMsg) {
        app.api.delete<Ok>("/chat-messages/${m.id}")
        messages.removeAll { it.id == m.id }
    }

    /** Toggles one of your reactions (up to 3 different ones per message). */
    fun react(m: ChatMsg, emoji: String) {
        viewModelScope.launch {
            runCatching { toggleChatReaction(app, messages.firstOrNull { it.id == m.id } ?: m, emoji) }
                .onSuccess { rx -> patch(m.id) { it.copy(reactions = rx) } }
        }
    }

    fun vote(m: ChatMsg, options: List<Int>?) {
        viewModelScope.launch {
            runCatching {
                if (options == null) app.api.delete<ChatMsg>("/chat-messages/${m.id}/vote") else app.api.post<ChatMsg>("/chat-messages/${m.id}/vote", json("options" to options))
            }.onSuccess { out -> patch(m.id) { out.copy(mine = it.mine) } }
        }
    }

    suspend fun pin(m: ChatMsg, value: Boolean) {
        app.api.post<Ok>("/chat-messages/${m.id}/pin", json("value" to value))
        refreshInfo()
    }

    suspend fun join() {
        info = app.api.post("/chats/$cid/join")
    }

    suspend fun setMuted(value: Boolean) {
        app.api.post<JsonObject>("/chats/$cid/mute", json("value" to value))
        refreshInfo()
    }

    /** Channel view counting: batches the posts that were on screen. */
    fun seen(ids: Collection<Long>) {
        if (info?.channel != true) return
        val fresh = ids.filter { it !in sentViews }
        if (fresh.isEmpty()) return
        pendingViews.addAll(fresh)
        if (viewJob?.isActive == true) return
        viewJob = viewModelScope.launch {
            delay(1500)
            val batch = pendingViews.toList().also { pendingViews.clear() }
            sentViews.addAll(batch)
            runCatching { app.api.post<JsonObject>("/chats/$cid/views", json("ids" to batch)) }.onSuccess { counts ->
                counts.forEach { (k, v) -> k.toLongOrNull()?.let { id -> patch(id) { m -> m.copy(views = v.jsonPrimitive.content.toIntOrNull() ?: m.views) } } }
            }
        }
    }
}

// =====================================================================
// room screen
// =====================================================================

@Composable
fun RoomScreen(cid: Long, nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val vm: RoomVm = viewModel(key = "room-$cid") { RoomVm(app, cid) }
    val info = vm.info
    val meId = currentMe()?.id ?: 0
    val list = rememberLazyListState()
    var editing by remember { mutableStateOf<ChatMsg?>(null) }
    var forwarding by remember { mutableStateOf<List<ChatMsg>?>(null) }
    var reporting by remember { mutableStateOf<ChatMsg?>(null) }
    val sel = remember(cid) { Selection() }
    var deleteSelected by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    LaunchedEffect(vm.messages.size) { sel.keepOnly(vm.messages.map { it.id }) }
    /** selected messages, oldest first */
    fun picked() = vm.messages.filter { it.id in sel }.reversed()
    var queueOpen by remember { mutableStateOf(false) }
    if (queueOpen) RoomScheduledSheet(cid, vm.queueVersion) { queueOpen = false }
    list.OnNearEnd { vm.more() }
    LaunchedEffect(vm.messages.firstOrNull()?.id) { if (list.firstVisibleItemIndex < 3) list.animateScrollToItem(0) }
    LaunchedEffect(vm.gone) { if (vm.gone) nav.back() }
    androidx.compose.runtime.DisposableEffect(cid) {
        app.openRoomId = cid
        Notifs.clearRoom(app, cid)
        onDispose { if (app.openRoomId == cid) app.openRoomId = null }
    }
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Long } }.collect { vm.seen(it) }
    }

    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var roomHits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var searchBusy by remember { mutableStateOf(false) }
    LaunchedEffect(searching, query) {
        val q = query.trim()
        if (!searching || q.isEmpty()) { roomHits = emptyList(); return@LaunchedEffect }
        delay(300)
        searchBusy = true
        runCatching { app.api.get<List<ChatMsg>>("/chats/$cid/search?q=${android.net.Uri.encode(q)}") }.onSuccess { found ->
            roomHits = found.map { m ->
                SearchHit(m.id, if (info?.channel == true) info.title else (m.sender?.name() ?: "Deleted account"), m.text, m.createdAt)
            }
        }
        searchBusy = false
    }
    Scaffold(
        topBar = {
            if (sel.active && info != null) {
                val canDeleteAll = picked().all { it.mine || info.me.can(ChatRights.DELETE_MESSAGES) }
                SelectionTopBar(
                    sel.ids.size,
                    onClose = sel::clear,
                    onCopy = { copySelected(ctx, picked().map { (it.mirror?.message ?: it).text }); sel.clear() },
                    onForward = { forwarding = picked() },
                    onDelete = if (canDeleteAll) ({ deleteSelected = true }) else null,
                )
            } else if (searching) ChatSearchBar(query, { query = it }) { searching = false; query = "" }
            else
            TopAppBar(
                navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                title = {
                    if (info != null) Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { nav.roomInfo(cid) }.padding(end = 8.dp),
                    ) {
                        ChatAvatar(info.avatar, info.channel, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            alochat.core.ui.VerifiedTitle(info.title, info.verified)
                            Text(
                                alochat.core.memberLabel(info.memberCount, info.channel),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (info != null) IconButton(onClick = { searching = true }) { Icon(Icons.Rounded.Search, "Search") }
                    if (info?.me?.member == true) IconButton(onClick = { scope.act(snack) { vm.setMuted(!info.me.muted) } }) {
                        Icon(if (info.me.muted) Icons.Rounded.NotificationsOff else Icons.Rounded.Notifications, if (info.me.muted) "Unmute" else "Mute")
                    }
                },
            )
        },
        bottomBar = {
            if (info != null) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.navigationBarsPadding().imePadding()) {
                    val me = info.me
                    val restricted = me.restrictedUntil != null
                    when {
                        info.blocked -> RoomNote("This ${if (info.channel) "channel" else "group"} was blocked by aloChat")
                        !me.member && !info.public -> RoomNote("You are not a member")
                        !me.member -> Button(
                            onClick = { scope.act(snack) { vm.join() } },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth().padding(12.dp).height(52.dp),
                        ) { Text(if (info.channel) "Subscribe" else "Join group") }
                        info.channel && !me.can(ChatRights.POST_MESSAGES) -> FilledTonalButton(
                            onClick = { scope.act(snack) { vm.setMuted(!me.muted) } },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth().padding(12.dp).height(52.dp),
                        ) { Text(if (me.muted) "Unmute" else "Mute") }
                        restricted -> RoomNote(
                            if (me.restrictedUntil!!.startsWith("9999")) "You can't send messages in this group"
                            else "You can't send messages until ${alochat.core.fullDate(me.restrictedUntil)}"
                        )
                        else -> Column {
                            if (me.admin) ScheduledPill(vm.scheduledCount) { queueOpen = true }
                            RoomComposer(
                            replyTo = vm.replyTo,
                            replyName = vm.replyTo?.let { authorName(it, info) },
                            onCancelReply = { vm.replyTo = null },
                            editing = editing,
                            onCancelEdit = { editing = null },
                            allowSchedule = me.admin,
                            onSend = { t, media, at -> vm.send(t, media, at); if (at != null) snack.showSnackbar(localized(alochat.app.R.string.scheduled)) },
                            onEdit = { m, t -> vm.edit(m, t); editing = null },
                            onVoice = { f, ms, w -> vm.sendVoice(f, ms, w) },
                            onRound = { f, ms -> vm.sendRound(f, ms) },
                            onPoll = { q, o, multi -> vm.sendPoll(q, o, multi) },
                            placeholder = if (info.channel) "Broadcast" else "Message",
                            mentions = if (info.channel) null else ({ q ->
                                app.api.get<List<alochat.core.ChatMemberInfo>>("/chats/$cid/members?q=${android.net.Uri.encode(q)}").map { it.user }.filter { it.id != meId }
                            }),
                            )
                        }
                    }
                }
            }
        },
    ) { pad ->
        when {
            info == null && vm.error != null -> ErrorBox(vm.error!!, Modifier.padding(pad)) { vm.load() }
            info == null -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            else -> Column(Modifier.padding(top = pad.calculateTopPadding()).fillMaxSize()) {
                info.pinnedMessage?.let { p ->
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PushPin, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(localized(alochat.app.R.string.pinned_message), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(p.preview(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                alochat.core.ui.RefreshBox(vm.refreshing, { vm.load(pull = true) }, Modifier.weight(1f)) {
                    Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        Modifier.fillMaxSize(), state = list, reverseLayout = true,
                        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = pad.calculateBottomPadding() + 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(vm.messages, key = { _, it -> it.id }) { i, m ->
                            val older = vm.messages.getOrNull(i + 1)
                            Column {
                            if (if (older == null) vm.end else !alochat.core.sameDay(older.createdAt, m.createdAt)) alochat.core.ui.DateChip(m.createdAt)
                            androidx.compose.runtime.CompositionLocalProvider(LocalAudioQueue provides { mid -> playRoomAudio(app, vm.messages, info, mid) }) {
                            MessageItem(
                                m, info, meId, nav,
                                onReply = { vm.replyTo = m; editing = null },
                                onReact = { e -> vm.react(m, e) },
                                onVote = { o -> vm.vote(m, o) },
                                onEdit = { editing = m; vm.replyTo = null },
                                onDelete = { scope.act(snack) { vm.delete(m) } },
                                onPin = { scope.act(snack) { vm.pin(m, info.pinnedMessage?.id != m.id) } },
                                onForward = { forwarding = listOf(m) },
                                onReport = { reporting = m },
                                selection = sel,
                            )
                            }
                            }
                        }
                        if (vm.messages.isEmpty()) item {
                            MessageBox(if (info.channel) Icons.Rounded.Campaign else Icons.Rounded.Groups, if (info.channel) "No posts yet" else "No messages yet", Modifier.fillMaxWidth().padding(top = 64.dp))
                        }
                    }
                    alochat.core.ui.FloatingDate(list, { k -> vm.messages.firstOrNull { it.id == k }?.createdAt }, Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                        hasChip = { k ->
                            val i = vm.messages.indexOfFirst { it.id == k }
                            i >= 0 && vm.messages.getOrNull(i + 1).let { o -> if (o == null) vm.end else !alochat.core.sameDay(o.createdAt, vm.messages[i].createdAt) }
                        })
                    // message search (server-side); opening a hit loads older pages until it is in the list
                    if (searching) ChatSearchResults(query.trim(), roomHits, searchBusy, onOpen = { h ->
                        searching = false; query = ""
                        scope.launch {
                            var guard = 0
                            while (vm.messages.none { it.id == h.key } && !vm.end && guard++ < 40) { vm.more(); delay(350) }
                            vm.messages.indexOfFirst { it.id == h.key }.takeIf { it >= 0 }?.let { list.animateScrollToItem(it) }
                        }
                    })
                    }
                }
            }
        }
    }
    forwarding?.let { ms -> ForwardSheet(ms, info?.takeIf { it.channel }?.title) { forwarding = null; sel.clear() } }
    if (deleteSelected) DeleteSelectedDialog(sel.ids.size, forMeOption = false, forEveryone = false, onDismiss = { deleteSelected = false }) {
        val ms = picked()
        sel.clear()
        scope.act(snack) { deleteAll(ms) { vm.delete(it) } }
    }
    reporting?.let { m ->
        ReportDialog(onReport = { r ->
            scope.act(snack) { app.api.post<Ok>("/reports", json("target_type" to "chat_message", "target_id" to m.id, "reason" to r)); snack.showSnackbar(localized(alochat.app.R.string.reported)) }
        }, onDismiss = { reporting = null })
    }
}

/** Copies the texts of selected messages (oldest first, a blank line between them). */
fun copySelected(ctx: android.content.Context, texts: List<String>) {
    val all = texts.filter { it.isNotBlank() }
    if (all.isEmpty()) android.widget.Toast.makeText(ctx, "No text to copy", android.widget.Toast.LENGTH_SHORT).show()
    else ctx.copyText(all.joinToString("\n\n"))
}

/** Deletes messages one by one; keeps going past failures and throws the last error at the end. */
suspend fun <T> deleteAll(items: List<T>, delete: suspend (T) -> Unit) {
    var err: Exception? = null
    for (x in items) {
        try { delete(x) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { err = e }
    }
    err?.let { throw it }
}

@Composable
private fun RoomNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(20.dp))
}

fun authorName(m: ChatMsg, info: ChatInfo?): String = when {
    info?.channel == true -> info.title
    m.sender != null -> m.sender!!.name()
    else -> "Deleted account"
}

// =====================================================================
// messages
// =====================================================================

@Composable
fun MessageItem(
    m: ChatMsg,
    info: ChatInfo,
    meId: Long,
    nav: Nav,
    onReply: () -> Unit,
    onReact: (String) -> Unit,
    onVote: (List<Int>?) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPin: () -> Unit,
    onForward: () -> Unit,
    onReport: () -> Unit,
    showComments: Boolean = true,
    selection: Selection? = null,
) {
    val selecting = selection?.active == true
    // long press selects (when this list supports selection), a tap opens the menu
    val onSelect: (() -> Unit)? = selection?.let { s -> { s.toggle(m.id) } }
    val me = info.me
    val canDelete = m.mine || me.can(ChatRights.DELETE_MESSAGES)
    val canEdit = m.mirror == null && (m.mine || (info.channel && me.can(ChatRights.EDIT_MESSAGES))) && m.poll == null && !m.voice
    val app = LocalContext.current.xd
    var seenBy by remember { mutableStateOf(false) }
    var votes by remember { mutableStateOf(false) }
    val canSeeVotes = !info.channel && m.poll != null && (m.poll!!.voters > 0)
    val menu: @Composable (dismiss: () -> Unit) -> Unit = { dismiss ->
        val ctx = LocalContext.current
        // order: reply → copy/forward → edit/pin → info (seen, votes) → report → delete
        if (me.member || info.public) MenuItem("Reply", Icons.AutoMirrored.Rounded.Reply) { dismiss(); onReply() }
        if (m.text.isNotEmpty()) MenuItem("Copy", Icons.Rounded.ContentCopy) { dismiss(); ctx.copyText(m.text) }
        MenuItem("Forward", Icons.Rounded.Shortcut) { dismiss(); onForward() }
        if (canEdit) MenuItem("Edit", Icons.Rounded.Edit) { dismiss(); onEdit() }
        if (me.can(ChatRights.PIN_MESSAGES) && m.threadId == null) MenuItem(if (info.pinnedMessage?.id == m.id) "Unpin" else "Pin", Icons.Rounded.PushPin) { dismiss(); onPin() }
        if (!info.channel && m.mine && m.scheduledAt == null) MenuItem("Seen by", Icons.Rounded.DoneAll) { dismiss(); seenBy = true }
        if (canSeeVotes) MenuItem("View votes", Icons.Rounded.Poll) { dismiss(); votes = true }
        if (m.poll?.voted?.isNotEmpty() == true) MenuItem("Retract vote", Icons.Rounded.Poll) { dismiss(); onVote(null) }
        if (onSelect != null) MenuItem("Select", Icons.Rounded.CheckCircle) { dismiss(); onSelect() }
        if (!m.mine) MenuItem("Report", Icons.Rounded.Flag) { dismiss(); onReport() }
        if (canDelete) MenuItem("Delete", Icons.Rounded.Delete) { dismiss(); onDelete() }
    }
    SelectableMessage(selection, m.id) {
        SwipeToReply(enabled = (me.member || info.public) && !selecting, onReply = onReply, modifier = Modifier.fillMaxWidth()) {
            if (info.channel) ChannelPost(m, info, meId, nav, onReact, onVote, menu, showComments, onSelect)
            else GroupBubble(m, info, meId, nav, onReact, onVote, menu, onShowVotes = if (canSeeVotes) ({ votes = true }) else null, onSelect = onSelect)
        }
    }
    if (seenBy) UsersSheet("Seen by", "Nobody has read it yet", { app.api.get("/chat-messages/${m.id}/readers") }, nav::profile) { seenBy = false }
    if (votes) m.poll?.let { p ->
        PollVotersSheet(p.options.map { it.text }, { app.api.get("/chat-messages/${m.id}/votes") }, nav::profile) { votes = false }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupBubble(
    m: ChatMsg, info: ChatInfo, meId: Long, nav: Nav,
    onReact: (String) -> Unit, onVote: (List<Int>?) -> Unit,
    menu: @Composable (dismiss: () -> Unit) -> Unit,
    onShowVotes: (() -> Unit)? = null,
    onSelect: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    val hold = onSelect ?: { open = true }
    val mine = m.mine
    val container = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(20.dp, 20.dp, if (mine) 6.dp else 20.dp, if (mine) 20.dp else 6.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (!mine && m.mirror == null) {
            Avatar(m.sender?.avatar, 32.dp, onClick = { m.sender?.let { nav.profile(it.id) } })
            Spacer(Modifier.width(6.dp))
        }
        Box {
            androidx.compose.runtime.CompositionLocalProvider(alochat.core.ui.LocalLongPress provides hold) {
            Column(
                Modifier.widthIn(max = if (m.mirror != null) 340.dp else 300.dp).clip(shape).background(container)
                    .combinedClickable(onClick = { open = true }, onLongClick = hold).padding(4.dp)
            ) {
                if (m.mirror != null) {
                    MirrorCard(m.mirror!!, nav)
                } else {
                    MessageBody(
                        m, content, nav, onVote, meId, onShowVotes = onShowVotes,
                        header = {
                            if (!mine) {
                                val s = m.sender
                                val mod = Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp).clickable { s?.let { nav.profile(it.id) } }
                                if (s != null) alochat.core.ui.UserName(s, mod, style = MaterialTheme.typography.labelLarge, color = nameColor(s.id))
                                else Text(localized(alochat.app.R.string.deleted_account), style = MaterialTheme.typography.labelLarge, color = nameColor(0), modifier = mod)
                            }
                        },
                        bottom = {
                            ReactionChips(m.reactions, meId, content, onToggle = { e, _ -> onReact(e) }, onOpenUser = nav::profile,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        },
                    )
                }
                if (m.mirror != null) ReactionChips(m.reactions, meId, content, onToggle = { e, _ -> onReact(e) }, onOpenUser = nav::profile,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
            }
            alochat.core.ui.MessageMenu(open, { open = false }, onReact = { e -> open = false; onReact(e) }) { menu { open = false } }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelPost(
    m: ChatMsg, info: ChatInfo, meId: Long, nav: Nav,
    onReact: (String) -> Unit, onVote: (List<Int>?) -> Unit,
    menu: @Composable (dismiss: () -> Unit) -> Unit,
    showComments: Boolean,
    onSelect: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    val hold = onSelect ?: { open = true }
    val content = MaterialTheme.colorScheme.onSurface
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        androidx.compose.runtime.CompositionLocalProvider(alochat.core.ui.LocalLongPress provides hold) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .combinedClickable(onClick = { open = true }, onLongClick = hold).padding(4.dp)
        ) {
            MessageBody(m, content, nav, onVote, meId, footer = false)
            ReactionChips(m.reactions, meId, content, onToggle = { e, _ -> onReact(e) }, anonymous = true,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Visibility, null, Modifier.size(14.dp), tint = content.copy(alpha = 0.6f))
                Spacer(Modifier.width(4.dp))
                Text(compactCount(m.views), style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.7f))
                Spacer(Modifier.weight(1f))
                Text(
                    listOfNotNull(m.signature, if (m.editedAt != null) "edited" else null, clockTime(m.scheduledAt ?: m.createdAt)).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.7f),
                )
            }
            if (showComments && info.linked != null && m.scheduledAt == null) {
                androidx.compose.material3.HorizontalDivider(color = content.copy(alpha = 0.1f))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)).clickable { nav.comments(m.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (m.commentCount == 0) "Leave a comment" else "${compactCount(m.commentCount)} comment${if (m.commentCount == 1) "" else "s"}",
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        }
        alochat.core.ui.MessageMenu(open, { open = false }, onReact = { e -> open = false; onReact(e) }) { menu { open = false } }
    }
}

/** A channel post shown inside its discussion group. */
@Composable
private fun MirrorCard(mirror: alochat.core.ChatMirror, nav: Nav) {
    Column(Modifier.padding(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { nav.room(mirror.chat.id) }) {
            ChatAvatar(mirror.chat.avatar, true, 24.dp)
            Spacer(Modifier.width(8.dp))
            Text(mirror.chat.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        MessageBody(mirror.message, MaterialTheme.colorScheme.onSurface, nav, onVote = {}, meId = 0)
        TextButton(onClick = { nav.comments(mirror.message.id) }) {
            Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (mirror.message.commentCount == 0) "Comments" else alochat.core.plural(mirror.message.commentCount, "comment"))
        }
    }
}

@Composable
private fun MessageBody(
    m: ChatMsg, content: Color, nav: Nav, onVote: (List<Int>?) -> Unit, meId: Long, footer: Boolean = true,
    onShowVotes: (() -> Unit)? = null,
    header: @Composable () -> Unit = {},
    bottom: @Composable () -> Unit = {},
) {
    var viewer by remember { mutableStateOf<Int?>(null) }
    val visual = m.media.filter { !m.voice && !m.round && it.kind != "file" }
    val appF = LocalContext.current.xd
    val ctxF = LocalContext.current
    alochat.core.ui.BubbleLayout(top = { Column {
        header()
        m.fwd?.let { f ->
            Text(
                "Forwarded from ${f.name}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp).clickable {
                    when { f.chatId != null -> nav.room(f.chatId!!); f.userId != null -> nav.profile(f.userId!!) }
                },
            )
        }
        m.reply?.let { r ->
            Row(
                Modifier.padding(horizontal = 6.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp))
                    .background(content.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Box(Modifier.width(3.dp).height(36.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(r.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                    Text(r.text, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.8f))
                }
            }
        }
        if (visual.isNotEmpty()) MediaGrid(visual, onOpen = { viewer = it })
        m.media.filter { it.kind == "file" }.forEach { f ->
            FileCard(f.name ?: "file", f.size, content, expired = f.url == null, mediaId = f.id) {
                downloadPlainFile(appF, ctxF, f.id, f.name ?: "file", f.url ?: throw alochat.core.ApiException(410, "File expired"))
            }
        }
        if (m.round) Box(Modifier.padding(4.dp)) { RoundVideo(m.media.firstOrNull()?.url) }
        if (m.voice) VoiceFromUrl(m.media.firstOrNull()?.url, m.voiceMs ?: 0, m.wave ?: List(48) { 3 }, content)
        m.share?.let { s -> SharedCard(ShareRef(s.type, s.id)) { if (s.type == "post") nav.post(s.id) else nav.clip(s.id) } }
        m.poll?.let { p -> PollBox(p, content, onVote) }
    } }, footer = {
        if (m.text.isNotEmpty() || footer || m.poll != null) {
            // text (or poll votes) on the left, time pinned to the bubble's right edge
            val left = m.text.isNotEmpty() || m.poll != null
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = if (left) Arrangement.SpaceBetween else Arrangement.End,
                verticalAlignment = Alignment.Bottom,
            ) {
                if (m.text.isNotEmpty()) alochat.core.ui.ExpandableText(linkify(m.text), Modifier.weight(1f, fill = false), collapsedLines = alochat.core.ui.Collapse.MESSAGE, color = content)
                else m.poll?.let { p ->
                    Text(
                        alochat.core.plural(p.voters, "vote") + if (onShowVotes != null) " · View" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (onShowVotes != null) MaterialTheme.colorScheme.primary else content.copy(alpha = 0.6f),
                        modifier = if (onShowVotes != null) Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onShowVotes) else Modifier,
                    )
                }
                if (footer) {
                    Text(
                        (if (m.editedAt != null) "edited · " else "") + clockTime(m.createdAt),
                        style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }, bottom = bottom)
    viewer?.let { start -> MediaViewer(visual.map { ViewerItem(it.url, it.kind == "video", m.sender?.handle) }, start) { viewer = null } }
}
@Composable
private fun PollBox(p: alochat.core.ChatPoll, content: Color, onVote: (List<Int>?) -> Unit) {
    val voted = p.voted.isNotEmpty()
    var picked by remember(p.voted) { mutableStateOf(p.voted.toSet()) }
    val total = p.options.sumOf { it.votes }.coerceAtLeast(1)
    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp).widthIn(min = 220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(p.question, style = MaterialTheme.typography.titleSmall, color = content)
        Text(if (p.multiple) "Poll · multiple answers" else "Poll", style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.6f))
        p.options.forEachIndexed { i, o ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = !voted) {
                if (p.multiple) picked = if (i in picked) picked - i else picked + i else onVote(listOf(i))
            }.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (p.multiple && !voted) Checkbox(i in picked, { picked = if (i in picked) picked - i else picked + i }, Modifier.size(32.dp))
                    Text(o.text, color = content, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    if (voted) Text("${o.votes * 100 / total}%", style = MaterialTheme.typography.labelMedium, color = content,
                        fontWeight = if (i in p.voted) FontWeight.Bold else null)
                }
                if (voted) LinearProgressIndicator(progress = { o.votes.toFloat() / total }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        if (p.multiple && !voted) TextButton(onClick = { onVote(picked.sorted()) }, enabled = picked.isNotEmpty()) { Text(localized(alochat.app.R.string.vote)) }
    }
}

/** Plays a group/channel audio file with every audio file of the loaded chat as the queue (oldest first, streamed). */
fun playRoomAudio(app: AloApp, messages: List<ChatMsg>, info: ChatInfo, mediaId: String) {
    val tracks = messages.reversed().flatMap { m ->
        val artist = if (info.channel) info.title else (m.sender?.name() ?: info.title)
        m.media.filter { it.kind == "file" && it.url != null && isAudioName(it.name) }.map { chatTrack(it.id, it.name ?: "Audio", artist, it.url!!) }
    }
    val i = tracks.indexOfFirst { it.id == chatTrackId(mediaId) }
    if (i >= 0) app.music.play(tracks, i)
}

/** Toggles [emoji] on a group/channel message and returns the new reaction list. */
suspend fun toggleChatReaction(app: AloApp, m: ChatMsg, emoji: String): List<alochat.core.Reaction> {
    val (remove, path) = alochat.core.ui.reactionCall("/chat-messages/${m.id}", m.reactions, app.store.me.value?.id ?: 0L, emoji)
    val r: JsonObject = if (remove) app.api.delete(path) else app.api.put(path, json("emoji" to emoji))
    return JsonX.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(alochat.core.Reaction.serializer()), r["reactions"]!!)
}

// =====================================================================
// composer
// =====================================================================

@Composable
fun RoomComposer(
    replyTo: ChatMsg?,
    replyName: String?,
    onCancelReply: () -> Unit,
    editing: ChatMsg?,
    onCancelEdit: () -> Unit,
    allowSchedule: Boolean,
    onSend: suspend (String, List<LocalMedia>, String?) -> Unit,
    onEdit: suspend (ChatMsg, String) -> Unit,
    onVoice: suspend (File, Long, List<Int>) -> Unit,
    onRound: suspend (File, Long) -> Unit,
    onPoll: (suspend (String, List<String>, Boolean) -> Unit)?,
    placeholder: String = "Message",
    /** "@" suggestions (group members); null = no mentions here. */
    mentions: (suspend (String) -> List<alochat.core.UserBrief>)? = null,
) {
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val att = rememberAttachments(snack)
    var field by remember { mutableStateOf(TextFieldValue("")) }
    val text = field.text
    var sending by remember { mutableStateOf(false) }
    var polling by remember { mutableStateOf(false) }
    var attachSheet by remember { mutableStateOf(false) }
    val hideVoice = ctx.xd.prefs.state.observed().hideVoice
    if (attachSheet) AttachSheet(att, onPoll = if (onPoll != null) ({ polling = true }) else null) { attachSheet = false }
    var scheduling by remember { mutableStateOf(false) }
    val rec = rememberRecordCtl()
    LaunchedEffect(editing?.id) { editing?.let { field = TextFieldValue(it.text, androidx.compose.ui.text.TextRange(it.text.length)) } }
    FormatBar(field, { field = it })

    fun doSend(at: String?) {
        sending = true
        scope.act(snack) {
            try {
                val target = editing
                if (target != null) onEdit(target, text) else onSend(text, att.items.toList(), at)
                field = TextFieldValue("")
                att.items.clear()
            } finally { sending = false }
        }
    }

    Column {
        if (replyTo != null) Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.Reply, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(replyName ?: "", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                Text(replyTo.preview(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = onCancelReply) { Icon(Icons.Rounded.Close, "Cancel reply") }
        }
        if (editing != null) Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(localized(alochat.app.R.string.editing), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            TextAction("Cancel", { onCancelEdit(); field = TextFieldValue("") })
        }
        AttachmentStrip(att, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
        if (mentions != null && rec.phase == RecPhase.Idle) MentionSuggestions(field, mentions) { field = it }
        if (rec.phase == RecPhase.Preview) RecordPreview(rec, sending) { r ->
            sending = true
            scope.act(snack) {
                try {
                    if (r.round) onRound(r.file, r.durationMs) else onVoice(r.file, r.durationMs, r.wave ?: List(48) { 3 })
                    rec.sent()
                } finally { sending = false }
            }
        } else Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (rec.phase == RecPhase.Recording) RecordingInfo(rec)
            if (rec.phase != RecPhase.Recording) TextField(
                value = field, onValueChange = { if (it.text.length <= alochat.core.Limits.MESSAGE) field = it },
                placeholder = { Text(placeholder) }, maxLines = 6, shape = RoundedCornerShape(24.dp),
                trailingIcon = {
                    IconButton(onClick = { attachSheet = true }, enabled = !sending && editing == null) { Icon(Icons.Rounded.AttachFile, "Attach") }
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(4.dp))
            // tap: voice <-> round video; hold: record; release: preview
            if (rec.phase == RecPhase.Recording || (text.isBlank() && att.items.isEmpty() && editing == null && !sending && !hideVoice)) {
                RecordButton(rec)
            } else {
                if (allowSchedule && editing == null) IconButton(onClick = { scheduling = true }, enabled = !sending) { Icon(Icons.Rounded.Schedule, "Schedule") }
                SendButton(
                    enabled = !sending && (text.isNotBlank() || (editing == null && att.items.isNotEmpty())),
                    sending = sending,
                    onClick = { doSend(null) },
                    onLongClick = if (allowSchedule && editing == null) ({ scheduling = true }) else null,
                )
            }
        }
    }
    if (polling && onPoll != null) PollDialog(onDismiss = { polling = false }) { q, o, multi ->
        scope.act(snack) { onPoll(q, o, multi) }
    }
    if (scheduling) ScheduleDialog(onDismiss = { scheduling = false }) { at -> doSend(at) }
}

@Composable
private fun PollDialog(onDismiss: () -> Unit, onCreate: (String, List<String>, Boolean) -> Unit) {
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var multiple by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localized(alochat.app.R.string.new_poll)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(question, { if (it.length <= 255) question = it }, label = { Text(localized(alochat.app.R.string.question)) }, modifier = Modifier.fillMaxWidth())
                options.forEachIndexed { i, o ->
                    OutlinedTextField(
                        o, { if (it.length <= 100) options[i] = it }, label = { Text("Option ${i + 1}") }, singleLine = true,
                        trailingIcon = if (options.size > 2) ({ IconButton(onClick = { options.removeAt(i) }) { Icon(Icons.Rounded.Close, "Remove") } }) else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (options.size < 10) TextButton(onClick = { options.add("") }) { Text(localized(alochat.app.R.string.add_option)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(localized(alochat.app.R.string.multiple_answers), Modifier.weight(1f))
                    Switch(multiple, { multiple = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onDismiss(); onCreate(question.trim(), options.map { it.trim() }, multiple) },
                enabled = question.isNotBlank() && options.all { it.isNotBlank() },
                shapes = ButtonDefaults.shapes(),
            ) { Text(localized(alochat.app.R.string.create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}

// =====================================================================
// comments of a channel post
// =====================================================================

class CommentsVm(private val app: AloApp, val postId: Long) : ViewModel() {
    var page by mutableStateOf<CommentsPage?>(null)
    var groupInfo by mutableStateOf<ChatInfo?>(null)
    var error by mutableStateOf<String?>(null)
    val messages = mutableStateListOf<ChatMsg>()
    var replyTo by mutableStateOf<ChatMsg?>(null)

    init {
        load()
        viewModelScope.launch { app.realtime.events.collect { handle(it) } }
    }

    fun load() {
        viewModelScope.launch {
            try {
                val p: CommentsPage = app.api.get("/chat-messages/$postId/comments")
                page = p
                messages.clear(); messages.addAll(p.messages)
                p.groupId?.let { gid -> runCatching { groupInfo = app.api.get("/chats/$gid") } }
                error = null
            } catch (e: ApiException) { error = e.message }
        }
    }

    private fun handle(ev: JsonObject) {
        val p = page ?: return
        val evChat = ev["chat_id"]?.jsonPrimitive?.content?.toLongOrNull() ?: (ev["chat"] as? JsonObject)?.get("id")?.jsonPrimitive?.content?.toLongOrNull()
        if (evChat != p.groupId) return
        when (ev.type) {
            "chat.message" -> chatMsgFrom(ev).let { m ->
                if (m.threadId == p.rootId) {
                    val i = messages.indexOfFirst { it.id == m.id }
                    if (i >= 0) messages[i] = m.copy(mine = messages[i].mine || m.mine) else messages.add(0, m)
                }
            }
            "chat.message_delete" -> {
                val ids = ev["message_ids"]!!.jsonArray.map { it.jsonPrimitive.long }.toSet()
                messages.removeAll { it.id in ids }
            }
            "chat.message_update" -> chatMsgFrom(ev).let { m -> val i = messages.indexOfFirst { it.id == m.id }; if (i >= 0) messages[i] = m.copy(mine = messages[i].mine) }
            "chat.reaction" -> {
                val rx = JsonX.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(alochat.core.Reaction.serializer()), ev["reactions"]!!)
                val i = messages.indexOfFirst { it.id == ev.long("message_id") }
                if (i >= 0) messages[i] = messages[i].copy(reactions = rx)
            }
        }
    }

    suspend fun send(text: String, media: List<LocalMedia>) {
        val p = page ?: return
        val ids = uploadPlain(app, media)
        val m: ChatMsg = app.api.post("/chats/${p.groupId}/messages", json("text" to text.trim(), "media_ids" to ids, "thread_id" to p.rootId, "reply_to" to replyTo?.id))
        media.forEach { it.file.delete() }
        replyTo = null
        if (messages.none { it.id == m.id }) messages.add(0, m)
    }

    suspend fun sendVoice(file: File, ms: Long, wave: List<Int>) {
        val p = page ?: return
        val media: alochat.core.MediaItem = app.api.upload("/media", file, "audio/mp4")
        val m: ChatMsg = app.api.post("/chats/${p.groupId}/messages", json("media_ids" to listOf(media.id), "voice" to true, "voice_ms" to ms, "wave" to wave, "thread_id" to p.rootId, "reply_to" to replyTo?.id))
        file.delete(); replyTo = null
        if (messages.none { it.id == m.id }) messages.add(0, m)
    }

    suspend fun sendRound(file: File, ms: Long) {
        val p = page ?: return
        val media: alochat.core.MediaItem = app.api.upload("/media", file, "video/mp4", mapOf("clip" to "true"))
        val m: ChatMsg = app.api.post("/chats/${p.groupId}/messages", json("media_ids" to listOf(media.id), "round" to true, "voice_ms" to ms, "thread_id" to p.rootId, "reply_to" to replyTo?.id))
        file.delete(); replyTo = null
        if (messages.none { it.id == m.id }) messages.add(0, m)
    }

    suspend fun edit(m: ChatMsg, text: String) {
        val out: ChatMsg = app.api.patch("/chat-messages/${m.id}", json("text" to text.trim()))
        val i = messages.indexOfFirst { it.id == m.id }
        if (i >= 0) messages[i] = out
    }

    suspend fun delete(m: ChatMsg) { app.api.delete<Ok>("/chat-messages/${m.id}"); messages.removeAll { it.id == m.id } }

    fun react(m: ChatMsg, emoji: String) {
        viewModelScope.launch {
            runCatching {
                val (remove, path) = alochat.core.ui.reactionCall("/chat-messages/${m.id}", m.reactions, app.store.me.value?.id ?: 0L, emoji)
                val r: JsonObject = if (remove) app.api.delete(path) else app.api.put(path, json("emoji" to emoji))
                JsonX.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(alochat.core.Reaction.serializer()), r["reactions"]!!)
            }.onSuccess { rx -> val i = messages.indexOfFirst { it.id == m.id }; if (i >= 0) messages[i] = messages[i].copy(reactions = rx) }
        }
    }

    /** Reaction on the channel post shown on top (anonymous, like in the channel). */
    fun reactPost(emoji: String) {
        val pg = page ?: return
        viewModelScope.launch {
            runCatching { toggleChatReaction(app, pg.post, emoji) }
                .onSuccess { rx -> page?.let { cur -> page = cur.copy(post = cur.post.copy(reactions = rx)) } }
        }
    }

    /** Poll vote on the channel post or on a comment. */
    fun vote(m: ChatMsg, options: List<Int>?) {
        viewModelScope.launch {
            runCatching {
                if (options == null) app.api.delete<ChatMsg>("/chat-messages/${m.id}/vote") else app.api.post<ChatMsg>("/chat-messages/${m.id}/vote", json("options" to options))
            }.onSuccess { out ->
                val cur = page
                if (cur != null && cur.post.id == m.id) page = cur.copy(post = out.copy(mine = cur.post.mine))
                else { val i = messages.indexOfFirst { it.id == m.id }; if (i >= 0) messages[i] = out.copy(mine = messages[i].mine) }
            }
        }
    }
}

@Composable
fun CommentsScreen(postId: Long, nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val vm: CommentsVm = viewModel(key = "comments-$postId") { CommentsVm(app, postId) }
    val meId = currentMe()?.id ?: 0
    var editing by remember { mutableStateOf<ChatMsg?>(null) }
    var forwarding by remember { mutableStateOf<Pair<List<ChatMsg>, String?>?>(null) }
    var reporting by remember { mutableStateOf<ChatMsg?>(null) }
    val p = vm.page
    val g = vm.groupInfo
    // comments behave like a group, with the viewer allowed to write even before joining
    val asGroup = g?.copy(me = g.me.copy(member = true)) ?: p?.let {
        ChatInfo(id = it.groupId ?: 0, kind = "group", title = "", me = alochat.core.ChatMe(member = true))
    }
    val ctx = LocalContext.current
    val sel = remember(postId) { Selection() }
    var deleteSelected by remember { mutableStateOf(false) }
    LaunchedEffect(vm.messages.size) { sel.keepOnly(vm.messages.map { it.id }) }
    fun picked() = vm.messages.filter { it.id in sel }.reversed()
    Scaffold(
        topBar = {
            if (sel.active && asGroup != null) SelectionTopBar(
                sel.ids.size,
                onClose = sel::clear,
                onCopy = { copySelected(ctx, picked().map { it.text }); sel.clear() },
                onForward = { forwarding = picked() to null },
                onDelete = if (picked().all { it.mine || asGroup.me.can(ChatRights.DELETE_MESSAGES) }) ({ deleteSelected = true }) else null,
            )
            else BackTopBar(if (p == null) "Comments" else "Comments · ${vm.messages.size}", nav::back, subtitle = p?.channel?.title)
        },
        bottomBar = {
            if (p?.rootId != null && asGroup != null) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.navigationBarsPadding().imePadding()) {
                    RoomComposer(
                        replyTo = vm.replyTo, replyName = vm.replyTo?.sender?.name(), onCancelReply = { vm.replyTo = null },
                        editing = editing, onCancelEdit = { editing = null }, allowSchedule = false,
                        onSend = { t, m, _ -> vm.send(t, m) }, onEdit = { m, t -> vm.edit(m, t); editing = null },
                        onVoice = { f, ms, w -> vm.sendVoice(f, ms, w) }, onRound = { f, ms -> vm.sendRound(f, ms) }, onPoll = null,
                    )
                }
            }
        },
    ) { pad ->
        when {
            p == null && vm.error != null -> ErrorBox(vm.error!!, Modifier.padding(pad)) { vm.load() }
            p == null -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            else -> LazyColumn(
                Modifier.fillMaxSize(), reverseLayout = true,
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (p.rootId == null) item { MessageBox(Icons.Outlined.ChatBubbleOutline, "Comments are off for this post", Modifier.fillMaxWidth().padding(top = 32.dp)) }
                else if (vm.messages.isEmpty()) item { MessageBox(Icons.Outlined.ChatBubbleOutline, "No comments yet", Modifier.fillMaxWidth().padding(top = 32.dp)) }
                if (asGroup != null) items(vm.messages, key = { it.id }) { raw ->
                    val m = if (raw.reply?.id == p.rootId) raw.copy(reply = null) else raw
                    MessageItem(
                        m, asGroup, meId, nav,
                        onReply = { vm.replyTo = m; editing = null }, onReact = { e -> vm.react(m, e) }, onVote = { vm.vote(m, it) },
                        onEdit = { editing = m }, onDelete = { scope.act(snack) { vm.delete(m) } }, onPin = {},
                        onForward = { forwarding = listOf(m) to null }, onReport = { reporting = m },
                        selection = sel,
                    )
                }
                item(key = "post") {
                    val ch = ChatInfo(id = p.channel.id, kind = "channel", title = p.channel.title, avatar = p.channel.avatar)
                    Column(Modifier.padding(bottom = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp).clickable { nav.room(p.channel.id) }) {
                            ChatAvatar(p.channel.avatar, true, 32.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(p.channel.title, style = MaterialTheme.typography.titleSmall)
                        }
                        MessageItem(p.post, ch, meId, nav, onReply = {}, onReact = vm::reactPost, onVote = { vm.vote(p.post, it) }, onEdit = {}, onDelete = {}, onPin = {},
                            onForward = { forwarding = listOf(p.post) to p.channel.title }, onReport = { reporting = p.post }, showComments = false)
                    }
                }
            }
        }
    }
    forwarding?.let { (ms, title) -> ForwardSheet(ms, title) { forwarding = null; sel.clear() } }
    if (deleteSelected) DeleteSelectedDialog(sel.ids.size, forMeOption = false, forEveryone = false, onDismiss = { deleteSelected = false }) {
        val ms = picked()
        sel.clear()
        scope.act(snack) { deleteAll(ms) { vm.delete(it) } }
    }
    reporting?.let { m ->
        ReportDialog(onReport = { r ->
            scope.act(snack) { app.api.post<Ok>("/reports", json("target_type" to "chat_message", "target_id" to m.id, "reason" to r)); snack.showSnackbar(localized(alochat.app.R.string.reported)) }
        }, onDismiss = { reporting = null })
    }
}

// =====================================================================
// forwarding
// =====================================================================

/**
 * Picker of forwarding targets: groups/channels where you can post, then people you can message.
 * Tap to select, then Send. The sending runs in the app scope (keeps going after the sheet closes);
 * [onChat]/[onUser] do the sending for one target.
 */
@Composable
fun ForwardTargetsSheet(
    count: Int = 1,
    onChat: suspend (alochat.core.ChatBrief) -> String?,
    onUser: suspend (alochat.core.ShareTarget) -> String?,
    onDismiss: () -> Unit,
) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    var chats by remember { mutableStateOf<List<alochat.core.ChatBrief>?>(null) }
    var people by remember { mutableStateOf<List<alochat.core.ShareTarget>>(emptyList()) }
    val selChats = remember { androidx.compose.runtime.mutableStateMapOf<Long, alochat.core.ChatBrief>() }
    val selUsers = remember { androidx.compose.runtime.mutableStateMapOf<Long, alochat.core.ShareTarget>() }
    LaunchedEffect(Unit) {
        chats = runCatching { app.api.get<List<alochat.core.ChatBrief>>("/share/chats") }.getOrDefault(emptyList())
        people = runCatching { app.api.get<List<alochat.core.ShareTarget>>("/share/targets") }.getOrDefault(emptyList())
    }
    fun send() {
        val cs = selChats.values.toList()
        val us = selUsers.values.toList()
        onDismiss()
        app.scope.launch {
            var ok = 0
            var lastError: String? = null
            for (c in cs) try { onChat(c); ok++ } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { lastError = e.userMessage() }
            for (p in us) try { onUser(p); ok++ } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { lastError = e.userMessage() }
            val total = cs.size + us.size
            snack.currentSnackbarData?.dismiss()
            snack.showSnackbar(when {
                ok == total -> if (total > 1) "Forwarded to $total chats" else "Forwarded"
                ok == 0 -> lastError ?: "Couldn't forward"
                else -> "Forwarded to $ok of $total"
            })
        }
    }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(if (count > 1) "Forward $count messages" else "Forward", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        if (chats == null) Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { LoadingIndicator() }
        else LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 480.dp)) {
            items(chats!!, key = { "c${it.id}" }) { c ->
                val on = c.id in selChats
                androidx.compose.material3.ListItem(
                    leadingContent = { ChatAvatar(c.avatar, c.channel, 40.dp) },
                    headlineContent = { Text(c.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    supportingContent = { Text(if (c.channel) "Channel" else "Group") },
                    trailingContent = { SelectMark(on) },
                    modifier = Modifier.clickable { if (on) selChats.remove(c.id) else selChats[c.id] = c },
                )
            }
            items(people, key = { "u${it.id}" }) { p ->
                val on = p.id in selUsers
                androidx.compose.material3.ListItem(
                    leadingContent = { Avatar(p.avatar, 40.dp) },
                    headlineContent = { alochat.core.ui.UserName(p.brief()) },
                    supportingContent = { Text("@${p.handle}") },
                    trailingContent = { SelectMark(on) },
                    modifier = Modifier.clickable { if (on) selUsers.remove(p.id) else selUsers[p.id] = p },
                )
            }
        }
        val n = selChats.size + selUsers.size
        androidx.compose.animation.AnimatedVisibility(n > 0) {
            Button(
                onClick = ::send,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(52.dp),
            ) { Text(if (n > 1) "Send · $n" else "Send") }
        }
        Spacer(Modifier.height(16.dp))
    }
}
/** Forward group/channel messages (oldest first) with everything in them: media, files, voice, polls, cards. */
@Composable
fun ForwardSheet(msgs: List<ChatMsg>, channelTitle: String?, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val items = remember(msgs) { msgs.map { roomFwd(app, it, channelTitle) } }
    ForwardTargetsSheet(
        count = msgs.size,
        onChat = { c -> forwardToRoom(app, c.id, items) },
        onUser = { p -> forwardToUser(app, p.id, items) },
        onDismiss = onDismiss,
    )
}
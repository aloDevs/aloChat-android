@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package alochat.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.rounded.Send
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.serialization.json.jsonPrimitive
import alochat.core.LiveStream
import alochat.core.StreamSetup
import alochat.core.WatchState
import alochat.core.json
import alochat.core.type
import alochat.core.ui.ErrorBox
import alochat.core.ui.LiveAvatar
import alochat.core.ui.LiveTag
import alochat.core.ui.LoadingBox
import alochat.core.ui.LocalSnack
import alochat.core.ui.MessageBox
import alochat.core.ui.SegmentRow
import alochat.core.ui.SegmentedGroup
import alochat.core.ui.act
import alochat.core.ui.appendName
import alochat.core.ui.userMessage

private fun watching(n: Int) = if (n == 1) "1 watching" else "${alochat.core.compactCount(n)} watching"

/** The HLS stream; reconnects while the stream starts or after a hiccup. */
@Composable
fun LivePlayer(url: String, playing: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var retry by remember { mutableIntStateOf(0) }
    var waiting by remember { mutableStateOf(true) }
    val player = remember(url) {
        ExoPlayer.Builder(ctx).build().apply {
            setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
            setMediaItem(
                MediaItem.Builder().setUri(url).setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
                    .setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(5000).build()).build()
            )
            prepare()
        }
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { retry++ }
            override fun onPlaybackStateChanged(state: Int) { waiting = state != Player.STATE_READY }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    LaunchedEffect(retry) {
        if (retry > 0) {
            delay(3000)
            player.prepare()
        }
    }
    val playingNow by androidx.compose.runtime.rememberUpdatedState(playing)
    alochat.core.ui.PauseInBackground(player) { playingNow }
    // a live stream always continues from "now", not from where it was paused
    LaunchedEffect(playing) { if (playing) player.seekToDefaultPosition() }
    player.playWhenReady = playing
    Box(modifier.background(Color.Black)) {
        AndroidView(
            factory = { PlayerView(it).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT; this.player = player } },
            modifier = Modifier.fillMaxSize(),
        )
        if (waiting) androidx.compose.material3.LoadingIndicator(Modifier.align(Alignment.Center), color = Color.White)
    }
}

/** One stream on the whole screen: the picture, who streams, title and viewers. Pings /watch while on screen. */
@Composable
fun LivePage(s: LiveStream, playing: Boolean, nav: Nav, preview: Boolean = false, inFeed: Boolean = false) {
    val app = LocalContext.current.xd
    var viewers by remember(s.user.id) { mutableIntStateOf(s.viewers) }
    var ended by remember(s.user.id) { mutableStateOf(!s.live) }
    if (playing) LaunchedEffect(s.user.id) {
        while (true) {
            runCatching { app.api.post<WatchState>("/streams/${s.user.id}/watch") }.onSuccess { viewers = it.viewers; ended = !it.live }
            delay(15_000)
        }
    }
    LaunchedEffect(s.user.id) {
        app.realtime.events.collect { e ->
            val uid = e["user_id"]?.jsonPrimitive?.content?.toLongOrNull()
            if (uid == s.user.id && e.type == "stream.ended") ended = true
            if (uid == s.user.id && e.type == "stream.live") ended = false
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (ended) Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.LiveTv, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text(if (preview) "You're not live" else "The stream has ended", color = Color.White, style = MaterialTheme.typography.titleMedium)
            if (preview) Text(localized(alochat.app.R.string.start_streaming_in_obs_and_it_shows_up_here), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
        } else LivePlayer(s.url, playing, Modifier.fillMaxSize())
        // who and what, over a shade so it reads on any picture
        Column(
            Modifier.align(Alignment.TopStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
                // in the feed: below the For you / Following / Live chips; full screen: next to Back
                .then(if (inFeed) Modifier.padding(start = 12.dp, end = 12.dp, top = 56.dp, bottom = 24.dp) else Modifier.statusBarsPadding().padding(start = 56.dp, end = if (preview) 96.dp else 12.dp, top = 8.dp, bottom = 24.dp)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiveAvatar(s.user.avatar, 40.dp, live = false, onClick = { nav.profile(s.user.id) })
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    alochat.core.ui.UserName(s.user, style = MaterialTheme.typography.bodyLarge, color = Color.White)
                    Text(if (preview) "Preview · ${watching(viewers)}" else watching(viewers), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                }
                if (!ended) LiveTag()
            }
            if (s.title.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(s.title, color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!ended) LiveChat(
            s.user.id, playing,
            Modifier.align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f))))
                .padding(bottom = if (inFeed) 8.dp else 0.dp).then(if (inFeed) Modifier else Modifier.navigationBarsPadding()),
        )
    }
}

/** The chat over the bottom of a stream: recent messages and a field to write. Tap a message to delete it (yours, or any in your own stream). */
@Composable
fun LiveChat(streamerId: Long, active: Boolean, modifier: Modifier = Modifier) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val flags by app.flags.collectAsState()
    val me = currentMe()
    val messages = remember(streamerId) { mutableStateListOf<alochat.core.StreamChatMessage>() }
    var text by remember(streamerId) { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    suspend fun load() {
        runCatching { app.api.get<List<alochat.core.StreamChatMessage>>("/streams/$streamerId/chat") }.onSuccess { messages.clear(); messages.addAll(it) }
    }
    LaunchedEffect(streamerId, active) { if (active) load() }
    if (active) alochat.core.ui.AutoRefresh(15_000, streamerId) { load() }
    LaunchedEffect(streamerId) {
        app.realtime.events.collect { e ->
            if (e["streamer_id"]?.jsonPrimitive?.content?.toLongOrNull() != streamerId) return@collect
            when (e.type) {
                "stream.chat" -> e["message"]?.let { m ->
                    val msg = alochat.core.JsonX.decodeFromJsonElement(alochat.core.StreamChatMessage.serializer(), m)
                    if (messages.none { it.id == msg.id }) messages.add(msg)
                }
                "stream.chat.deleted" -> { val id = e["id"]?.jsonPrimitive?.content?.toLongOrNull(); messages.removeAll { it.id == id } }
            }
        }
    }
    Column(modifier.fillMaxWidth().imePadding()) {
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.size - 1) }
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 220.dp),
            state = list, verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        ) {
            items(messages.size, key = { messages[it].id }) { i ->
                val m = messages[i]
                val canDelete = me != null && (m.user.id == me.id || streamerId == me.id)
                Box {
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.35f))
                            .clickable(enabled = canDelete) { menuFor = m.id }.padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString {
                                withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = if (m.user.id == streamerId) alochat.core.ui.LiveRed else Color.White.copy(alpha = 0.75f))) { appendName(m.user) }
                                append("  ")
                                append(m.text)
                            },
                            inlineContent = alochat.core.ui.verifiedInline(),
                            color = Color.White, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    androidx.compose.material3.DropdownMenu(menuFor == m.id, { menuFor = null }) {
                        androidx.compose.material3.DropdownMenuItem({ Text(localized(alochat.app.R.string.delete)) }, {
                            menuFor = null
                            scope.act(snack) { app.api.delete<alochat.core.Ok>("/streams/$streamerId/chat/${m.id}"); messages.remove(m) }
                        })
                    }
                }
            }
        }
        if (flags.streamChat && me != null) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicTextField(
                text, { text = it.take(300) }, singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 16.dp, vertical = 11.dp),
                decorationBox = { inner -> Box { if (text.isEmpty()) Text(localized(alochat.app.R.string.say_something), color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium); inner() } },
            )
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = {
                    val t = text.trim()
                    text = ""
                    scope.act(snack) {
                        val m = app.api.post<alochat.core.StreamChatMessage>("/streams/$streamerId/chat", json("text" to t))
                        if (messages.none { it.id == m.id }) messages.add(m)
                    }
                },
                enabled = text.isNotBlank(),
            ) { Icon(Icons.AutoMirrored.Rounded.Send, "Send", tint = Color.White) }
        }
    }
}

/** "Live" in the Videos tab: everyone streaming now, one per screen, swipe for the next. */
@Composable
fun LiveFeed(nav: Nav, active: Boolean, topTick: Int = 0) {
    val app = LocalContext.current.xd
    val flags by app.flags.collectAsState()
    val items = remember { mutableStateListOf<LiveStream>() }
    var loaded by remember { mutableStateOf(false) }
    suspend fun load() {
        runCatching { app.api.get<List<LiveStream>>("/streams") }.onSuccess { list ->
            // keep the order of what's on screen; new streams go to the end, ended ones stay until the next pull
            val known = items.map { it.user.id }.toSet()
            items.replaceAll { old -> list.firstOrNull { it.user.id == old.user.id } ?: old }
            items.addAll(list.filter { it.user.id !in known })
            loaded = true
        }.onFailure { loaded = true }
    }
    LaunchedEffect(Unit) { load() }
    alochat.core.ui.AutoRefresh(20_000) { load() }
    LaunchedEffect(Unit) { app.realtime.events.collect { if (it.type == "stream.live" || it.type == "ws.open") load() } }
    if (active) KeepScreenOn()
    when {
        !loaded -> LoadingBox()
        items.isEmpty() -> Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            MessageBox(Icons.Rounded.LiveTv, "No one is live right now", text = "Streams show up here as soon as they start")
            if (flags.streams) {
                Spacer(Modifier.height(16.dp))
                Button(onClick = nav::goLive, shapes = ButtonDefaults.shapes()) { Text(localized(alochat.app.R.string.go_live)) }
            }
        }
        else -> {
            val pager = rememberPagerState { items.size }
            LaunchedEffect(topTick) { if (topTick > 0) pager.animateScrollToPage(0) }
            VerticalPager(pager, Modifier.fillMaxSize(), key = { items.getOrNull(it)?.user?.id ?: it }) { page ->
                val s = items.getOrNull(page) ?: return@VerticalPager
                LivePage(s, active && pager.currentPage == page, nav, preview = s.user.id == currentMe()?.id, inFeed = true)
            }
        }
    }
}

/** One person's stream (from their profile); for my own it's the preview. */
@Composable
fun LiveScreen(uid: Long, nav: Nav) {
    val app = LocalContext.current.xd
    var s by remember { mutableStateOf<LiveStream?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(uid) {
        runCatching { app.api.get<LiveStream>("/streams/$uid") }.onSuccess { s = it }.onFailure { error = it.userMessage() }
    }
    KeepScreenOn()
    val mine = uid == currentMe()?.id
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val st = s
        when {
            st != null -> LivePage(st, true, nav, preview = mine)
            error != null -> ErrorBox(error!!) { error = null }
            else -> LoadingBox()
        }
        Row(Modifier.statusBarsPadding().padding(4.dp)) {
            IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
        }
        if (mine) TextButton(
            onClick = nav::goLive,
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(4.dp),
        ) { Text(localized(alochat.app.R.string.settings), color = Color.White) }
    }
}

/** "Go live": what to put into OBS, the title, and the state of the stream. */
@Composable
fun GoLiveScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var setup by remember { mutableStateOf<StreamSetup?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf<String?>(null) }
    var showKey by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }
    suspend fun load() {
        runCatching { app.api.get<StreamSetup>("/streams/me") }
            .onSuccess { setup = it; error = null; if (title == null) title = it.title }
            .onFailure { if (setup == null) error = it.userMessage() }
    }
    LaunchedEffect(Unit) { load() }
    alochat.core.ui.AutoRefresh(5_000) { load() }
    LaunchedEffect(Unit) { app.realtime.events.collect { if (it.type == "stream.live" || it.type == "stream.ended") load() } }
    Scaffold(topBar = { BackTopBar("Go live", nav::back) }) { pad ->
        val s = setup
        when {
            s == null && error != null -> ErrorBox(error!!, Modifier.padding(pad)) { scope.act(snack) { load() } }
            s == null -> LoadingBox(Modifier.padding(pad))
            else -> Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                Surface(
                    color = if (s.live) alochat.core.ui.LiveRed.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (s.live) { LiveTag(); Spacer(Modifier.width(8.dp)) }
                            Text(if (s.blocked) "Streaming is blocked" else if (s.live) watching(s.viewers) else "Not live", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (s.blocked) "Your live streaming was blocked for breaking the Community Guidelines. Details are in Activity → System."
                            else if (s.live) "You're streaming. Stop it in OBS or here." else "Put the server and key below into OBS and press Start Streaming. You go live as soon as OBS connects.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { nav.live(s.user.id) }, enabled = s.live, shapes = ButtonDefaults.shapes()) {
                                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(localized(alochat.app.R.string.preview))
                            }
                            if (s.live) OutlinedButton(onClick = { scope.act(snack) { app.api.post<alochat.core.Ok>("/streams/me/stop"); load() } }, shapes = ButtonDefaults.shapes()) {
                                Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(localized(alochat.app.R.string.end_stream))
                            }
                        }
                    }
                }
                val t = title ?: ""
                OutlinedTextField(
                    t, { title = it.take(100) }, label = { Text(localized(alochat.app.R.string.title)) }, singleLine = true,
                    supportingText = { Text("${t.length}/100") },
                    trailingIcon = if (t != s.title) ({
                        TextButton(onClick = { scope.act(snack) { setup = app.api.put("/streams/me", json("title" to t.trim())); snack.showSnackbar(localized(alochat.app.R.string.saved)) } }) { Text(localized(alochat.app.R.string.save)) }
                    }) else null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                SegmentedGroup(title = localized(alochat.app.R.string.obs_settings_stream_custom)) {
                    item {
                        SegmentRow(it, s.server, Icons.Rounded.Dns, overline = "Server", trailing = {
                            IconButton(onClick = { ctx.copyText(s.server) }) { Icon(Icons.Rounded.ContentCopy, "Copy server") }
                        })
                    }
                    item {
                        SegmentRow(it, if (showKey) s.key else "•".repeat(16), Icons.Rounded.Key, overline = "Stream key", trailing = {
                            Row {
                                IconButton(onClick = { showKey = !showKey }) { Icon(if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (showKey) "Hide key" else "Show key") }
                                IconButton(onClick = { ctx.copyText(s.key) }) { Icon(Icons.Rounded.ContentCopy, "Copy key") }
                            }
                        })
                    }
                }
                Text(
                    "Keep the key secret: anyone with it can stream as you. Recommended: H.264, AAC, keyframe interval 2 s.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                SegmentedGroup {
                    item { SegmentRow(it, "Reset stream key", Icons.Rounded.Refresh, subtitle = localized(alochat.app.R.string.the_old_key_stops_working), danger = true) { resetting = true } }
                }
            }
        }
    }
    if (resetting) AlertDialog(
        onDismissRequest = { resetting = false },
        title = { Text(localized(alochat.app.R.string.reset_stream_key)) },
        text = { Text(localized(alochat.app.R.string.obs_needs_the_new_key_a_stream_that_runs_now_is_cut_off)) },
        confirmButton = {
            TextButton(onClick = { resetting = false; scope.act(snack) { setup = app.api.post("/streams/me/key"); showKey = true } }) { Text(localized(alochat.app.R.string.reset)) }
        },
        dismissButton = { TextButton(onClick = { resetting = false }) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}

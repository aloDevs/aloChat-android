@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package alochat.app

import alochat.core.ui.swipeTabs
import androidx.compose.material.icons.rounded.Download
import alochat.core.ui.LocalSnack
import alochat.core.ui.act

import androidx.compose.foundation.layout.navigationBarsPadding

import androidx.compose.foundation.layout.imePadding

import androidx.compose.ui.focus.onFocusChanged

import androidx.compose.material.icons.automirrored.rounded.Send

import androidx.compose.material.icons.rounded.FavoriteBorder

import androidx.compose.material.icons.rounded.Favorite

import android.media.MediaRecorder
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import alochat.core.Ok
import alochat.core.Story
import alochat.core.StoryGroup
import alochat.core.StoryViewer
import alochat.core.TagPage
import alochat.core.UserBrief
import alochat.core.json
import alochat.core.relativeTime
import alochat.core.type
import alochat.core.ui.Avatar
import alochat.core.ui.LoadingBox
import alochat.core.ui.MessageBox
import java.io.File
import androidx.media3.common.MediaItem as ExoItem

// ---------------- views ----------------

/** Batches "seen" posts/clips and reports them every few seconds. */
object ViewTracker {
    private val posts = HashSet<Long>()
    private val clips = HashSet<Long>()
    private val sent = HashSet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scheduled = false
    lateinit var app: AloApp

    fun post(id: Long) = add("p$id") { posts.add(id) }
    fun clip(id: Long) = add("c$id") { clips.add(id) }

    @Synchronized
    private fun add(key: String, put: () -> Unit) {
        if (!::app.isInitialized || !sent.add(key)) return
        put()
        if (scheduled) return
        scheduled = true
        scope.launch {
            delay(3000)
            val (p, c) = synchronized(this@ViewTracker) {
                scheduled = false
                (posts.toList() to clips.toList()).also { posts.clear(); clips.clear() }
            }
            runCatching { app.api.post<Ok>("/views", json("posts" to p, "clips" to c)) }
        }
    }
}

// ---------------- stories ----------------

@Composable
fun StoryRing(user: UserBrief, size: Dp, unseen: Boolean, add: Boolean = false, onClick: () -> Unit) {
    val ring = if (unseen) Brush.sweepGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.primary))
    else Brush.linearGradient(listOf(MaterialTheme.colorScheme.outlineVariant, MaterialTheme.colorScheme.outlineVariant))
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(size + 12.dp).clickable(onClick = onClick)) {
        Box {
            Box(Modifier.size(size + 8.dp).border(2.5.dp, ring, CircleShape).padding(5.dp)) { Avatar(user.avatar, size) }
            if (add) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.BottomEnd).size(22.dp)) {
                    Icon(Icons.Rounded.Add, "Add story", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(2.dp))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        if (add) Text(localized(alochat.app.R.string.your_story), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        else alochat.core.ui.UserName(user, style = MaterialTheme.typography.labelSmall, small = true)
    }
}

/** Horizontal strip of stories shown above the feed. */
@Composable
fun StoriesRow(nav: Nav, refreshKey: Int = 0) {
    val app = LocalContext.current.xd
    val groups = remember { mutableStateListOf<StoryGroup>() }
    val me = currentMe()
    suspend fun load() { runCatching { app.api.get<List<StoryGroup>>("/stories") }.onSuccess { groups.clear(); groups.addAll(it) } }
    LaunchedEffect(refreshKey) { load() }
    LaunchedEffect(Unit) { app.realtime.events.collect { if (it.type in setOf("story.new", "story.delete", "ws.open")) load() } }
    val mine = groups.firstOrNull { it.author.id == me?.id }
    // people streaming right now go first, with a red ring
    val live = remember { mutableStateListOf<alochat.core.LiveStream>() }
    suspend fun loadLive() { runCatching { app.api.get<List<alochat.core.LiveStream>>("/streams") }.onSuccess { live.clear(); live.addAll(it) } }
    LaunchedEffect(refreshKey) { loadLive() }
    LaunchedEffect(Unit) { app.realtime.events.collect { if (it.type in setOf("stream.live", "stream.ended", "ws.open")) loadLive() } }
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            if (me != null) StoryRing(me.brief(), 56.dp, unseen = mine?.allSeen == false && false, add = mine == null) {
                if (mine != null) nav.stories(me.id) else nav.storyCamera()
            }
        }
        items(live, key = { "live-" + it.user.id }) { s ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(68.dp).clickable { nav.live(s.user.id) }) {
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    alochat.core.ui.LiveAvatar(s.user.avatar, 64.dp, live = true, onLive = { nav.live(s.user.id) })
                }
                Spacer(Modifier.height(8.dp))
                alochat.core.ui.UserName(s.user, style = MaterialTheme.typography.labelSmall, small = true)
            }
        }
        items(groups.filter { it.author.id != me?.id }, key = { it.author.id }) { g ->
            StoryRing(g.author, 56.dp, unseen = !g.allSeen) { nav.stories(g.author.id) }
        }
    }
}

@Composable
fun StoryViewerScreen(authorId: Long, nav: Nav) {
    KeepScreenOn()
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val groups = remember { mutableStateListOf<StoryGroup>() }
    var gi by remember { mutableIntStateOf(0) }
    var si by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var paused by remember { mutableStateOf(false) }
    var viewers by remember { mutableStateOf<List<StoryViewer>?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf("") }
    var typing by remember { mutableStateOf(false) }
    val likedIds = remember { androidx.compose.runtime.mutableStateMapOf<Long, Boolean>() }
    LaunchedEffect(authorId) {
        runCatching { app.api.get<List<StoryGroup>>("/stories") }.onSuccess { list ->
            groups.addAll(list)
            if (list.none { it.author.id == authorId }) {
                runCatching { app.api.get<List<Story>>("/users/$authorId/stories") }.onSuccess { s ->
                    if (s.isNotEmpty()) groups.add(0, StoryGroup(s.first().author, s))
                }
            }
            gi = groups.indexOfFirst { it.author.id == authorId }.coerceAtLeast(0)
            si = groups.getOrNull(gi)?.stories?.indexOfFirst { !it.seen }?.takeIf { it >= 0 } ?: 0
        }
        loaded = true
    }
    val group = groups.getOrNull(gi)
    val story = group?.stories?.getOrNull(si)
    val mine = story?.author?.id == currentMe()?.id

    fun next() {
        val g = groups.getOrNull(gi) ?: return
        if (si < g.stories.lastIndex) si++ else if (gi < groups.lastIndex) { gi++; si = 0 } else nav.back()
    }
    fun prev() {
        if (si > 0) si-- else if (gi > 0) { gi--; si = groups[gi].stories.lastIndex }
    }

    LaunchedEffect(story?.id) {
        story ?: return@LaunchedEffect
        progress = 0f
        if (!mine) launch { runCatching { app.api.post<Ok>("/stories/${story.id}/view") } }
    }
    val isVideo = story?.media?.firstOrNull()?.kind == "video"
    LaunchedEffect(story?.id, paused, viewers) {
        if (story == null || isVideo) return@LaunchedEffect
        while (progress < 1f) {
            if (!paused && !typing && viewers == null) progress += 0.01f
            delay(50)
        }
        next()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            !loaded -> LoadingBox()
            story == null -> { LaunchedEffect(Unit) { nav.back() } }
            else -> {
                val m = story.media.firstOrNull()
                Box(
                    Modifier.fillMaxSize().pointerInput(story.id) {
                        detectTapGestures(
                            onTap = { o -> if (o.x < size.width / 3) prev() else next() },
                            onLongPress = { paused = true },
                            onPress = { tryAwaitRelease(); paused = false },
                        )
                    }
                ) {
                    when {
                        m == null || m.expired -> MessageBox(Icons.Rounded.Close, "Story unavailable")
                        m.kind == "video" -> StoryVideo(m.url!!, paused || viewers != null, onProgress = { progress = it }, onEnd = ::next)
                        else -> AsyncImage(m.url, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                }
                Column(Modifier.statusBarsPadding().padding(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        group.stories.forEachIndexed { i, _ ->
                            LinearProgressIndicator(
                                progress = { if (i < si) 1f else if (i == si) progress else 0f },
                                modifier = Modifier.weight(1f).height(3.dp),
                                color = Color.White, trackColor = Color.White.copy(alpha = 0.3f),
                            )
                        }
                    }
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(story.author.avatar, 32.dp, onClick = { nav.profile(story.author.id) })
                        Spacer(Modifier.width(8.dp))
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            alochat.core.ui.UserName(story.author, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text("  ${relativeTime(story.createdAt)}", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        val saver = alochat.core.ui.LocalMediaSaver.current
                        if (m?.url != null && !m.expired && saver != null) IconButton(onClick = {
                            saver(alochat.core.ui.ViewerItem(m.url, m.kind == "video", story.author.handle))
                        }) { Icon(Icons.Rounded.Download, "Save", tint = Color.White) }
                        if (mine) {
                            IconButton(onClick = {
                                scope.act(snack) { app.api.delete<Ok>("/stories/${story.id}"); next() }
                            }) { Icon(Icons.Rounded.Delete, "Delete", tint = Color.White) }
                        } else {
                            IconButton(onClick = { paused = true; reporting = true }) { Icon(androidx.compose.material.icons.Icons.Rounded.Flag, "Report", tint = Color.White) }
                        }
                        IconButton(onClick = nav::back) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
                    }
                }
                if (!mine) {
                    val liked = likedIds[story.id] ?: story.liked
                    Row(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.OutlinedTextField(
                            reply, { if (it.length <= 1000) reply = it },
                            placeholder = { Text(localized(alochat.app.R.string.reply_2), color = Color.White.copy(alpha = 0.7f)) },
                            singleLine = true,
                            shape = RoundedCornerShape(28.dp),
                            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.6f),
                                cursorColor = Color.White,
                            ),
                            modifier = Modifier.weight(1f).onFocusChanged { typing = it.isFocused },
                        )
                        Spacer(Modifier.width(8.dp))
                        if (reply.isNotBlank()) {
                            IconButton(onClick = {
                                val text = reply.trim()
                                val s = story
                                scope.act(snack) {
                                    val conv: alochat.core.Conversation = app.api.post("/dm/with/${s.author.id}")
                                    val key = Dm.key(app, conv) ?: throw alochat.core.ApiException(0, "Messages can't be encrypted on this device")
                                    val body = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                        Dm.encode(key, DmPayload(t = text, s = ShareRef("story", s.id, s.author.id)))
                                    }
                                    app.api.post<alochat.core.Message>("/dm/${conv.id}/messages", json("body" to body, "media_ids" to emptyList<String>()))
                                    reply = ""
                                    snack.showSnackbar(localized(alochat.app.R.string.reply_sent))
                                }
                            }) { Icon(Icons.AutoMirrored.Rounded.Send, "Send", tint = Color.White) }
                        } else {
                            IconButton(onClick = {
                                val s = story
                                likedIds[s.id] = !liked
                                scope.act(snack) {
                                    try {
                                        if (liked) app.api.delete<kotlinx.serialization.json.JsonObject>("/stories/${s.id}/like")
                                        else app.api.post<kotlinx.serialization.json.JsonObject>("/stories/${s.id}/like")
                                    } catch (e: Exception) { likedIds[s.id] = liked; throw e }
                                }
                            }) {
                                Icon(
                                    if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Like",
                                    tint = if (liked) Color(0xFFFF4D6D) else Color.White, modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                }
                if (mine) {
                    Surface(
                        onClick = { scope.act(snack) { viewers = app.api.get("/stories/${story.id}/viewers") } },
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp),
                    ) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Visibility, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("${story.viewCount}", color = Color.White)
                        }
                    }
                }
            }
        }
    }
    if (reporting && story != null) {
        ReportDialog(onReport = { r ->
            scope.act(snack) {
                app.api.post<Ok>("/reports", json("target_type" to "story", "target_id" to story.id, "reason" to r))
                snack.showSnackbar(localized(alochat.app.R.string.reported))
            }
        }, onDismiss = { reporting = false; paused = false })
    }
    // A story removed by moderation disappears right away.
    LaunchedEffect(Unit) {
        app.realtime.events.collect { ev ->
            if (ev.type == "story.delete") {
                val id = ev.long("story_id")
                val gIdx = groups.indexOfFirst { g -> g.stories.any { it.id == id } }
                if (gIdx >= 0) {
                    val rest = groups[gIdx].stories.filter { it.id != id }
                    if (gIdx == gi && groups[gIdx].stories.getOrNull(si)?.id == id) progress = 0f
                    if (rest.isEmpty()) groups.removeAt(gIdx) else groups[gIdx] = groups[gIdx].copy(stories = rest)
                    if (gi > groups.lastIndex) gi = groups.lastIndex.coerceAtLeast(0)
                    si = si.coerceAtMost((groups.getOrNull(gi)?.stories?.lastIndex ?: 0).coerceAtLeast(0))
                }
            }
        }
    }
    viewers?.let { list ->
        ModalBottomSheet(onDismissRequest = { viewers = null }) {
            Text("Viewed by ${list.size}" + list.count { it.liked }.let { if (it > 0) " · ♥ $it" else "" },
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            LazyColumn(Modifier.fillMaxHeight(0.6f)) {
                items(list.sortedByDescending { it.liked }, key = { it.id }) { v ->
                    androidx.compose.material3.ListItem(
                        leadingContent = { Avatar(v.avatar, 40.dp) },
                        headlineContent = { alochat.core.ui.UserName(v.brief()) },
                        supportingContent = { Text("@${v.handle}") },
                        trailingContent = { if (v.liked) Icon(Icons.Rounded.Favorite, "Liked", tint = Color(0xFFFF4D6D)) },
                        modifier = Modifier.clickable { viewers = null; nav.profile(v.id) },
                    )
                }
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION") ctx
}

@Composable
private fun StoryVideo(url: String, paused: Boolean, onProgress: (Float) -> Unit, onEnd: () -> Unit) {
    val ctx = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(ctx).build().apply {
            setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
            setMediaItem(ExoItem.fromUri(url)); prepare()
        }
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) onEnd() }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    alochat.core.ui.PauseInBackground(player) { !paused }
    player.playWhenReady = !paused
    LaunchedEffect(player) {
        while (true) {
            if (player.duration > 0) onProgress((player.currentPosition.toFloat() / player.duration).coerceIn(0f, 1f))
            delay(100)
        }
    }
    AndroidView(
        factory = { PlayerView(it).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT; this.player = player } },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Uploads a photo or an exported video as a story. */
suspend fun postStory(app: AloApp, file: File, mime: String) {
    val m: alochat.core.MediaItem = app.api.upload("/media", file, mime, mapOf("clip" to "true"))
    app.api.post<Story>("/stories", json("media_id" to m.id))
}

// ---------------- tags ----------------

@Composable
fun TagScreen(tag: String, nav: Nav) {
    val app = LocalContext.current.xd
    var page by remember { mutableStateOf<TagPage?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(tag) { runCatching { page = app.api.get("/tags/${android.net.Uri.encode(tag)}") } }
    Scaffold(topBar = {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
            BackTopBar("#$tag", nav::back, subtitle = page?.let { "${it.count} posts" })
            PrimaryTabRow(tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text(localized(alochat.app.R.string.posts)) })
                Tab(tab == 1, { tab = 1 }, text = { Text(localized(alochat.app.R.string.videos)) })
            }
        }
    }) { pad ->
        val p = page
        when {
            p == null -> LoadingBox(Modifier.padding(pad))
            tab == 0 && p.posts.isEmpty() || tab == 1 && p.clips.isEmpty() -> MessageBox(Icons.Rounded.Tag, "Nothing here yet", Modifier.padding(pad).fillMaxSize())
            tab == 0 -> LazyColumn(Modifier.fillMaxSize().swipeTabs(tab, 2) { tab = it }, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 96.dp)) {
                items(p.posts, key = { it.id }) { post ->
                    LivePostCard(post, nav)
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize().swipeTabs(tab, 2) { tab = it }, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 96.dp)) {
                items(p.clips.chunked(3)) { row ->
                    Row(Modifier.padding(horizontal = 2.dp, vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { c ->
                            Box(Modifier.weight(1f).height(180.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { nav.clip(c.id) }) {
                                c.media.firstOrNull { !it.expired }?.url?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

// ---------------- blocks ----------------

@Composable
fun BlockedAccountsScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val items = remember { mutableStateListOf<UserBrief>() }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { app.api.get<List<UserBrief>>("/me/blocks") }.onSuccess { items.addAll(it) }
        loaded = true
    }
    Scaffold(topBar = { BackTopBar("Blocked accounts", nav::back) }) { pad ->
        when {
            !loaded -> LoadingBox(Modifier.padding(pad))
            items.isEmpty() -> MessageBox(Icons.Rounded.PersonOff, "You haven't blocked anyone", Modifier.padding(pad).fillMaxSize())
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
                items(items, key = { it.id }) { u ->
                    UserRow(u, trailing = {
                        alochat.core.ui.TextAction("Unblock", { scope.act(snack) { app.api.delete<Ok>("/users/${u.id}/block"); items.remove(u) } })
                    }) { nav.profile(u.id) }
                }
            }
        }
    }
}

// ---------------- voice messages ----------------

/** Records an AAC voice note and samples its loudness for a waveform. */
class VoiceRecorder(private val ctx: android.content.Context) {
    private var rec: MediaRecorder? = null
    var file: File? = null; private set
    val levels = mutableStateListOf<Int>()
    var startedAt = 0L; private set

    fun start() {
        val f = File(ctx.cacheDir, "voice_${System.nanoTime()}.m4a")
        rec = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(64_000)
            setAudioSamplingRate(44_100)
            setAudioChannels(1)
            setOutputFile(f.absolutePath)
            prepare()
            start()
        }
        file = f
        levels.clear()
        startedAt = System.currentTimeMillis()
    }

    fun sample() {
        val amp = runCatching { rec?.maxAmplitude ?: 0 }.getOrDefault(0)
        levels.add((amp / 1024).coerceIn(0, 31))
    }

    /** Stops and returns (file, durationMs), or null if too short. */
    fun stop(): Pair<File, Long>? {
        val dur = System.currentTimeMillis() - startedAt
        val ok = runCatching { rec?.stop() }.isSuccess
        runCatching { rec?.release() }
        rec = null
        val f = file ?: return null
        return if (ok && dur > 700) f to dur else { f.delete(); null }
    }

    fun cancel() {
        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        rec = null
        file?.delete()
    }

    /** Downsamples the recorded levels to [n] bars. */
    fun wave(n: Int = 48): List<Int> {
        if (levels.isEmpty()) return List(n) { 2 }
        return List(n) { i -> levels[(i * levels.size / n).coerceAtMost(levels.lastIndex)] }
    }
}

@Composable
fun VoiceBubble(file: File?, durationMs: Long, wave: List<Int>, tint: Color) {
    val ctx = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableFloatStateOf(0f) }
    var speed by remember { mutableFloatStateOf(1f) }
    val player = remember(file) { file?.let { f -> ExoPlayer.Builder(ctx).build().apply { setMediaItem(ExoItem.fromUri(android.net.Uri.fromFile(f))); prepare() } } }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) { player?.pause(); player?.seekTo(0); pos = 0f } }
        }
        player?.addListener(l)
        onDispose { player?.removeListener(l); player?.release() }
    }
    LaunchedEffect(playing) {
        while (playing && player != null) {
            if (player.duration > 0) pos = player.currentPosition.toFloat() / player.duration
            delay(80)
        }
    }
    Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { player?.let { if (it.isPlaying) it.pause() else it.play() } }, enabled = player != null) {
            if (player == null) LoadingIndicator(Modifier.size(24.dp))
            else Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = tint)
        }
        Row(Modifier.height(32.dp).width(150.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            wave.forEachIndexed { i, lv ->
                val done = i.toFloat() / wave.size <= pos
                Box(Modifier.weight(1f).height((4 + lv).dp).background(tint.copy(alpha = if (done) 1f else 0.4f), RoundedCornerShape(2.dp)))
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(fmtMs(if (playing) (pos * durationMs).toLong() else durationMs), style = MaterialTheme.typography.labelSmall, color = tint)
            Text(
                "${if (speed % 1f == 0f) speed.toInt() else speed}x",
                style = MaterialTheme.typography.labelSmall, color = tint,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                    speed = when (speed) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }
                    player?.setPlaybackSpeed(speed)
                }.padding(horizontal = 4.dp),
            )
        }
    }
}

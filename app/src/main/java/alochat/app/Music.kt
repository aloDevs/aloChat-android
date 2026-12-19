package alochat.app

import alochat.core.ui.swipeTabs
import alochat.core.ui.LocalSnack
import alochat.core.ui.act

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import alochat.core.Ok
import alochat.core.Playlist
import alochat.core.Sound
import alochat.core.json
import alochat.core.ui.LoadingBox
import alochat.core.ui.MessageBox
import androidx.media3.common.MediaItem as ExoItem

// ---------------- background playback ----------------

/** The only thing allowed to keep playing in the background: music. */
class MusicService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java)
                .putExtra("nav", "music")
                .putExtra(MainActivity.EXTRA_INTERNAL_NAV_TOKEN, (application as AloApp).internalNavigationToken),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player).setSessionActivity(open).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}

/** App-side handle to the music session. */
class Music(private val context: Context) {
    data class State(
        val current: Sound? = null,
        val playing: Boolean = false,
        val shuffle: Boolean = false,
        val repeat: Int = Player.REPEAT_MODE_OFF,
        val hasNext: Boolean = false,
        val hasPrev: Boolean = false,
        /** Everything loaded into the player, in order, and the playing index in it. */
        val queue: List<Sound> = emptyList(),
        val index: Int = -1,
    )

    val state = MutableStateFlow(State())
    private var controller: MediaController? = null
    private var queue: List<Sound> = emptyList()
    private val pending = mutableListOf<(MediaController) -> Unit>()

    private fun withController(block: (MediaController) -> Unit) {
        controller?.let { block(it); return }
        pending += block
        if (pending.size > 1) return
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            val c = future.get()
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = sync()
            })
            pending.toList().forEach { it(c) }
            pending.clear()
            sync()
        }, MoreExecutors.directExecutor())
    }

    private fun sync() {
        val c = controller ?: return
        val id = c.currentMediaItem?.mediaId?.toLongOrNull()
        state.value = State(
            current = queue.firstOrNull { it.id == id },
            playing = c.isPlaying,
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
            hasNext = c.hasNextMediaItem(),
            hasPrev = c.hasPreviousMediaItem() || c.currentPosition > 3000,
            queue = queue,
            index = c.currentMediaItemIndex,
        )
    }

    /** Adds tracks to the end of the queue (e.g. chat audio decrypted after playback started). */
    fun append(list: List<Sound>) {
        val fresh = list.filter { s -> queue.none { it.id == s.id } }
        if (fresh.isEmpty()) return
        queue = queue + fresh
        withController { c -> c.addMediaItems(fresh.map { it.toItem() }); sync() }
    }

    /** Plays the queue item at [i]. */
    fun jump(i: Int) = withController { if (i in 0 until it.mediaItemCount) { it.seekToDefaultPosition(i); it.play() } }

    fun play(list: List<Sound>, index: Int, shuffle: Boolean = false) {
        queue = list
        withController { c ->
            c.setMediaItems(list.map { it.toItem() }, index.coerceIn(0, list.lastIndex), 0)
            c.shuffleModeEnabled = shuffle
            c.prepare()
            c.play()
        }
    }

    fun toggle() = withController { if (it.isPlaying) it.pause() else it.play() }
    fun next() = withController { it.seekToNextMediaItem() }
    fun prev() = withController { it.seekToPrevious() }
    fun seek(ms: Long) = withController { it.seekTo(ms) }
    fun setShuffle(v: Boolean) = withController { it.shuffleModeEnabled = v }
    fun cycleRepeat() = withController {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
    fun stop() = withController {
        it.stop()
        it.clearMediaItems()
        queue = emptyList()
        state.value = State()
    }
    fun position(): Pair<Long, Long> = controller?.let { it.currentPosition to it.duration.coerceAtLeast(0) } ?: (0L to 0L)

    private fun Sound.toItem() = ExoItem.Builder()
        .setMediaId(id.toString())
        .setUri(url)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist.ifBlank { null }).build())
        .build()
}

fun fmtMs(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

// ---------------- UI ----------------

@Composable
fun SoundRow(s: Sound, playing: Boolean, onClick: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    ListItem(
        leadingContent = {
            Surface(shape = MaterialShapes.Cookie6Sided.toShape(), color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MusicNote, null, tint = if (playing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        },
        headlineContent = { Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (playing) FontWeight.SemiBold else null) },
        supportingContent = {
            val sub = listOf(s.artist, if (s.durationMs > 0) fmtMs(s.durationMs) else "").filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = trailing,
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
fun MusicScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val music by app.music.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var q by rememberSaveable { mutableStateOf("") }
    val sounds = remember { mutableStateListOf<Sound>() }
    val playlists = remember { mutableStateListOf<Playlist>() }
    var loaded by remember { mutableStateOf(false) }
    var addTo by remember { mutableStateOf<Sound?>(null) }
    var creating by remember { mutableStateOf(false) }
    var openPlaylist by remember { mutableStateOf<Long?>(null) }

    suspend fun loadPlaylists() { runCatching { app.api.get<List<Playlist>>("/me/playlists") }.onSuccess { playlists.clear(); playlists.addAll(it) } }
    LaunchedEffect(q) {
        delay(250)
        runCatching { app.api.get<List<Sound>>("/sounds?q=${android.net.Uri.encode(q)}") }.onSuccess { sounds.clear(); sounds.addAll(it) }
        loaded = true
    }
    LaunchedEffect(Unit) { loadPlaylists() }

    val open = playlists.firstOrNull { it.id == openPlaylist }
    if (open != null) {
        androidx.activity.compose.BackHandler { openPlaylist = null }
        Scaffold(topBar = { BackTopBar(open.name, { openPlaylist = null }, subtitle = "${open.sounds.size} tracks") }) { pad ->
            LazyColumn(Modifier.fillMaxSize().swipeTabs(tab, 2) { tab = it }, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 160.dp)) {
                item {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { app.music.play(open.sounds, 0) }, enabled = open.sounds.isNotEmpty(), shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(localized(alochat.app.R.string.play))
                        }
                        FilledTonalButton(onClick = { app.music.play(open.sounds, (open.sounds.indices).random(), shuffle = true) }, enabled = open.sounds.isNotEmpty(), shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text(localized(alochat.app.R.string.shuffle))
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = {
                            scope.act(snack) { app.api.delete<Ok>("/me/playlists/${open.id}"); openPlaylist = null; loadPlaylists() }
                        }) { Icon(Icons.Rounded.Delete, "Delete playlist") }
                    }
                }
                itemsIndexed(open.sounds, key = { _, s -> s.id }) { i, s ->
                    SoundRow(s, music.current?.id == s.id, onClick = { app.music.play(open.sounds, i) }) {
                        IconButton(onClick = {
                            scope.act(snack) {
                                val upd: Playlist = app.api.delete("/me/playlists/${open.id}/items/${s.id}")
                                val idx = playlists.indexOfFirst { it.id == upd.id }
                                if (idx >= 0) playlists[idx] = upd
                            }
                        }) { Icon(Icons.Rounded.Delete, "Remove") }
                    }
                }
            }
        }
        return
    }

    Scaffold(
        topBar = {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                BackTopBar("Music", nav::back)
                PrimaryTabRow(tab) {
                    Tab(tab == 0, { tab = 0 }, text = { Text(localized(alochat.app.R.string.library)) })
                    Tab(tab == 1, { tab = 1 }, text = { Text(localized(alochat.app.R.string.playlists)) })
                }
            }
        },
        floatingActionButton = {
            if (tab == 1) ExtendedFloatingActionButton(onClick = { creating = true }, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text(localized(alochat.app.R.string.new_playlist)) })
        },
    ) { pad ->
        if (tab == 0) {
            LazyColumn(Modifier.fillMaxSize().swipeTabs(tab, 2) { tab = it }, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 160.dp)) {
                item {
                    TextField(
                        q, { q = it },
                        placeholder = { Text(localized(alochat.app.R.string.search_music)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
                if (!loaded) item { LoadingBox(Modifier.fillMaxWidth().height(200.dp)) }
                else if (sounds.isEmpty()) item { MessageBox(Icons.Rounded.MusicNote, "No music yet", Modifier.fillMaxWidth().padding(top = 32.dp)) }
                itemsIndexed(sounds, key = { _, s -> s.id }) { i, s ->
                    SoundRow(s, music.current?.id == s.id, onClick = { app.music.play(sounds.toList(), i) }) {
                        IconButton(onClick = { addTo = s }) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist") }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().swipeTabs(tab, 2) { tab = it }, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 160.dp)) {
                if (playlists.isEmpty()) item { MessageBox(Icons.Rounded.MusicNote, "No playlists yet", Modifier.fillMaxWidth().padding(top = 32.dp)) }
                itemsIndexed(playlists, key = { _, p -> p.id }) { _, p ->
                    ListItem(
                        leadingContent = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                        headlineContent = { Text(p.name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        supportingContent = { Text("${p.sounds.size} tracks") },
                        modifier = Modifier.clickable { openPlaylist = p.id },
                    )
                }
            }
        }
    }
    if (creating) {
        TextInputDialog(localized(alochat.app.R.string.new_playlist), label = localized(alochat.app.R.string.name), maxLength = 60, singleLine = true, confirm = localized(alochat.app.R.string.create), onConfirm = { name ->
            scope.act(snack) { app.api.post<Playlist>("/me/playlists", json("name" to name)); loadPlaylists() }
        }, onDismiss = { creating = false })
    }
    addTo?.let { s ->
        AlertDialog(
            onDismissRequest = { addTo = null },
            title = { Text(localized(alochat.app.R.string.add_to_playlist)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(playlists, key = { _, p -> p.id }) { _, p ->
                        val has = p.sounds.any { it.id == s.id }
                        ListItem(
                            headlineContent = { Text(p.name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                            trailingContent = { if (has) Icon(Icons.Rounded.Check, null) },
                            modifier = Modifier.clickable(enabled = !has) {
                                addTo = null
                                scope.act(snack) { app.api.post<Playlist>("/me/playlists/${p.id}/items", json("sound_id" to s.id)); loadPlaylists(); snack.showSnackbar("Added to ${p.name}") }
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { addTo = null; creating = true }) { Text(localized(alochat.app.R.string.new_playlist)) } },
            dismissButton = { TextButton(onClick = { addTo = null }) { Text(localized(alochat.app.R.string.close)) } },
        )
    }
}

/** Compact player shown above the bottom bar while music is loaded. */
@Composable
fun MiniPlayer(modifier: Modifier = Modifier) {
    val app = LocalContext.current.xd
    val s by app.music.state.collectAsState()
    val cur = s.current ?: return
    var full by remember { mutableStateOf(false) }
    Surface(
        onClick = { full = true },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(cur.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                if (cur.artist.isNotBlank()) Text(cur.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = app.music::toggle) { Icon(if (s.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (s.playing) "Pause" else "Play") }
            if (s.playing) {
                IconButton(onClick = app.music::next, enabled = s.hasNext) { Icon(Icons.Rounded.SkipNext, "Next") }
            } else {
                IconButton(onClick = app.music::stop) { Icon(Icons.Rounded.Close, "Close player") }
            }
        }
    }
    if (full) FullPlayer { full = false }
}

@Composable
private fun FullPlayer(onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val s by app.music.state.collectAsState()
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            val (p, d) = app.music.position(); pos = p; dur = d
            delay(300)
        }
    }
    val cur = s.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(220.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
            }
            Spacer(Modifier.height(24.dp))
            Text(cur?.title ?: "", style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(cur?.artist ?: "", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Slider(
                value = dragging ?: (if (dur > 0) pos.toFloat() / dur else 0f),
                onValueChange = { dragging = it },
                onValueChangeFinished = { dragging?.let { app.music.seek((it * dur).toLong()) }; dragging = null },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(fmtMs(pos), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(fmtMs(dur), style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconToggleButton(s.shuffle, { app.music.setShuffle(it) }) {
                    Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (s.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = app.music::prev) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(32.dp)) }
                FilledIconButton(onClick = app.music::toggle, modifier = Modifier.size(72.dp)) {
                    Icon(if (s.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(40.dp))
                }
                IconButton(onClick = app.music::next, enabled = s.hasNext) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(32.dp)) }
                IconButton(onClick = app.music::cycleRepeat) {
                    Icon(
                        if (s.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Repeat",
                        tint = if (s.repeat != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        // queue: tap a track to play it
        if (s.queue.size > 1) {
            Text(
                "Queue · ${s.queue.size}", style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            val qState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (s.index - 1).coerceAtLeast(0))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp), state = qState, contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(s.queue, key = { _, t -> t.id }) { i, t ->
                    SoundRow(t, i == s.index, onClick = { app.music.jump(i) })
                }
            }
        } else Spacer(Modifier.height(16.dp))
    }
}

/** Sound selection for videos: pick a track and where it starts. */
@Composable
fun SoundPicker(initial: Pair<Sound, Long>?, onPick: (Sound, Long) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val sounds = remember { mutableStateListOf<Sound>() }
    var q by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(initial?.first) }
    var offset by remember { mutableFloatStateOf((initial?.second ?: 0L).toFloat()) }
    val preview = remember { ExoPlayer.Builder(ctx).build() }
    DisposableEffect(Unit) { onDispose { preview.release() } }
    LaunchedEffect(q) {
        delay(250)
        runCatching { app.api.get<List<Sound>>("/sounds?q=${android.net.Uri.encode(q)}") }.onSuccess { sounds.clear(); sounds.addAll(it) }
    }
    LaunchedEffect(chosen?.id) {
        val s = chosen ?: return@LaunchedEffect
        app.music.state.value.takeIf { it.playing }?.let { app.music.toggle() }
        preview.setMediaItem(ExoItem.fromUri(s.url)); preview.prepare(); preview.seekTo(offset.toLong()); preview.play()
    }
    ModalBottomSheet(onDismissRequest = { preview.stop(); onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().heightIn(max = 600.dp)) {
            Text(localized(alochat.app.R.string.add_sound), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            val c = chosen
            if (c != null) {
                Column(Modifier.padding(horizontal = 24.dp)) {
                    Text("${c.title}${if (c.artist.isNotBlank()) " · ${c.artist}" else ""}", style = MaterialTheme.typography.titleSmall)
                    Text("Starts at ${fmtMs(offset.toLong())}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = offset,
                        onValueChange = { offset = it },
                        onValueChangeFinished = { preview.seekTo(offset.toLong()); preview.play() },
                        valueRange = 0f..(c.durationMs - 1000).coerceAtLeast(1).toFloat(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { preview.stop(); onPick(c, offset.toLong()); onDismiss() }, shapes = ButtonDefaults.shapes()) { Text(localized(alochat.app.R.string.use_sound)) }
                        if (initial != null) TextButton(onClick = { preview.stop(); onClear(); onDismiss() }) { Text(localized(alochat.app.R.string.remove_sound)) }
                    }
                }
            }
            TextField(
                q, { q = it },
                placeholder = { Text(localized(alochat.app.R.string.search_music)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            LazyColumn(Modifier.weight(1f, fill = false)) {
                itemsIndexed(sounds, key = { _, s -> s.id }) { _, s ->
                    SoundRow(s, chosen?.id == s.id, onClick = { chosen = s; offset = 0f })
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

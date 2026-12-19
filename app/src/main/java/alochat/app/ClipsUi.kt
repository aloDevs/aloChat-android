@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package alochat.app

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import alochat.core.ui.LocalSnack
import alochat.core.ui.act

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem as ExoItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import alochat.core.ApiException
import alochat.core.Clip
import alochat.core.Comment
import alochat.core.Config
import alochat.core.LikeState
import alochat.core.Ok
import alochat.core.compactCount
import alochat.core.json
import alochat.core.relativeTime
import alochat.core.type
import alochat.core.ui.LoadingBox
import alochat.core.ui.MEDIA_EXPIRED_TEXT
import alochat.core.ui.MEDIA_EXPIRED_TITLE
import alochat.core.ui.MessageBox

/** Hands a grid's list to the full-screen player (same order, pinned first). */
object ClipQueue {
    var items: List<Clip> = emptyList()
}

class ClipsVm(private val app: AloApp, private val path: String, initial: List<Clip>? = null) : ViewModel() {
    val items = mutableStateListOf<Clip>()
    var loaded by mutableStateOf(false); private set
    var refreshing by mutableStateOf(false); private set
    var end by mutableStateOf(false); private set
    var resetTick by androidx.compose.runtime.mutableIntStateOf(0); private set
    private var job: Job? = null

    init {
        if (initial.isNullOrEmpty()) refresh() else { items.addAll(initial); loaded = true }
        viewModelScope.launch { app.realtime.events.collect { handle(it) } }
    }

    fun refresh(pull: Boolean = false) {
        job?.cancel()
        refreshing = pull
        job = viewModelScope.launch {
            runCatching { app.api.get<List<Clip>>(path) }.onSuccess {
                items.clear(); items.addAll(it); end = it.isEmpty(); fresh = 0
                if (pull) resetTick++
            }
            loaded = true
            refreshing = false
        }
    }

    fun more() {
        if (end || job?.isActive == true || items.isEmpty()) return
        job = viewModelScope.launch {
            runCatching { app.api.get<List<Clip>>(cursor(path, items.last().id)) }.onSuccess {
                items.addAll(it.filter { c -> items.none { x -> x.id == c.id } }); end = it.isEmpty()
            }
        }
    }

    private inline fun patch(id: Long, f: (Clip) -> Clip) {
        val i = items.indexOfFirst { it.id == id }
        if (i >= 0) items[i] = f(items[i])
    }

    var fresh by androidx.compose.runtime.mutableIntStateOf(0); private set

    private fun handle(ev: JsonObject) {
        when (ev.type) {
            "clip.new" -> {
                val c = alochat.core.JsonX.decodeFromJsonElement(Clip.serializer(), ev["clip"]!!)
                if (items.none { it.id == c.id }) fresh++
            }
            "ws.open" -> if (loaded) refresh()
            "clip.likes" -> patch(ev.long("clip_id")) { it.copy(likeCount = ev.int("like_count")) }
            "clip.shares" -> patch(ev.long("clip_id")) { it.copy(shareCount = ev.int("share_count")) }
            "clip.update" -> patch(ev.long("clip_id")) { it.copy(caption = ev.str("caption") ?: it.caption) }
            "clip.delete" -> items.removeAll { it.id == ev.long("clip_id") }
            "comment.new", "comment.delete" -> ev["clip_id"]?.let { if (it.toString() != "null") patch(ev.long("clip_id")) { c -> c.copy(commentCount = ev.int("comment_count")) } }
            "user.banned", "user.gone" -> items.removeAll { it.author.id == ev.long("user_id") }
        }
    }

    fun toggleLike(c: Clip) {
        val liked = !c.liked
        patch(c.id) { it.copy(liked = liked, likeCount = it.likeCount + if (liked) 1 else -1) }
        viewModelScope.launch {
            runCatching {
                if (liked) app.api.post<LikeState>("/clips/${c.id}/like") else app.api.delete<LikeState>("/clips/${c.id}/like")
            }.onSuccess { s -> patch(c.id) { it.copy(liked = s.liked, likeCount = s.likeCount) } }
                .onFailure { patch(c.id) { c } }
        }
    }

    fun remove(id: Long) = items.removeAll { it.id == id }
}

/** "Videos" tab: For you / Following, vertical swipe. */
@Composable
fun ClipsTab(nav: Nav, active: Boolean, topTick: Int = 0) {
    val app = LocalContext.current.xd
    var feed by rememberSaveable { mutableStateOf("foryou") }
    val forYou: ClipsVm = viewModel(key = "clips-foryou") { ClipsVm(app, "/clips?feed=foryou") }
    val following: ClipsVm = viewModel(key = "clips-following") { ClipsVm(app, "/clips?feed=following") }
    val vm = if (feed == "foryou") forYou else following
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (feed == "live") LiveFeed(nav, active, topTick)
        else alochat.core.ui.RefreshBox(vm.refreshing, { vm.refresh(pull = true) }, indicatorTop = 56.dp) {
            when {
                !vm.loaded -> LoadingBox()
                vm.items.isEmpty() -> alochat.core.ui.ScrollFill {
                    MessageBox(Icons.Rounded.VideoLibrary, if (feed == "foryou") "No videos yet" else "Nothing from people you follow yet")
                }
                else -> ClipsPager(vm, nav, active, Modifier.fillMaxSize(), topTick)
            }
        }
        if (feed != "live" && vm.fresh > 0) {
            androidx.compose.material3.FilledTonalButton(
                onClick = { vm.refresh(pull = true) },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp),
            ) { Text(localized(alochat.app.R.string.new_videos)) }
        }
        if (feed != "live") IconButton(onClick = { vm.refresh(pull = true) }, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) {
            Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White)
        }
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("foryou" to "For you", "following" to "Following", "live" to "Live").forEach { (k, l) ->
                FilterChip(
                    selected = feed == k,
                    onClick = { feed = k },
                    label = { Text(l) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.Black.copy(alpha = 0.35f),
                        labelColor = Color.White,
                    ),
                )
            }
        }
    }
}

@Composable
fun KeepScreenOn() {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
fun ClipsPager(vm: ClipsVm, nav: Nav, active: Boolean, modifier: Modifier = Modifier, topTick: Int = 0) {
    if (active) KeepScreenOn()
    val pager = rememberPagerState { vm.items.size }
    // after a refresh, jump back to the newest video
    LaunchedEffect(vm.items.firstOrNull()?.id) { if (pager.currentPage <= 1) pager.scrollToPage(0) }
    // After a manual refresh or "New videos" the feed starts from the first video again.
    LaunchedEffect(vm.resetTick) { if (vm.resetTick > 0) pager.scrollToPage(0) }
    // tapping "Videos" again: back to the first video
    LaunchedEffect(topTick) { if (topTick > 0) pager.animateScrollToPage(0) }
    LaunchedEffect(pager.currentPage, vm.items.size) { if (pager.currentPage >= vm.items.size - 3) vm.more() }
    VerticalPager(pager, modifier, key = { vm.items.getOrNull(it)?.id ?: it }, beyondViewportPageCount = 1) { page ->
        val c = vm.items.getOrNull(page) ?: return@VerticalPager
        ClipPage(c, active && pager.currentPage == page, nav, onLike = { vm.toggleLike(c) }, onDeleted = { vm.remove(c.id) })
    }
}

@Composable
fun ClipPage(c: Clip, playing: Boolean, nav: Nav, onLike: () -> Unit, onDeleted: () -> Unit) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var comments by remember { mutableStateOf(false) }
    var share by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val mine = c.author.id == currentMe()?.id
    var paused by remember(c.id) { mutableStateOf(false) }
    LaunchedEffect(playing, c.id) { if (playing) ViewTracker.clip(c.id) }
    var heart by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(playing) { if (!playing) paused = false }

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(c.id, c.liked) {
            detectTapGestures(
                onDoubleTap = { if (!c.liked) onLike(); heart++ },
                onTap = { paused = !paused },
            )
        }
    ) {
        val media = c.media
        when {
            media.isEmpty() || media.all { it.expired } -> Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(MEDIA_EXPIRED_TITLE, color = Color.White, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(MEDIA_EXPIRED_TEXT, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            }
            c.kind == "video" -> ClipVideo(media[0].url!!, active = playing, paused = paused)
            else -> {
                val photos = rememberPagerState { media.size }
                HorizontalPager(photos, Modifier.fillMaxSize()) { i ->
                    AsyncImage(media[i].url, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
                if (media.size > 1) {
                    Row(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        repeat(media.size) { i ->
                            Box(
                                Modifier.size(if (photos.currentPage == i) 8.dp else 6.dp)
                                    .background(Color.White.copy(alpha = if (photos.currentPage == i) 1f else 0.5f), CircleShape)
                            )
                        }
                    }
                }
            }
        }
        if (heart > 0) BigHeart(heart, Modifier.align(Alignment.Center))
        // bottom gradient for legibility
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(220.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
        )
        // right rail
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            alochat.core.ui.LiveAvatar(c.author.avatar, 48.dp, c.author.live, onLive = { nav.live(c.author.id) }, onClick = { nav.profile(c.author.id) })
            RailButton(Icons.Rounded.Favorite, c.likeCount, if (c.liked) MaterialTheme.colorScheme.tertiary else Color.White, onLike)
            RailButton(Icons.Rounded.ChatBubble, c.commentCount, Color.White) { comments = true }
            RailButton(Icons.Rounded.Share, c.shareCount, Color.White) { share = true }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Visibility, "Views", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
                Text(compactCount(c.viewCount), color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, "More", tint = Color.White) }
                DropdownMenu(menu, { menu = false }) {
                    // order: save/copy → pin/private → report → delete
                    c.media.firstOrNull { !it.expired }?.let { m0 ->
                        MenuItem("Save", Icons.Rounded.Download) {
                            menu = false
                            scope.act(snack) {
                                if (c.kind == "video") SaveMedia.save(app, ctx, m0.url, "video", c.author.handle)
                                else c.media.filter { !it.expired }.forEach { SaveMedia.save(app, ctx, it.url, it.kind, c.author.handle) }
                                snack.showSnackbar(localized(alochat.app.R.string.saved_to_gallery))
                            }
                        }
                    }
                    MenuItem("Copy link", Icons.Rounded.Link) { menu = false; ctx.copyText(Config.clipLink(c.id), "Link copied") }
                    if (mine) MenuItem(if (c.pinned) "Unpin from profile" else "Pin to profile", Icons.Rounded.PushPin) {
                        menu = false
                        scope.act(snack) {
                            if (c.pinned) app.api.delete<JsonObject>("/clips/${c.id}/pin") else app.api.post<JsonObject>("/clips/${c.id}/pin")
                            snack.showSnackbar(if (c.pinned) "Unpinned" else "Pinned to profile")
                        }
                    }
                    if (mine) MenuItem("Make private", Icons.Rounded.VisibilityOff) {
                        menu = false
                        scope.act(snack) { app.api.post<JsonObject>("/clips/${c.id}/archive"); onDeleted(); snack.showSnackbar(localized(alochat.app.R.string.moved_to_private)) }
                    }
                    if (mine) MenuItem("Delete", Icons.Rounded.Delete) { menu = false; confirmDelete = true }
                    else MenuItem("Report", Icons.Rounded.Flag) { menu = false; reporting = true }
                }
            }
        }
        // author + caption
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth(0.78f).padding(start = 16.dp, bottom = 40.dp)
        ) {
            alochat.core.ui.UserName(c.author, style = MaterialTheme.typography.bodyLarge, color = Color.White, modifier = Modifier.clickable { nav.profile(c.author.id) })
            // own line so the date and region are never cut off; tap shows the full date
            Text(
                "@${c.author.handle} · " + (if (expanded) alochat.core.fullDate(c.createdAt) else relativeTime(c.createdAt)) +
                    (if (c.editedAt != null) " · edited" else "") + (alochat.core.regionLabel(c.region)?.let { " · $it" } ?: ""),
                color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall,
                maxLines = if (expanded) 2 else 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(remember { MutableInteractionSource() }, null) { expanded = !expanded },
            )
            if (c.blocked) { Spacer(Modifier.height(6.dp)); BlockedLabel() }
            c.sound?.let { s ->
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${s.title}${if (s.artist.isNotBlank()) " · ${s.artist}" else ""}", color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
            if (c.caption.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    alochat.core.ui.linkify(c.caption),
                    color = Color.White,
                    maxLines = if (expanded) 12 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(remember { MutableInteractionSource() }, null) { expanded = !expanded },
                )
            }
        }
    }
    if (comments) ClipComments(c.id, c.author.id, nav) { comments = false }
    if (share) ShareSheet(ShareRef("clip", c.id), onDismiss = { share = false })
    if (confirmDelete) {
        ConfirmDialog("Delete?", null, "Delete", {
            scope.act(snack) { app.api.delete<Ok>("/clips/${c.id}"); onDeleted() }
        }, { confirmDelete = false })
    }
    if (reporting) {
        ReportDialog({ r ->
            scope.act(snack) {
                app.api.post<Ok>("/reports", json("target_type" to "clip", "target_id" to c.id, "reason" to r))
                snack.showSnackbar(localized(alochat.app.R.string.reported))
            }
        }, { reporting = false })
    }
}

@Composable
private fun RailButton(icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int, tint: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) { Icon(icon, null, tint = tint, modifier = Modifier.size(30.dp)) }
        Text(compactCount(count), color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun BigHeart(trigger: Int, modifier: Modifier) {
    val scale = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(trigger) {
        scale.snapTo(0.4f)
        scale.animateTo(1.15f, androidx.compose.animation.core.spring(dampingRatio = 0.45f))
        kotlinx.coroutines.delay(250)
        scale.animateTo(0f)
    }
    Icon(
        Icons.Rounded.Favorite, null,
        tint = MaterialTheme.colorScheme.tertiary,
        modifier = modifier.size(120.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = scale.value.coerceAtMost(1f) },
    )
}

@Composable
private fun ClipVideo(url: String, active: Boolean, paused: Boolean) {
    val ctx = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(ctx).build().apply {
            setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
            setMediaItem(ExoItem.fromUri(url))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    var scrubbing by remember { mutableStateOf(false) }
    val playing = active && !paused && !scrubbing
    val playingNow by androidx.compose.runtime.rememberUpdatedState(playing)
    alochat.core.ui.PauseInBackground(player) { playingNow }
    // swiping back to a clip starts it over; pause/resume keeps the position
    LaunchedEffect(active) { if (active) player.seekTo(0) }
    player.playWhenReady = playing
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        AnimatedVisibility(paused && !scrubbing, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
            Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(72.dp))
        }
        var scrubLabel by remember { mutableStateOf<String?>(null) }
        // time while seeking: middle of the screen, clear of the name and caption at the bottom
        scrubLabel?.let {
            Text(
                it, color = Color.White, style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (active) SeekBar(player, Modifier.align(Alignment.BottomCenter), onLabel = { scrubLabel = it }) { scrubbing = it }
    }
}

/**
 * Thin progress line at the bottom of a video; drag (or tap) to seek. Grows while dragging and shows the time.
 */
@Composable
private fun SeekBar(player: ExoPlayer, modifier: Modifier, onLabel: (String?) -> Unit, onScrub: (Boolean) -> Unit) {
    var pos by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var dur by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var drag by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(player) {
        while (true) {
            if (drag == null) { pos = player.currentPosition; dur = player.duration.coerceAtLeast(0L) }
            kotlinx.coroutines.delay(50)
        }
    }
    if (dur <= 0L) return
    val frac = drag ?: (pos.toFloat() / dur).coerceIn(0f, 1f)
    LaunchedEffect(drag, dur) { onLabel(drag?.let { "${fmtMs((it * dur).toLong())} / ${fmtMs(dur)}" }) }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(28.dp)
                .pointerInput(player) {
                    fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                    detectHorizontalDragGestures(
                        onDragStart = { o -> drag = at(o.x); onScrub(true) },
                        onDragEnd = { drag?.let { player.seekTo((it * dur).toLong()) }; pos = ((drag ?: 0f) * dur).toLong(); drag = null; onScrub(false) },
                        onDragCancel = { drag = null; onScrub(false) },
                    ) { change, _ -> change.consume(); drag = at(change.position.x) }
                }
                .pointerInput(player) {
                    detectTapGestures { o -> val f = (o.x / size.width).coerceIn(0f, 1f); player.seekTo((f * dur).toLong()); pos = (f * dur).toLong() }
                },
            contentAlignment = Alignment.BottomStart,
        ) {
            val h = if (drag != null) 6.dp else 2.dp
            Box(Modifier.fillMaxWidth().height(h).background(Color.White.copy(alpha = 0.25f)))
            Box(Modifier.fillMaxWidth(frac).height(h).background(Color.White.copy(alpha = if (drag != null) 1f else 0.8f)))
        }
    }
}
@Composable
fun ClipComments(clipId: Long, authorId: Long, nav: Nav, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val items = remember { mutableStateListOf<Comment>() }
    var loaded by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    val text = field.text
    var replyTo by remember { mutableStateOf<Comment?>(null) }
    val sheetNav = remember(nav) {
        object : Nav by nav {
            override fun profile(id: Long) { onDismiss(); nav.profile(id) }
        }
    }
    LaunchedEffect(clipId) {
        runCatching { app.api.get<List<Comment>>("/clips/$clipId/comments") }.onSuccess { items.addAll(it) }
        loaded = true
        app.realtime.events.collect { ev ->
            if (ev.type == "comment.delete" && ev["clip_id"].toString() == clipId.toString()) items.removeAll { it.id == ev.long("comment_id") }
            if (ev.type == "comment.likes") { val i = items.indexOfFirst { it.id == ev.long("comment_id") }; if (i >= 0) items[i] = items[i].copy(likeCount = ev.int("like_count")) }
        }
    }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(250); runCatching { focus.requestFocus() } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.75f).imePadding()) {
            Text(localized(alochat.app.R.string.comments), style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
            Box(Modifier.weight(1f)) {
                when {
                    !loaded -> LoadingBox()
                    items.isEmpty() -> MessageBox(Icons.Rounded.ChatBubble, "No comments yet")
                    else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
                        val replies = items.filter { it.parentId != null }.groupBy { it.parentId }
                        val threaded = items.filter { it.parentId == null }.flatMap { listOf(it) + replies[it.id].orEmpty() }
                        items(threaded, key = { it.id }) { c ->
                            CommentItem(
                                c, postAuthorId = authorId, nav = sheetNav,
                                onReply = { replyTo = c; runCatching { focus.requestFocus() } },
                                onLike = {
                                    val liked = !c.liked
                                    val i = items.indexOfFirst { it.id == c.id }
                                    if (i >= 0) items[i] = c.copy(liked = liked, likeCount = c.likeCount + if (liked) 1 else -1)
                                    scope.launch {
                                        runCatching { if (liked) app.api.post<LikeState>("/comments/${c.id}/like") else app.api.delete<LikeState>("/comments/${c.id}/like") }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            replyTo?.let { r ->
                Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Replying to @${r.author.handle}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    IconButton(onClick = { replyTo = null }) { Icon(Icons.Rounded.Close, "Cancel") }
                }
            }
            FormatBar(field, { field = it })
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    field, { if (it.text.length <= alochat.core.Limits.COMMENT) field = it },
                    placeholder = { Text(localized(alochat.app.R.string.add_a_comment)) },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        scope.act(snack) {
                            val c: Comment = app.api.post("/clips/$clipId/comments", json("text" to text, "parent_id" to replyTo?.id))
                            items.add(c)
                            c.parentId?.let { pid -> val i = items.indexOfFirst { it.id == pid }; if (i >= 0) items[i] = items[i].copy(replyCount = items[i].replyCount + 1) }
                            replyTo = null
                            field = androidx.compose.ui.text.input.TextFieldValue("")
                        }
                    },
                    enabled = text.isNotBlank(),
                ) { Icon(Icons.AutoMirrored.Rounded.Send, "Send") }
            }
        }
    }
}

/** A single clip opened from a link, notification or a shared message. */
@Composable
fun ClipScreen(id: Long, nav: Nav) {
    KeepScreenOn()
    val app = LocalContext.current.xd
    var clip by remember { mutableStateOf<Clip?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(id) {
        try { clip = app.api.get("/clips/$id") } catch (e: ApiException) { error = e.message }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val c = clip
        when {
            c != null -> ClipPage(
                c, true, nav,
                onLike = {
                    val liked = !c.liked
                    clip = c.copy(liked = liked, likeCount = c.likeCount + if (liked) 1 else -1)
                    scope.launch {
                        runCatching {
                            if (liked) app.api.post<LikeState>("/clips/$id/like") else app.api.delete<LikeState>("/clips/$id/like")
                        }.onSuccess { s -> clip = clip?.copy(liked = s.liked, likeCount = s.likeCount) }
                    }
                },
                onDeleted = { nav.back() },
            )
            error != null -> MessageBox(Icons.Rounded.VideoLibrary, error!!)
            else -> Box(Modifier.align(Alignment.Center)) { LoadingIndicator() }
        }
        IconButton(onClick = nav::back, modifier = Modifier.statusBarsPadding().padding(4.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
        }
    }
}

@Suppress("unused")
private val shape = RoundedCornerShape(12.dp)

/**
 * A person's videos (or the videos they liked) full screen, swiping up and down like the Videos tab.
 * Opens at the tapped one; more load at the end.
 */
@Composable
fun UserClipsScreen(uid: Long, startId: Long, liked: Boolean, nav: Nav) {
    val app = LocalContext.current.xd
    val path = if (liked) "/users/$uid/liked-clips" else "/users/$uid/clips"
    val vm: ClipsVm = viewModel(key = "uclipsplayer-$uid-$liked-$startId") { ClipsVm(app, path, ClipQueue.items.takeIf { it.isNotEmpty() }) }
    KeepScreenOn()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!vm.loaded) LoadingBox()
        else if (vm.items.isEmpty()) MessageBox(Icons.Rounded.VideoLibrary, "No videos", Modifier.fillMaxSize())
        else {
            val start = vm.items.indexOfFirst { it.id == startId }.coerceAtLeast(0)
            val pager = rememberPagerState(initialPage = start) { vm.items.size }
            LaunchedEffect(pager.currentPage, vm.items.size) { if (pager.currentPage >= vm.items.size - 3) vm.more() }
            VerticalPager(pager, Modifier.fillMaxSize(), key = { vm.items.getOrNull(it)?.id ?: it }, beyondViewportPageCount = 1) { page ->
                val c = vm.items.getOrNull(page) ?: return@VerticalPager
                ClipPage(c, pager.currentPage == page, nav, onLike = { vm.toggleLike(c) }, onDeleted = { vm.remove(c.id) })
            }
        }
        IconButton(onClick = nav::back, modifier = Modifier.statusBarsPadding().padding(4.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
        }
    }
}

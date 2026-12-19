package alochat.app

import alochat.core.ui.LocalSnack
import alochat.core.ui.act
import alochat.core.ui.userMessage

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import alochat.core.Config
import alochat.core.JsonX
import alochat.core.LikeState
import alochat.core.Ok
import alochat.core.Post
import alochat.core.compactCount
import alochat.core.json
import alochat.core.relativeTime
import alochat.core.type
import alochat.core.ui.ErrorBox
import alochat.core.ui.ExpandableText
import alochat.core.ui.Handle
import alochat.core.ui.MediaGrid
import alochat.core.ui.MediaViewer
import alochat.core.ui.OnNearEnd
import alochat.core.ui.UserName
import alochat.core.ui.ViewerItem

enum class FeedKind { All, Following, Other }

fun JsonObject.long(key: String): Long = this[key]!!.jsonPrimitive.long
fun JsonObject.int(key: String): Int = this[key]!!.jsonPrimitive.int
fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.let { if (it.isString) it.content else null }

/** Keeps a list of posts in sync with realtime events. */
class PostListVm(
    private val app: AloApp,
    private val kind: FeedKind,
    private val insertIf: ((Post) -> Boolean)? = null,
    private val loader: suspend (lastId: Long?, offset: Int) -> List<Post>,
) : ViewModel() {
    val items = mutableStateListOf<Post>()
    var loaded by mutableStateOf(false); private set
    var refreshing by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var end by mutableStateOf(false); private set
    private var job: Job? = null

    init {
        refresh()
        viewModelScope.launch { app.realtime.events.collect { handle(it) } }
    }

    fun refresh(pull: Boolean = false) {
        job?.cancel()
        refreshing = pull
        job = viewModelScope.launch {
            try {
                val page = loader(null, 0)
                items.clear()
                items.addAll(page)
                end = page.isEmpty()
                error = null
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (items.isEmpty()) error = e.userMessage()
            } finally {
                loaded = true
                refreshing = false
            }
        }
    }

    fun loadMore() {
        if (end || job?.isActive == true || items.isEmpty()) return
        job = viewModelScope.launch {
            try {
                val page = loader(items.last().id, items.size)
                val known = items.map { it.id }.toHashSet()
                items.addAll(page.filter { it.id !in known })
                end = page.isEmpty()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            }
        }
    }

    private inline fun patch(id: Long, f: (Post) -> Post) {
        val i = items.indexOfFirst { it.id == id }
        if (i >= 0) items[i] = f(items[i])
    }

    private fun handle(ev: JsonObject) {
        when (ev.type) {
            "post.new" -> when (kind) {
                FeedKind.All -> {
                    val p = JsonX.decodeFromJsonElement(Post.serializer(), ev["post"]!!)
                    if (items.none { it.id == p.id }) items.add(0, p)
                }
                FeedKind.Following -> refresh()
                FeedKind.Other -> {
                    val p = JsonX.decodeFromJsonElement(Post.serializer(), ev["post"]!!)
                    if (insertIf?.invoke(p) == true && items.none { it.id == p.id }) items.add(0, p)
                }
            }
            "post.update" -> patch(ev.long("post_id")) { it.copy(text = ev.str("text") ?: it.text, editedAt = ev.str("edited_at")) }
            "post.delete" -> items.removeAll { it.id == ev.long("post_id") }
            "poll.update" -> {
                val id = ev.long("post_id")
                if (items.any { it.id == id }) viewModelScope.launch { runCatching { app.api.get<Post>("/posts/$id") }.onSuccess { replace(it) } }
            }
            "post.likes" -> patch(ev.long("post_id")) { it.copy(likeCount = ev.int("like_count")) }
            "post.shares" -> patch(ev.long("post_id")) { it.copy(shareCount = ev.int("share_count")) }
            "comment.new", "comment.delete" -> ev.str("post_id")?.let {} ?: ev["post_id"]?.let { pid ->
                if (pid.toString() != "null") patch(ev.long("post_id")) { it.copy(commentCount = ev.int("comment_count")) }
            }
            "user.banned", "user.gone" -> items.removeAll { it.author.id == ev.long("user_id") }
            "ws.open" -> if (loaded && kind != FeedKind.Other) refresh()
        }
    }

    fun toggleLike(p: Post) {
        val liked = !p.liked
        patch(p.id) { it.copy(liked = liked, likeCount = it.likeCount + if (liked) 1 else -1) }
        viewModelScope.launch {
            runCatching {
                if (liked) app.api.post<LikeState>("/posts/${p.id}/like") else app.api.delete<LikeState>("/posts/${p.id}/like")
            }.onSuccess { s -> patch(p.id) { it.copy(liked = s.liked, likeCount = s.likeCount) } }
                .onFailure { patch(p.id) { it.copy(liked = p.liked, likeCount = p.likeCount) } }
        }
    }

    fun replace(p: Post) = patch(p.id) { p }

    fun vote(p: Post, option: Int) {
        viewModelScope.launch {
            runCatching {
                if (p.poll?.voted == option) app.api.delete<Post>("/posts/${p.id}/vote")
                else app.api.post<Post>("/posts/${p.id}/vote", json("option" to option))
            }.onSuccess { replace(it) }
        }
    }
    fun remove(id: Long) = items.removeAll { it.id == id }
}

/** Menu + dialogs shared by every place a post is shown. */
@Composable
fun PostMenu(post: Post, onEdited: (Post) -> Unit, onDeleted: () -> Unit) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val mine = post.author.id == currentMe()?.id
    var open by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, "More", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            // order: edit → copy → pin/private → report → delete
            if (mine) MenuItem("Edit", Icons.Rounded.Edit) { open = false; editing = true }
            MenuItem("Copy link", Icons.Rounded.Link) { open = false; ctx.copyText(Config.postLink(post.id), "Link copied") }
            if (post.text.isNotEmpty()) {
                MenuItem("Copy text", Icons.Rounded.Article) { open = false; ctx.copyText(post.text) }
            }
            if (mine) {
                MenuItem(if (post.pinned) "Unpin from profile" else "Pin to profile", Icons.Rounded.PushPin) {
                    open = false
                    scope.act(snack) {
                        if (post.pinned) app.api.delete<kotlinx.serialization.json.JsonObject>("/posts/${post.id}/pin")
                        else app.api.post<kotlinx.serialization.json.JsonObject>("/posts/${post.id}/pin")
                        onEdited(post.copy(pinned = !post.pinned))
                    }
                }
                MenuItem("Make private", Icons.Rounded.VisibilityOff) {
                    open = false
                    scope.act(snack) {
                        app.api.post<kotlinx.serialization.json.JsonObject>("/posts/${post.id}/archive")
                        onDeleted()
                        snack.showSnackbar(localized(alochat.app.R.string.moved_to_private))
                    }
                }
                MenuItem("Delete", Icons.Rounded.Delete) { open = false; deleting = true }
            } else {
                MenuItem("Report", Icons.Rounded.Flag) { open = false; reporting = true }
            }
        }
    }
    if (editing) {
        TextInputDialog(
            title = localized(alochat.app.R.string.edit_post),
            initial = post.text,
            maxLength = alochat.core.Limits.POST,
            allowEmpty = post.media.isNotEmpty(),
            onConfirm = { t ->
                scope.act(snack) { onEdited(app.api.patch("/posts/${post.id}", json("text" to t))) }
            },
            onDismiss = { editing = false },
        )
    }
    if (deleting) {
        ConfirmDialog("Delete post?", null, "Delete", onConfirm = {
            scope.act(snack) { app.api.delete<Ok>("/posts/${post.id}"); onDeleted() }
        }, onDismiss = { deleting = false })
    }
    if (reporting) {
        ReportDialog(onReport = { r ->
            scope.act(snack) {
                app.api.post<Ok>("/reports", json("target_type" to "post", "target_id" to post.id, "reason" to r))
                snack.showSnackbar(localized(alochat.app.R.string.reported))
            }
        }, onDismiss = { reporting = false })
    }
}

@Composable
fun MenuItem(text: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}

@Composable
fun PostCard(
    post: Post,
    onOpen: (() -> Unit)?,
    onAuthor: () -> Unit,
    onLike: () -> Unit,
    onEdited: (Post) -> Unit,
    onDeleted: () -> Unit,
    expanded: Boolean = false,
    onVote: (Int) -> Unit = {},
    pinnedLabel: Boolean = false,
    onOpenUser: (Long) -> Unit = {},
) {
    var viewer by remember { mutableStateOf<Int?>(null) }
    var sharing by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(post.id) { ViewTracker.post(post.id) }
    Column(
        Modifier
            .fillMaxWidth()
            .let { if (onOpen != null) it.clickable(onClick = onOpen) else it }
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 4.dp)
    ) {
        if (post.pinned && pinnedLabel) {
            Row(Modifier.padding(start = 28.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PushPin, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text(localized(alochat.app.R.string.pinned), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            alochat.core.ui.LiveAvatar(post.author.avatar, 44.dp, post.author.live, onLive = onAuthor, onClick = onAuthor)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).clickable(onClick = onAuthor)) {
                UserName(post.author)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Handle(post.author.handle, Modifier.weight(1f, fill = false))
                    Text(
                        " · ${relativeTime(post.createdAt)}${if (post.editedAt != null) " · edited" else ""}" +
                            (alochat.core.regionLabel(post.region)?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
            PostMenu(post, onEdited, onDeleted)
        }
        Column(Modifier.padding(end = 12.dp)) {
            if (post.blocked) {
                Spacer(Modifier.height(8.dp))
                BlockedLabel()
            }
            if (post.text.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                ExpandableText(post.text, collapsedLines = if (expanded) Int.MAX_VALUE else alochat.core.ui.Collapse.POST)
            }
            if (post.media.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                MediaGrid(post.media, onOpen = { viewer = it })
            }
            post.poll?.let { poll ->
                Spacer(Modifier.height(10.dp))
                var votes by remember { mutableStateOf(false) }
                val appV = LocalContext.current.xd
                PollView(poll, mine = post.author.id == currentMe()?.id, onVote = onVote, onShowVotes = { votes = true })
                if (votes) PollVotersSheet(poll.options.map { it.text }, { appV.api.get("/posts/${post.id}/votes") }, onOpenUser = onOpenUser) { votes = false }
            }
        }
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Counter(
                icon = if (post.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (post.liked) "Unlike" else "Like",
                count = post.likeCount,
                active = post.liked,
                onClick = onLike,
            )
            Counter(Icons.Outlined.ChatBubbleOutline, "Comments", post.commentCount, false, onClick = onOpen ?: {})
            Counter(Icons.Rounded.Share, "Share", post.shareCount, false) { sharing = true }
            Spacer(Modifier.weight(1f))
            Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Visibility, "Views", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                Text(compactCount(post.viewCount), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (sharing) ShareSheet(ShareRef("post", post.id)) { sharing = false }
    viewer?.let { start ->
        val app = LocalContext.current.xd
        val ctx = LocalContext.current
        val snack = LocalSnack.current
        val scope = rememberCoroutineScope()
        MediaViewer(post.media.map { ViewerItem(it.url, it.kind == "video") }, start, onSave = { i ->
            val m = post.media[i]
            scope.act(snack) { SaveMedia.save(app, ctx, m.url, m.kind, post.author.handle); snack.showSnackbar(localized(alochat.app.R.string.saved_to_gallery)) }
        }) { viewer = null }
    }
}

@Composable
private fun Counter(icon: ImageVector, label: String, count: Int, active: Boolean, onClick: () -> Unit) {
    val tint = if (active) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClick) { Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp)) }
        Text(
            if (count > 0) compactCount(count) else "",
            style = MaterialTheme.typography.labelLarge,
            color = tint,
            modifier = Modifier.width(40.dp),
        )
    }
}

/**
 * A post outside a [PostListVm] list (pinned posts, Private, hashtag pages): keeps its own copy so likes and poll
 * votes work everywhere, not only in the feed.
 */
@Composable
fun LivePostCard(
    initial: Post,
    nav: Nav,
    onEdited: (Post) -> Unit = {},
    onDeleted: () -> Unit = {},
    pinnedLabel: Boolean = false,
) {
    val app = LocalContext.current.xd
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var p by remember(initial) { mutableStateOf(initial) }
    PostCard(
        post = p,
        onOpen = { nav.post(p.id) },
        onAuthor = { nav.profile(p.author.id) },
        onOpenUser = nav::profile,
        onLike = {
            val before = p
            val liked = !before.liked
            p = before.copy(liked = liked, likeCount = before.likeCount + if (liked) 1 else -1)
            scope.launch {
                runCatching {
                    if (liked) app.api.post<LikeState>("/posts/${before.id}/like") else app.api.delete<LikeState>("/posts/${before.id}/like")
                }.onSuccess { s -> p = p.copy(liked = s.liked, likeCount = s.likeCount) }.onFailure { p = before }
            }
        },
        onEdited = { p = it; onEdited(it) },
        onDeleted = onDeleted,
        onVote = { option ->
            scope.launch {
                runCatching {
                    if (p.poll?.voted == option) app.api.delete<Post>("/posts/${p.id}/vote")
                    else app.api.post<Post>("/posts/${p.id}/vote", json("option" to option))
                }.onSuccess { p = it }
            }
        },
        pinnedLabel = pinnedLabel,
    )
}

/** Post list item wiring for a [PostListVm]. */
fun LazyListScope.postItems(vm: PostListVm, nav: Nav) {
    items(vm.items, key = { it.id }) { p ->
        PostCard(
            post = p,
            onOpen = { nav.post(p.id) },
            onAuthor = { nav.profile(p.author.id) },
            onOpenUser = nav::profile,
            onLike = { vm.toggleLike(p) },
            onEdited = { vm.replace(it) },
            onDeleted = { vm.remove(p.id) },
            onVote = { vm.vote(p, it) },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    }
}

@Composable
fun PostFeed(
    vm: PostListVm,
    nav: Nav,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(bottom = 96.dp),
    header: LazyListScope.() -> Unit = {},
    onRefresh: () -> Unit = {},
    empty: @Composable () -> Unit,
) {
    state.OnNearEnd { vm.loadMore() }
    alochat.core.ui.RefreshBox(vm.refreshing, { vm.refresh(pull = true); onRefresh() }, modifier) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = contentPadding) {
            header()
            when {
                !vm.loaded -> item { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { LoadingIndicator() } }
                vm.error != null && vm.items.isEmpty() -> item {
                    ErrorBox(vm.error!!, Modifier.fillMaxWidth().padding(top = 48.dp)) { vm.refresh(pull = true) }
                }
                vm.items.isEmpty() -> item { empty() }
                else -> postItems(vm, nav)
            }
            if (vm.loaded && !vm.end && vm.items.isNotEmpty()) {
                item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { LoadingIndicator(Modifier.size(32.dp)) } }
            }
        }
    }
}

fun cursor(path: String, lastId: Long?): String {
    if (lastId == null) return path
    return path + (if ('?' in path) "&" else "?") + "before=$lastId"
}

@Suppress("unused")
private val spacing = Arrangement.spacedBy(8.dp)

@Composable
fun PollView(poll: alochat.core.PollInfo, mine: Boolean, onVote: (Int) -> Unit, onShowVotes: (() -> Unit)? = null) {
    val showResults = poll.voted != null || mine
    val canTap: (Int) -> Boolean = { i -> poll.voted == null || poll.voted == i }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        poll.options.forEachIndexed { i, o ->
            val share = if (poll.total > 0) o.votes.toFloat() / poll.total else 0f
            Box(
                Modifier.fillMaxWidth().height(44.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .let { if (canTap(i)) it.clickable { onVote(i) } else it }
            ) {
                if (showResults) {
                    Box(
                        Modifier.fillMaxWidth(share).fillMaxSize()
                            .background(if (poll.voted == i) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainerHighest)
                    )
                }
                Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(o.text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (poll.voted == i) androidx.compose.ui.text.font.FontWeight.SemiBold else null, modifier = Modifier.weight(1f))
                    if (showResults) Text("${(share * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                alochat.core.plural(poll.total, "vote") + if (poll.voted != null) " · tap your choice to undo" else "",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (onShowVotes != null && poll.total > 0 && showResults) {
                androidx.compose.material3.TextButton(onClick = onShowVotes) { Text(localized(alochat.app.R.string.view_votes)) }
            }
        }
    }
}
@Composable
fun BlockedLabel() {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Text(
            "Blocked by moderation · only you can see this",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
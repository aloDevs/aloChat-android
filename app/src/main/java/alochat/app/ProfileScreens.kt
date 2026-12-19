package alochat.app

import kotlinx.serialization.json.jsonPrimitive

import androidx.compose.material3.SegmentedButton
import androidx.compose.material.icons.rounded.Photo
import alochat.core.ui.swipeTabs
import androidx.compose.foundation.combinedClickable
import alochat.core.ui.LocalSnack
import alochat.core.ui.act
import alochat.core.ui.userMessage

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import alochat.core.ApiException
import alochat.core.Clip
import alochat.core.Config
import alochat.core.DisplayPrefs
import alochat.core.Me
import alochat.core.Ok
import alochat.core.Profile
import alochat.core.UserBrief
import alochat.core.compactCount
import alochat.core.dateOnly
import alochat.core.json
import alochat.core.name
import alochat.core.parseTime
import alochat.core.type
import alochat.core.ui.Avatar
import alochat.core.ui.ErrorBox
import alochat.core.ui.Handle
import alochat.core.ui.ImageCropper
import alochat.core.ui.LoadingBox
import alochat.core.ui.MessageBox
import alochat.core.ui.OnNearEnd
import alochat.core.ui.UserName
import alochat.core.ui.linkify
import java.time.Instant

const val NO_BIO = "No bio yet"

/** 4–32 characters: lowercase latin letters, digits, dot and underscore. */
val USERNAME_RE = Regex("^[a-z0-9._]{4,32}$")

class ProfileVm(private val app: AloApp, val uid: Long) : ViewModel() {
    var profile by mutableStateOf<Profile?>(null)
    var error by mutableStateOf<String?>(null)
    var pinned by mutableStateOf(alochat.core.Pinned())
    var gifts by mutableStateOf<List<alochat.core.Gift>?>(null)

    fun loadGifts() {
        viewModelScope.launch { runCatching { gifts = app.api.get("/users/$uid/gifts") } }
    }

    init {
        load()
        viewModelScope.launch {
            app.realtime.events.collect {
                when (it.type) {
                    "user.banned", "ws.open", "account.update" -> load()
                    "story.new", "story.delete" -> if (it.long("author_id") == uid) load()
                    "gifts.update" -> if (gifts != null) loadGifts()
                    "profile.update" -> if (it["user_ids"].toString().contains(uid.toString())) load()
                    "presence" -> if (it.long("user_id") == uid) profile = profile?.copy(online = it["online"].toString() == "true", lastSeen = if (it["online"].toString() == "true") profile?.lastSeen else java.time.OffsetDateTime.now().toString())
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            try {
                profile = app.api.get("/users/$uid")
                error = null
                runCatching { pinned = app.api.get("/users/$uid/pinned") }
            } catch (e: ApiException) {
                error = e.message
            }
        }
    }

    fun toggleFollow() {
        val p = profile ?: return
        val unfollow = p.isFollowing || p.requested
        viewModelScope.launch {
            runCatching {
                if (unfollow) app.api.delete<Ok>("/users/$uid/follow") else app.api.post<Ok>("/users/$uid/follow")
            }
            load()
        }
    }
}

/** A person's videos, or the videos they liked ([liked]). */
class ClipGridVm(private val app: AloApp, private val uid: Long, private val liked: Boolean = false) : ViewModel() {
    val items = mutableStateListOf<Clip>()
    var loaded by mutableStateOf(false)

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            runCatching { app.api.get<List<Clip>>(if (liked) "/users/$uid/liked-clips" else "/users/$uid/clips") }.onSuccess { items.clear(); items.addAll(it) }
            loaded = true
        }
    }
}

@Composable
fun ProfileByHandleScreen(handle: String, nav: Nav) {
    val app = LocalContext.current.xd
    var uid by remember { mutableStateOf<Long?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(handle) {
        runCatching { app.api.get<Profile>("/users/by-handle/${Uri.encode(handle)}") }
            .onSuccess { uid = it.id }
            .onFailure {
                // not a person: maybe a public group or channel with this link
                runCatching { app.api.get<alochat.core.ChatInfo>("/chats/by-handle/${Uri.encode(handle)}") }
                    .onSuccess { c -> nav.back(); nav.room(c.id) }
                    .onFailure { failed = true }
            }
    }
    when {
        uid != null -> ProfileScreen(uid!!, nav, root = false)
        failed -> Scaffold(topBar = { BackTopBar("", nav::back) }) {
            MessageBox(Icons.Rounded.PersonOff, "User not found", Modifier.padding(it).fillMaxSize())
        }
        else -> LoadingBox()
    }
}

@Composable
fun ProfileScreen(uid: Long, nav: Nav, root: Boolean) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val me by app.store.me.collectAsState()
    val isMe = uid == me?.id
    val vm: ProfileVm = viewModel(key = "profile-$uid") { ProfileVm(app, uid) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var likesKind by rememberSaveable { mutableIntStateOf(0) } // Likes: 0 posts, 1 videos
    var menu by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var openGift by remember { mutableStateOf<alochat.core.Gift?>(null) }
    var sparksTo by remember { mutableStateOf(false) }
    val p = vm.profile
    LaunchedEffect(tab) { if (tab == 3) vm.loadGifts() }

    val postsVm: PostListVm = viewModel(key = "uposts-$uid") {
        PostListVm(app, FeedKind.Other, insertIf = { it.author.id == uid }) { last, _ -> app.api.get(cursor("/users/$uid/posts", last)) }
    }
    var refreshing by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(p?.let { "@${it.handle}" } ?: "") },
                navigationIcon = {
                    if (!root) IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                actions = {
                    if (isMe) {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.Menu, "Menu") }
                        if (menu) ProfileMenu(nav, me?.id ?: uid) { menu = false }
                    } else if (p != null) {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                            DropdownMenu(menu, { menu = false }) {
                                // order: actions → copy → block/report
                                if (!p.banned) MenuItem("Send Sparks", Icons.Rounded.AutoAwesome) { menu = false; sparksTo = true }
                                MenuItem("Copy link", Icons.Rounded.Link) { menu = false; ctx.copyText(Config.userLink(p.handle), "Link copied") }
                                MenuItem("Report", Icons.Rounded.Flag) { menu = false; reporting = true }
                                MenuItem(if (p.blockedByMe) "Unblock" else "Block", Icons.Rounded.Block) {
                                    menu = false
                                    scope.act(snack) {
                                        if (p.blockedByMe) app.api.delete<Ok>("/users/$uid/block") else app.api.post<Ok>("/users/$uid/block")
                                        vm.load()
                                        snack.showSnackbar(if (p.blockedByMe) "Unblocked" else "Blocked")
                                    }
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface, scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer),
            )
        },
    ) { pad ->
        when {
            p == null && vm.error != null -> alochat.core.ui.RefreshBox(false, { vm.load() }) { alochat.core.ui.ScrollFill(Modifier.padding(pad)) { ErrorBox(vm.error!!) { vm.load() } } }
            p == null -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            else -> {
                val visible = p.canView && !p.banned
                val showLikes = visible && (isMe || p.likesPublic || me?.owner == true)
                val showGifts = isMe || p.giftsVisible || me?.owner == true
                val likesVm: PostListVm? = if (tab == 2 && likesKind == 0 && showLikes) viewModel(key = "ulikes-$uid") {
                    PostListVm(app, FeedKind.Other) { _, off -> app.api.get("/users/$uid/likes?offset=$off") }
                } else null
                val clipsVm: ClipGridVm? = if (tab == 1 && visible) viewModel(key = "uclips-$uid") { ClipGridVm(app, uid) } else null
                val likedClipsVm: ClipGridVm? = if (tab == 2 && likesKind == 1 && showLikes) viewModel(key = "ulikedclips-$uid") { ClipGridVm(app, uid, liked = true) } else null
                val listVm = likesVm ?: postsVm
                val state = rememberLazyListState()
                state.OnNearEnd { if (tab != 1) listVm.loadMore() }
                alochat.core.ui.RefreshBox(refreshing || listVm.refreshing, {
                    refreshing = true
                    vm.load(); listVm.refresh(pull = true); clipsVm?.refresh(); likedClipsVm?.refresh(); if (tab == 3) vm.loadGifts()
                    scope.launch { app.account.refreshMe(); refreshing = false }
                }, indicatorTop = pad.calculateTopPadding()) {
                LazyColumn(
                    Modifier.fillMaxSize().swipeTabs(tab, if (visible && !p.blockedByMe && !p.blockedMe) 4 else 1) { tab = it },
                    state = state, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 96.dp),
                ) {
                    item(key = "header") { ProfileHeader(p, isMe, me, vm, nav) }
                    when {
                        p.banned -> item { MessageBox(Icons.Rounded.Block, "Account banned", Modifier.fillMaxWidth().padding(top = 32.dp)) }
                        p.blockedByMe -> item { MessageBox(Icons.Rounded.Block, "You blocked this account", Modifier.fillMaxWidth().padding(top = 32.dp)) }
                        p.blockedMe -> item { MessageBox(Icons.Rounded.Block, "You can't view this profile", Modifier.fillMaxWidth().padding(top = 32.dp)) }
                        !p.canView -> item {
                            MessageBox(Icons.Rounded.Lock, "This account is private", Modifier.fillMaxWidth().padding(top = 32.dp),
                                text = "Follow to see their posts and videos")
                        }
                        else -> {
                            item(key = "tabs") {
                                PrimaryTabRow(selectedTabIndex = tab) {
                                    Tab(tab == 0, { tab = 0 }, text = { Text(localized(alochat.app.R.string.posts)) })
                                    Tab(tab == 1, { tab = 1 }, text = { Text(localized(alochat.app.R.string.videos)) })
                                    // the lock sits inline with the label: Tab(icon = ...) would stack it on top and make this tab taller
                                    Tab(tab == 2, { tab = 2 }, text = { LockedLabel("Likes", !showLikes) })
                                    Tab(tab == 3, { tab = 3 }, text = { LockedLabel("Gifts", !showGifts) })
                                }
                            }
                            when {
                                tab == 3 && !showGifts -> item { MessageBox(Icons.Rounded.Lock, "Gifts are private", Modifier.fillMaxWidth().padding(top = 32.dp)) }
                                tab == 3 -> giftGrid(vm.gifts) { openGift = it }
                                tab == 2 && !showLikes -> item { MessageBox(Icons.Rounded.Lock, "Likes are private", Modifier.fillMaxWidth().padding(top = 32.dp)) }
                                tab == 1 -> clipGrid(clipsVm, vm.pinned.clips, nav, uid, liked = false)
                                tab == 2 && likesKind == 1 -> {
                                    item(key = "likeskind") { LikesKindSwitch(likesKind) { likesKind = it } }
                                    clipGrid(likedClipsVm, emptyList(), nav, uid, liked = true)
                                }
                                !listVm.loaded -> item { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { LoadingIndicator() } }
                                listVm.items.isEmpty() -> item {
                                    if (tab == 2) LikesKindSwitch(likesKind) { likesKind = it }
                                    MessageBox(
                                        if (tab == 0) Icons.Outlined.Article else Icons.Rounded.FavoriteBorder,
                                        if (tab == 0) "No posts yet" else "No likes yet",
                                        Modifier.fillMaxWidth().padding(top = 32.dp),
                                    )
                                }
                                else -> {
                                    if (tab == 2) item(key = "likeskind") { LikesKindSwitch(likesKind) { likesKind = it } }
                                    if (tab == 0) {
                                        items(vm.pinned.posts, key = { "pin${it.id}" }) { pp ->
                                            LivePostCard(pp, nav, onEdited = { vm.load() }, onDeleted = { vm.load() }, pinnedLabel = true)
                                            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                        }
                                    }
                                    val pinnedIds = vm.pinned.posts.map { it.id }.toSet()
                                    items(listVm.items.filter { tab != 0 || it.id !in pinnedIds }, key = { it.id }) { pst ->
                                        PostCard(
                                            post = pst,
                                            onOpen = { nav.post(pst.id) },
                                            onAuthor = { nav.profile(pst.author.id) },
                                            onOpenUser = nav::profile,
                                            onLike = { listVm.toggleLike(pst) },
                                            onEdited = { listVm.replace(it); vm.load() },
                                            onDeleted = { listVm.remove(pst.id) },
                                            onVote = { listVm.vote(pst, it) },
                                        )
                                        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
    if (sparksTo && p != null) SendSparksSheet(p.brief()) { sparksTo = false }
    openGift?.let { g -> GiftDetailSheet(g, nav, onChanged = { vm.loadGifts() }, onDismiss = { openGift = null }) }
    if (reporting) {
        ReportDialog(onReport = { r ->
            scope.act(snack) {
                app.api.post<Ok>("/reports", json("target_type" to "user", "target_id" to uid, "reason" to r))
                snack.showSnackbar(localized(alochat.app.R.string.reported))
            }
        }, onDismiss = { reporting = false })
    }
}

/** Tab label with a small lock in front when the section is hidden. */
@Composable
private fun LockedLabel(text: String, locked: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (locked) {
            Icon(Icons.Rounded.Lock, "Hidden", Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, maxLines = 1)
    }
}

/** Liked posts | liked videos (videos include photo posts), as one MD3 connected button group. */
@Composable
private fun LikesKindSwitch(kind: Int, onChange: (Int) -> Unit) {
    androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        listOf("Posts", "Videos").forEachIndexed { i, label ->
            SegmentedButton(
                selected = kind == i, onClick = { onChange(i) },
                shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, 2),
            ) { Text(label) }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.clipGrid(vm: ClipGridVm?, pinned: List<Clip>, nav: Nav, uid: Long, liked: Boolean) {
    if (vm == null || !vm.loaded) {
        item { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { LoadingIndicator() } }
        return
    }
    if (vm.items.isEmpty()) {
        item { MessageBox(Icons.Rounded.VideoLibrary, if (liked) "No liked videos yet" else "No videos yet", Modifier.fillMaxWidth().padding(top = 32.dp)) }
        return
    }
    val pinnedIds = pinned.map { it.id }.toSet()
    val all = pinned + vm.items.filter { it.id !in pinnedIds }
    val rows = all.chunked(3)
    items(rows.size) { r ->
        Row(Modifier.padding(horizontal = 2.dp, vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            rows[r].forEach { c ->
                val thumb = c.media.firstOrNull { !it.expired }
                // opens the full-screen player over the whole grid (same order), swipe up/down for the next one
                Box(Modifier.weight(1f).aspectRatio(0.66f).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { ClipQueue.items = all; nav.userClips(uid, c.id, liked) }) {
                    if (thumb?.url != null) AsyncImage(thumb.url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))))
                    Row(Modifier.align(Alignment.BottomStart).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (c.kind == "video") Icons.Rounded.PlayArrow else Icons.Rounded.Photo, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text(alochat.core.compactCount(c.viewCount), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    if (c.id in pinnedIds) Icon(Icons.Rounded.PushPin, "Pinned", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp))
                }
            }
            repeat(3 - rows[r].size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ProfileHeader(p: Profile, isMe: Boolean, me: Me?, vm: ProfileVm, nav: Nav) {
    val avatar = if (isMe) me?.avatar else p.avatar
    val banner = if (isMe) me?.banner else p.banner
    val name = if (isMe && me != null) me.brief().name() else p.name()
    val bio = if (isMe) me?.bio else p.bio
    // tap the header or the photo to view it full screen (and save it)
    var viewing by remember { mutableStateOf<String?>(null) }
    viewing?.let { url -> alochat.core.ui.MediaViewer(listOf(alochat.core.ui.ViewerItem(url, false, p.handle)), 0) { viewing = null } }
    Column(Modifier.fillMaxWidth()) {
        Box {
            Box(
                Modifier.fillMaxWidth().aspectRatio(3f).padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(enabled = banner != null) { viewing = banner }
            ) {
                if (banner != null) AsyncImage(banner, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            // live: red ring and a LIVE tag; tap opens the stream (my own = the preview)
            val app = LocalContext.current.xd
            var live by remember(p.id, p.live) { mutableStateOf(p.live) }
            LaunchedEffect(p.id) {
                app.realtime.events.collect { e ->
                    if (e["user_id"]?.jsonPrimitive?.content?.toLongOrNull() == p.id) when (e.type) {
                        "stream.live" -> live = true
                        "stream.ended" -> live = false
                    }
                }
            }
            val ring = when {
                live -> Brush.linearGradient(listOf(alochat.core.ui.LiveRed, alochat.core.ui.LiveRed))
                !p.hasStory -> null
                p.storyUnseen || isMe -> Brush.sweepGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.primary))
                else -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.outline))
            }
            Avatar(
                avatar, 96.dp,
                Modifier.align(Alignment.BottomStart).offset(x = 28.dp, y = 48.dp)
                    .then(if (ring != null) Modifier.border(3.dp, ring, CircleShape).padding(3.dp) else Modifier)
                    .border(if (ring != null) 2.dp else 4.dp, MaterialTheme.colorScheme.background, CircleShape)
                    .clip(CircleShape)
                    // with a story: tap = story, hold = photo; otherwise tap = photo
                    .combinedClickable(
                        enabled = live || p.hasStory || avatar != null,
                        onClick = { if (live) nav.live(p.id) else if (p.hasStory) nav.stories(p.id) else viewing = avatar },
                        onLongClick = if (avatar != null) ({ viewing = avatar }) else null,
                    ),
            )
            if (live) alochat.core.ui.LiveTag(
                Modifier.align(Alignment.BottomStart).offset(x = 28.dp + 48.dp - 20.dp, y = 48.dp + 4.dp)
                    .clickable { nav.live(p.id) },
            )
        }
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 56.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (p.verified) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Verified, "Verified", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                }
                if (p.private) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Lock, "Private", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Handle(if (isMe && me != null) me.handle else p.handle)
                if (DisplayPrefs.showIds) {
                    Text("  ·  ID ${p.id}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                alochat.core.regionLabel(p.region)?.let {
                    Text("  ·  $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!isMe && !p.banned) presenceText(p.online, p.lastSeen)?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = if (p.online) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            if (p.banned || bio.isNullOrBlank()) {
                Text(NO_BIO, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(linkify(bio), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Stat(p.postsCount, "posts") {}
                Stat(p.followersCount, "followers") { if (p.canView) nav.follows(p.id, followers = true) }
                Stat(p.followingCount, "following") { if (p.canView) nav.follows(p.id, followers = false) }
            }
            if (!isMe && (p.isFriend || p.followsYou)) {
                Spacer(Modifier.height(8.dp))
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (p.isFriend) Icon(Icons.Rounded.Group, null, Modifier.size(16.dp))
                        if (p.isFriend) Spacer(Modifier.width(6.dp))
                        Text(if (p.isFriend) "Friends" else "Follows you", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            val ro = me?.readonly
            if (isMe && ro != null) {
                Spacer(Modifier.height(12.dp))
                Card(
                    onClick = nav::accountStatus,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Visibility, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                if (ro.until != null) "Read-only until ${alochat.core.fullDate(ro.until)}" else "Read-only mode",
                                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                "You can view, but can't post, message or react.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
            if (isMe && me != null && me.strikes >= 6) {
                Spacer(Modifier.height(12.dp))
                Card(
                    onClick = nav::accountStatus,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(localized(alochat.app.R.string.account_ban_warning), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            Text(
                                "${me.strikes} of 8 strikes. One more violation may lead to a permanent ban.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            var flaggedWarning by remember { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    isMe -> OutlinedButton(onClick = nav::editProfile, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                        Text(localized(alochat.app.R.string.edit_profile))
                    }
                    p.isFollowing -> FilledTonalButton(onClick = vm::toggleFollow, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                        Text(if (p.isFriend) "Friends" else "Unfollow")
                    }
                    p.requested -> FilledTonalButton(onClick = vm::toggleFollow, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                        Text(localized(alochat.app.R.string.requested))
                    }
                    else -> Button(
                        // a flagged account asks first
                        onClick = { if (p.flagged) flaggedWarning = true else vm.toggleFollow() },
                        enabled = !p.banned, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f),
                    ) {
                        Text(if (p.followsYou) "Follow back" else "Follow")
                    }
                }
                if (flaggedWarning) androidx.compose.material3.AlertDialog(
                    onDismissRequest = { flaggedWarning = false },
                    icon = { Icon(Icons.Rounded.Warning, null) },
                    title = { Text(localized(alochat.app.R.string.system_notification)) },
                    text = { Text(localized(alochat.app.R.string.this_account_has_been_reported_for_multiple_violations_of_the_community_guidelines)) },
                    confirmButton = { androidx.compose.material3.TextButton(onClick = { flaggedWarning = false; vm.toggleFollow() }) { Text(localized(alochat.app.R.string.follow_anyway)) } },
                    dismissButton = { androidx.compose.material3.TextButton(onClick = { flaggedWarning = false }) { Text(localized(alochat.app.R.string.cancel)) } },
                )
                if (!p.banned && (isMe || (!p.blockedByMe && !p.blockedMe))) SendGiftButton(p)
                if (!isMe && p.canMessage) {
                    FilledTonalButton(onClick = { nav.chatWith(p.id) }, shapes = ButtonDefaults.shapes()) {
                        Icon(Icons.AutoMirrored.Rounded.Chat, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(localized(alochat.app.R.string.message))
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(count: Int, label: String, onClick: () -> Unit) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(compactCount(count)) }
            append(" $label")
        },
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 4.dp),
    )
}

@Composable
fun UserRow(u: UserBrief, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    ListItem(
        leadingContent = { Avatar(u.avatar, 44.dp) },
        headlineContent = { UserName(u) },
        supportingContent = { Handle(u.handle) },
        trailingContent = trailing,
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
fun FollowListScreen(uid: Long, followers: Boolean, nav: Nav) {
    val app = LocalContext.current.xd
    val users = remember { mutableStateListOf<UserBrief>() }
    var loaded by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val path = "/users/$uid/${if (followers) "followers" else "following"}"
    fun more() {
        if (end || loading) return
        loading = true
        scope.launch {
            runCatching { app.api.get<List<UserBrief>>("$path?offset=${users.size}") }.onSuccess {
                users.addAll(it.filter { u -> users.none { x -> x.id == u.id } })
                end = it.size < 50
            }.onFailure { end = true }
            loaded = true
            loading = false
        }
    }
    LaunchedEffect(Unit) { more() }
    val state = rememberLazyListState()
    state.OnNearEnd { more() }
    Scaffold(topBar = { BackTopBar(if (followers) "Followers" else "Following", nav::back) }) { pad ->
        when {
            !loaded -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            users.isEmpty() -> MessageBox(Icons.Rounded.PersonOff, "Nobody here yet", Modifier.padding(pad).fillMaxSize())
            else -> LazyColumn(Modifier.fillMaxSize(), state, contentPadding = pad) {
                items(users, key = { it.id }) { u -> UserRow(u) { nav.profile(u.id) } }
            }
        }
    }
}

@Composable
fun EditProfileScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val me by app.store.me.collectAsState()
    val m = me ?: return
    var name by rememberSaveable { mutableStateOf(m.displayName ?: "") }
    var username by rememberSaveable { mutableStateOf(m.username ?: "") }
    var bioField by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(m.bio ?: "")) }
    val bio = bioField.text
    var saving by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var cropAvatar by remember { mutableStateOf<Uri?>(null) }
    var cropBanner by remember { mutableStateOf<Uri?>(null) }
    val nextChange = parseTime(m.usernameChangeAt)
    val usernameLocked = nextChange != null && nextChange.isAfter(Instant.now())

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { cropAvatar = it }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { cropBanner = it }
    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    fun upload(path: String, file: java.io.File) {
        busy = true
        scope.act(snack) {
            try {
                app.store.updateMe(app.api.upload<Me>(path, file, "image/webp"))
            } finally {
                file.delete()
                busy = false
            }
        }
    }

    Scaffold(
        topBar = {
            BackTopBar("Edit profile", nav::back) {
                TextButton(
                    onClick = {
                        saving = true
                        scope.act(snack) {
                            try {
                                var updated: Me = app.api.patch("/me", json("display_name" to name, "bio" to bio))
                                if (username.isNotBlank() && username != (m.username ?: "")) {
                                    updated = app.api.put("/me/username", json("username" to username))
                                }
                                app.store.updateMe(updated)
                                nav.back()
                            } finally {
                                saving = false
                            }
                        }
                    },
                    enabled = !saving,
                ) { Text(localized(alochat.app.R.string.save)) }
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(3f).clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { bannerPicker.launch(imageOnly) }
                ) {
                    if (m.banner != null) AsyncImage(m.banner, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Text(localized(alochat.app.R.string.add_header), Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.align(Alignment.BottomStart).offset(x = 12.dp, y = 44.dp)) {
                    Avatar(m.avatar, 96.dp, Modifier.border(4.dp, MaterialTheme.colorScheme.background, CircleShape), onClick = { avatarPicker.launch(imageOnly) })
                    SmallFloatingActionButton(onClick = { avatarPicker.launch(imageOnly) }, modifier = Modifier.align(Alignment.BottomEnd)) {
                        if (busy) LoadingIndicator(Modifier.size(20.dp)) else Icon(Icons.Rounded.PhotoCamera, "Change photo")
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalArrangement = Arrangement.End) {
                if (m.avatar != null) TextButton(onClick = { scope.act(snack) { app.store.updateMe(app.api.delete("/me/avatar")) } }) { Text(localized(alochat.app.R.string.remove_photo)) }
                if (m.banner != null) TextButton(onClick = { scope.act(snack) { app.store.updateMe(app.api.delete("/me/banner")) } }) { Text(localized(alochat.app.R.string.remove_header)) }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= alochat.core.Limits.NAME) name = it },
                label = { Text(localized(alochat.app.R.string.name)) },
                placeholder = { Text(localized(alochat.app.R.string.alochat_user)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = username,
                onValueChange = { if (it.length <= 32) username = it.trim().lowercase() },
                isError = username.isNotEmpty() && !USERNAME_RE.matches(username),
                label = { Text(localized(alochat.app.R.string.username)) },
                placeholder = { Text("user${m.id}") },
                prefix = { Text("@") },
                singleLine = true,
                enabled = !usernameLocked,
                supportingText = {
                    Text(if (usernameLocked) "You can change it on ${dateOnly(m.usernameChangeAt)}" else "4–32 characters: a-z, 0-9, dot and underscore. Once every 30 days.")
                },
                modifier = Modifier.fillMaxWidth(),
            )
            FormatBar(bioField, { bioField = it })
            OutlinedTextField(
                value = bioField,
                onValueChange = { if (it.text.length <= alochat.core.Limits.BIO) bioField = it },
                label = { Text(localized(alochat.app.R.string.bio)) },
                placeholder = { Text(NO_BIO) },
                minLines = 3,
                supportingText = { Text("${bio.length}/160") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    cropAvatar?.let { uri ->
        ImageCropper(uri, aspect = 1f, circle = true, outWidth = 512, onDone = { cropAvatar = null; upload("/me/avatar", it) }, onCancel = { cropAvatar = null })
    }
    cropBanner?.let { uri ->
        ImageCropper(uri, aspect = 3f, circle = false, outWidth = 1500, onDone = { cropBanner = null; upload("/me/banner", it) }, onCancel = { cropBanner = null })
    }
}

@Composable
private fun ProfileMenu(nav: Nav, myId: Long, onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        listOf(
            Triple("Saved messages", Icons.Rounded.Bookmark) { nav.chatWith(myId) },
            Triple("Wallet", Icons.Rounded.AccountBalanceWallet) { nav.wallet() },
            Triple("Music", Icons.Rounded.MusicNote) { nav.music() },
            Triple("Private", Icons.Rounded.VisibilityOff) { nav.archive() },
            Triple("Your activity", Icons.Rounded.History) { nav.yourActivity() },
            Triple("Account status", Icons.Rounded.Shield) { nav.accountStatus() },
            Triple("Settings", Icons.Rounded.Settings) { nav.settings() },
        ).forEach { (label, icon, go) ->
            ListItem(leadingContent = { Icon(icon, null) }, headlineContent = { Text(label) }, modifier = Modifier.clickable { onDismiss(); go() })
        }
        Spacer(Modifier.height(24.dp))
    }
}
/** Posts and videos hidden from the profile ("Private"; the API still calls it archive). */
@Composable
fun ArchiveScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<alochat.core.Pinned?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    suspend fun load() {
        runCatching { app.api.get<alochat.core.Pinned>("/me/archive") }
            .onSuccess { data = it; error = null }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (data == null) error = it.userMessage() }
    }
    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch { try { load() } finally { refreshing = false } }
    }
    // first load, then again whenever the screen comes back (e.g. after opening a post and returning)
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        scope.launch { load() }
        onPauseOrDispose { }
    }
    // reconnects may mean we missed changes made on another device
    LaunchedEffect(Unit) {
        app.realtime.events.collect { if (it.type == "ws.open") load() }
    }
    Scaffold(topBar = {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
            BackTopBar("Private", nav::back, actions = {
                IconButton(onClick = { refresh() }) { Icon(Icons.Rounded.Refresh, "Refresh") }
            })
            PrimaryTabRow(tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text(localized(alochat.app.R.string.posts)) })
                Tab(tab == 1, { tab = 1 }, text = { Text(localized(alochat.app.R.string.videos)) })
            }
        }
    }) { pad ->
        val d = data
        alochat.core.ui.RefreshBox(refreshing, { refresh() }, Modifier.swipeTabs(tab, 2) { tab = it }, indicatorTop = pad.calculateTopPadding()) {
            when {
                d == null && error != null -> alochat.core.ui.ScrollFill(Modifier.padding(pad)) { ErrorBox(error!!) { refresh() } }
                d == null -> LoadingBox(Modifier.padding(pad))
                tab == 0 && d.posts.isEmpty() || tab == 1 && d.clips.isEmpty() -> alochat.core.ui.ScrollFill(Modifier.padding(pad)) {
                    MessageBox(Icons.Rounded.VisibilityOff, if (tab == 0) "No private posts" else "No private videos", text = "Private posts and videos are only visible to you")
                }
                tab == 0 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 32.dp)) {
                    items(d.posts, key = { it.id }) { post ->
                        LivePostCard(post, nav, onDeleted = { scope.launch { load() } })
                        alochat.core.ui.TextAction("Show on profile", {
                            scope.act(snack) { app.api.delete<Ok>("/posts/${post.id}/archive"); load(); snack.showSnackbar(localized(alochat.app.R.string.shown_on_profile)) }
                        }, Modifier.padding(start = 12.dp))
                        androidx.compose.material3.HorizontalDivider()
                    }
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 32.dp)) {
                    items(d.clips, key = { it.id }) { c ->
                        ListItem(
                            leadingContent = {
                                Box(Modifier.size(56.dp, 80.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                                    c.media.firstOrNull { !it.expired }?.url?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                                }
                            },
                            headlineContent = { Text(c.caption.ifBlank { if (c.kind == "video") "Video" else "Photos" }, maxLines = 2) },
                            trailingContent = {
                                alochat.core.ui.TextAction("Show on profile", {
                                    scope.act(snack) { app.api.delete<Ok>("/clips/${c.id}/archive"); load(); snack.showSnackbar(localized(alochat.app.R.string.shown_on_profile)) }
                                })
                            },
                            modifier = Modifier.clickable { nav.clip(c.id) },
                        )
                    }
                }
            }
        }
    }
}

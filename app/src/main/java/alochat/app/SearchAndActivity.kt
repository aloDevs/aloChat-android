package alochat.app

import alochat.core.ui.swipeTabs
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import alochat.core.ui.LocalSnack
import alochat.core.ui.act

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import alochat.core.AppNotification
import alochat.core.JsonX
import alochat.core.Ok
import alochat.core.UserBrief
import alochat.core.name
import alochat.core.relativeTime
import alochat.core.type
import alochat.core.ui.Avatar
import alochat.core.ui.LoadingBox
import alochat.core.ui.MessageBox

// ---------- search ----------

class SearchVm(private val app: AloApp) : ViewModel() {
    var query by mutableStateOf("")
    val users = mutableStateListOf<UserBrief>()
    val chats = mutableStateListOf<alochat.core.ChatBrief>()
    val everyone = mutableStateListOf<UserBrief>()
    var everyoneEnd by mutableStateOf(false)
    private var loadingAll = false

    init { moreEveryone() }

    fun moreEveryone() {
        if (everyoneEnd || loadingAll) return
        loadingAll = true
        viewModelScope.launch {
            runCatching { app.api.get<List<UserBrief>>("/users?offset=${everyone.size}") }.onSuccess {
                everyone.addAll(it.filter { u -> everyone.none { x -> x.id == u.id } }); everyoneEnd = it.size < 50
            }.onFailure { everyoneEnd = true }
            loadingAll = false
        }
    }
    var searched by mutableStateOf(false)
    private var job: Job? = null

    /** Before typing: public groups and channels, biggest first. */
    val publicGroups = mutableStateListOf<alochat.core.ChatBrief>()
    val publicChannels = mutableStateListOf<alochat.core.ChatBrief>()
    var publicLoaded by mutableStateOf(false)

    fun loadPublic() {
        if (publicLoaded) return
        publicLoaded = true
        viewModelScope.launch {
            runCatching { app.api.get<List<alochat.core.ChatBrief>>("/public-chats?kind=group") }.onSuccess { publicGroups.clear(); publicGroups.addAll(it) }
            runCatching { app.api.get<List<alochat.core.ChatBrief>>("/public-chats?kind=channel") }.onSuccess { publicChannels.clear(); publicChannels.addAll(it) }
        }
    }
    var postsVm: PostListVm? by mutableStateOf(null)

    fun onQuery(q: String) {
        query = q
        job?.cancel()
        val term = q.trim()
        if (term.isEmpty()) {
            users.clear(); chats.clear(); searched = false; postsVm = null
            return
        }
        job = viewModelScope.launch {
            delay(300)
            val enc = android.net.Uri.encode(term)
            runCatching { app.api.get<List<UserBrief>>("/search/users?q=$enc") }.onSuccess {
                users.clear(); users.addAll(it)
            }
            runCatching { app.api.get<List<alochat.core.ChatBrief>>("/search/chats?q=$enc") }.onSuccess {
                chats.clear(); chats.addAll(it)
            }
            postsVm?.viewModelScope?.cancel()
            postsVm = PostListVm(app, FeedKind.Other) { last, _ -> app.api.get(cursor("/search/posts?q=$enc", last)) }
            searched = true
        }
    }
}

@Composable
fun SearchScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val vm: SearchVm = viewModel { SearchVm(app) }
    // Accounts / Groups / Channels / Posts, right away; swipe between them
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(tab) { if (tab == 1 || tab == 2) vm.loadPublic() }
    Scaffold(
        topBar = {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                TopAppBar(title = {
                    TextField(
                        value = vm.query,
                        onValueChange = vm::onQuery,
                        placeholder = { Text(localized(alochat.app.R.string.search_alochat)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = {
                            if (vm.query.isNotEmpty()) IconButton(onClick = { vm.onQuery("") }) { Icon(Icons.Rounded.Close, "Clear") }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(end = 16.dp),
                    )
                })
                PrimaryTabRow(selectedTabIndex = tab) {
                    listOf("Accounts", "Groups", "Channels", "Posts").forEachIndexed { i, l -> Tab(tab == i, { tab = i }, text = { Text(l, maxLines = 1) }) }
                }
            }
        },
    ) { pad ->
        val posts = vm.postsVm
        val listPad = PaddingValues(top = pad.calculateTopPadding(), bottom = 96.dp)
        Box(Modifier.fillMaxSize().swipeTabs(tab, 4) { tab = it }) {
            when (tab) {
                0 -> when {
                    !vm.searched -> LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad) {
                        items(vm.everyone, key = { it.id }) { u ->
                            if (u === vm.everyone.lastOrNull()) LaunchedEffect(u.id) { vm.moreEveryone() }
                            UserRow(u) { nav.profile(u.id) }
                        }
                    }
                    vm.users.isEmpty() -> MessageBox(Icons.Rounded.SearchOff, "No accounts found", Modifier.padding(pad).fillMaxSize())
                    else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad) {
                        items(vm.users, key = { it.id }) { u -> UserRow(u) { nav.profile(u.id) } }
                    }
                }
                1, 2 -> {
                    val channel = tab == 2
                    val list = if (vm.searched) vm.chats.filter { it.channel == channel } else if (channel) vm.publicChannels else vm.publicGroups
                    if (list.isEmpty()) MessageBox(
                        Icons.Rounded.SearchOff,
                        if (vm.searched) (if (channel) "No channels found" else "No groups found") else (if (channel) "No public channels yet" else "No public groups yet"),
                        Modifier.padding(pad).fillMaxSize(),
                    ) else LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad) {
                        items(list, key = { it.id }) { c ->
                            androidx.compose.material3.ListItem(
                                leadingContent = { ChatAvatar(c.avatar, c.channel, 44.dp) },
                                headlineContent = { alochat.core.ui.VerifiedTitle(c.title, c.verified, style = MaterialTheme.typography.bodyLarge) },
                                supportingContent = { Text(listOfNotNull(c.handle?.let { "@$it" }, alochat.core.memberLabel(c.memberCount, c.channel)).joinToString(" · ")) },
                                modifier = Modifier.clickable { nav.room(c.id) },
                            )
                        }
                    }
                }
                else -> if (posts == null) MessageBox(Icons.Rounded.Search, "Type to search posts", Modifier.padding(pad).fillMaxSize())
                else PostFeed(posts, nav, Modifier.padding(top = pad.calculateTopPadding())) {
                    MessageBox(Icons.Rounded.SearchOff, "No posts found", Modifier.fillMaxWidth().padding(top = 48.dp))
                }
            }
        }
    }
}
// ---------- activity ----------

class ActivityVm(private val app: AloApp) : ViewModel() {
    val items = mutableStateListOf<AppNotification>()
    var loaded by mutableStateOf(false)
    var refreshing by mutableStateOf(false)
    var end by mutableStateOf(false)

    init {
        load()
        viewModelScope.launch {
            app.realtime.events.collect { ev ->
                if (ev.type == "notification") {
                    val n = JsonX.decodeFromJsonElement(AppNotification.serializer(), ev["notification"]!!)
                    if (items.none { it.id == n.id }) items.add(0, n)
                }
                if (ev.type == "notifications.read") markLocalRead()
            }
        }
    }

    fun load(pull: Boolean = false) {
        refreshing = pull
        viewModelScope.launch {
            runCatching { app.api.get<List<AppNotification>>("/me/notifications") }.onSuccess {
                items.clear(); items.addAll(it); end = it.size < 30
            }
            loaded = true
            refreshing = false
            runCatching { app.api.post<Ok>("/me/notifications/read") }
        }
    }

    private fun markLocalRead() {
        for (i in items.indices) if (!items[i].read) items[i] = items[i].copy(read = true)
    }

    /** Called when the user leaves the screen: everything shown is now read, here and on other devices. */
    fun markSeen() {
        if (items.none { !it.read }) return
        markLocalRead()
        app.scope.launch { runCatching { app.api.post<Ok>("/me/notifications/read") } }
    }

    fun more() {
        if (end || items.isEmpty()) return
        viewModelScope.launch {
            runCatching { app.api.get<List<AppNotification>>("/me/notifications?before=${items.last().id}") }.onSuccess {
                items.addAll(it); end = it.size < 30
            }
        }
    }
}

fun isSystemNotice(n: AppNotification) = n.type == "system" || n.type == "ticket"

fun notificationText(n: AppNotification): String = when (n.type) {
    "like" -> if (n.clipId != null) "liked your video" else "liked your post"
    "comment" -> "commented: ${n.text ?: ""}"
    "follow" -> "followed you"
    "follow_request" -> "requested to follow you"
    "mention" -> "mentioned you: ${n.text ?: ""}"
    "reply" -> "replied: ${n.text ?: ""}"
    "follow_accept" -> "accepted your follow request"
    "ticket" -> "Support replied: ${n.text ?: ""}"
    "system" -> n.text ?: ""
    "gift" -> "sent you a gift: ${n.text ?: ""}"
    "sparks" -> "sent you ✦ ${n.text ?: ""}"
    "story_like" -> "liked your story"
    else -> ""
}

@Composable
fun ActivityScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val vm: ActivityVm = viewModel { ActivityVm(app) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var requests by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(Unit, vm.refreshing) {
        if (!vm.refreshing) runCatching { app.api.get<List<alochat.core.FollowRequestUser>>("/me/follow-requests") }.onSuccess { requests = it.size }
    }
    LaunchedEffect(Unit) { if (vm.loaded) vm.load() }
    val ctxN = LocalContext.current
    LaunchedEffect(Unit) { Notifs.clearActivity(ctxN) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { vm.markSeen() } }
    // everything from aloChat itself (moderation, appeals, support replies, account) lives only in System
    val shown = vm.items.filter { isSystemNotice(it) == (tab == 1) }
    Scaffold(topBar = {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
            TopAppBar(title = { Text(localized(alochat.app.R.string.activity)) }, actions = {
                androidx.compose.material3.IconButton(onClick = { vm.load(pull = true) }) { Icon(Icons.Rounded.Refresh, "Refresh") }
            })
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text(localized(alochat.app.R.string.activity)) })
                Tab(tab == 1, { tab = 1 }, text = { Text(localized(alochat.app.R.string.system)) })
            }
        }
    }) { pad ->
        alochat.core.ui.RefreshBox(vm.refreshing, { vm.load(pull = true) }, Modifier.padding(top = pad.calculateTopPadding()).swipeTabs(tab, 2) { tab = it }) {
            when {
                !vm.loaded -> LoadingBox()
                shown.isEmpty() && (tab == 1 || requests == 0) -> alochat.core.ui.ScrollFill {
                    MessageBox(Icons.Outlined.NotificationsNone, if (tab == 1) "No system notifications" else "Nothing here yet")
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                    if (tab == 0 && requests > 0) {
                        item {
                            ListItem(
                                leadingContent = { Icon(Icons.Rounded.PersonAdd, null) },
                                headlineContent = { Text(localized(alochat.app.R.string.follow_requests)) },
                                trailingContent = { androidx.compose.material3.Badge { Text("$requests") } },
                                modifier = Modifier.clickable(onClick = nav::followRequests),
                            )
                        }
                    }
                    items(shown, key = { it.id }) { n ->
                        if (n === vm.items.lastOrNull()) LaunchedEffect(n.id) { vm.more() }
                        NotificationRow(n) {
                            when {
                                n.type == "system" -> nav.notice(n)
                                n.type == "follow_request" -> nav.followRequests()
                                n.type == "gift" -> nav.myGifts()
                                n.type == "sparks" -> nav.wallet()
                                n.type == "story_like" -> app.store.me.value?.id?.let(nav::stories)
                                n.ticketId != null -> nav.ticket(n.ticketId!!)
                                n.chatId != null -> nav.room(n.chatId!!)
                                n.clipId != null -> nav.clip(n.clipId!!)
                                n.postId != null -> nav.post(n.postId!!)
                                n.actor != null -> nav.profile(n.actor!!.id)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(n: AppNotification, onClick: () -> Unit) {
    val (icon, tint) = typeIcon(n.type)
    ListItem(
        leadingContent = {
            Box {
                if (n.actor != null) Avatar(n.actor!!.avatar, 44.dp)
                else Surface(
                    shape = CircleShape,
                    color = if (n.strike) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(44.dp),
                ) { Icon(if (n.type == "system") Icons.Rounded.Gavel else Icons.Rounded.SupportAgent, null, Modifier.padding(10.dp)) }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.align(Alignment.BottomEnd).size(20.dp),
                ) { Icon(icon, null, tint = tint, modifier = Modifier.padding(3.dp)) }
            }
        },
        headlineContent = {
            val badgeColor = MaterialTheme.colorScheme.primary
            Text(
                buildAnnotatedString {
                    if (n.actor != null) {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(n.actor!!.name()) }
                        if (n.actor!!.verified) { append(" "); appendInlineContent("verified", "✓") }
                        append(" ")
                    }
                    append(notificationText(n))
                },
                inlineContent = mapOf(
                    "verified" to androidx.compose.foundation.text.InlineTextContent(
                        androidx.compose.ui.text.Placeholder(16.sp, 16.sp, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter)
                    ) { Icon(Icons.Rounded.Verified, "Verified", tint = badgeColor) }
                ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = { Text(relativeTime(n.createdAt)) },
        colors = if (!n.read) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) else ListItemDefaults.colors(),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun typeIcon(type: String): Pair<ImageVector, Color> = when (type) {
    "like", "story_like" -> Icons.Rounded.Favorite to MaterialTheme.colorScheme.tertiary
    "comment", "reply", "mention" -> Icons.Outlined.ChatBubbleOutline to MaterialTheme.colorScheme.primary
    "follow", "follow_request", "follow_accept" -> Icons.Rounded.PersonAdd to MaterialTheme.colorScheme.primary
    "system" -> Icons.Rounded.Gavel to MaterialTheme.colorScheme.error
    "gift" -> Icons.Rounded.CardGiftcard to MaterialTheme.colorScheme.tertiary
    "sparks" -> Icons.Rounded.CardGiftcard to MaterialTheme.colorScheme.primary
    else -> Icons.Rounded.SupportAgent to MaterialTheme.colorScheme.secondary
}

@Composable
fun FollowRequestsScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val items = androidx.compose.runtime.remember { mutableStateListOf<alochat.core.FollowRequestUser>() }
    var loaded by androidx.compose.runtime.remember { mutableStateOf(false) }
    suspend fun load() {
        runCatching { app.api.get<List<alochat.core.FollowRequestUser>>("/me/follow-requests") }.onSuccess { items.clear(); items.addAll(it) }
        loaded = true
    }
    LaunchedEffect(Unit) { load() }
    alochat.core.ui.AutoRefresh(15_000) { load() }
    Scaffold(topBar = { BackTopBar("Follow requests", nav::back) }) { pad ->
        when {
            !loaded -> LoadingBox(Modifier.padding(pad))
            items.isEmpty() -> MessageBox(Icons.Rounded.PersonAdd, "No requests", Modifier.padding(pad).fillMaxSize())
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
                items(items, key = { it.id }) { r ->
                    UserRow(r.brief(), trailing = {
                        androidx.compose.foundation.layout.Row {
                            alochat.core.ui.TextAction("Decline", { scope.act(snack) { app.api.delete<Ok>("/me/follow-requests/${r.id}"); items.remove(r) } })
                            androidx.compose.material3.Button(
                                onClick = { scope.act(snack) { app.api.post<Ok>("/me/follow-requests/${r.id}/approve"); items.remove(r) } },
                                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                            ) { Text(localized(alochat.app.R.string.approve)) }
                        }
                    }) { nav.profile(r.id) }
                }
            }
        }
    }
}
package alochat.app

import alochat.core.ui.swipeTabs
import androidx.core.net.toUri
import alochat.core.ui.LocalSnack
import alochat.core.ui.userMessage

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Key
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.key
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import alochat.core.Release
import alochat.core.bytes
import alochat.core.type
import alochat.core.ui.MessageBox
import alochat.core.ui.AloTheme

/** Applies the "App scale" setting: everything (sizes and text) is zoomed together. */
/** The font picked in Experimental settings, or null for Google Sans Flex (also when the file is broken). */
@Composable
private fun customFont(): androidx.compose.ui.text.font.FontFamily? {
    val app = LocalContext.current.xd
    val s by app.prefs.state.collectAsState()
    return remember(s.fontName, s.fontStamp) {
        val f = app.prefs.fontFile
        if (s.fontName == null || !f.exists()) null
        else runCatching { androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(f)) }.getOrNull()
    }
}

@Composable
private fun AppScale(content: @Composable () -> Unit) {
    val scale = LocalContext.current.xd.prefs.state.observed().scale
    val d = androidx.compose.ui.platform.LocalDensity.current
    CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * scale, d.fontScale),
        content = content,
    )
}

// ---------- routes ----------
@Serializable object HomeR
@Serializable object SearchR
@Serializable object ChatsR
@Serializable object ActivityR
@Serializable object MeR
@Serializable data class PostR(val id: Long)
@Serializable data class ProfileR(val id: Long)
@Serializable data class HandleR(val handle: String)
@Serializable data class FollowsR(val id: Long, val followers: Boolean)
@Serializable data class ChatR(val id: Long)
@Serializable data class ChatWithR(val uid: Long)
@Serializable object ComposeR
@Serializable object EditProfileR
@Serializable object SettingsR
@Serializable object SessionsR
@Serializable object PasswordR
@Serializable object TicketsR
@Serializable data class TicketR(val id: Long)
@Serializable object NewTicketR
@Serializable data class ClipR(val id: Long)
@Serializable data class UserClipsR(val uid: Long, val startId: Long, val liked: Boolean)
@Serializable data class CameraR(val photo: Boolean = false, val story: Boolean = false)
@Serializable data class EditorR(val path: String, val soundId: Long = 0, val offset: Long = 0, val story: Boolean = false)
@Serializable object PhotoClipR
@Serializable object FollowRequestsR
@Serializable object StatusR
@Serializable object MyReportsR
@Serializable object ExperimentalR
@Serializable object CreateTab
@Serializable object MusicR
@Serializable data class LiveR(val uid: Long)
@Serializable object GoLiveR
@Serializable data class StoriesR(val authorId: Long)
@Serializable data class TagR(val tag: String)
@Serializable object BlocksR
@Serializable object ArchiveR
@Serializable object YourActivityR
@Serializable object ServiceR
@Serializable object CallR
@Serializable data class TextModeR(val story: Boolean)
@Serializable object WalletR
@Serializable data class RoomR(val id: Long)
@Serializable data class RoomInfoR(val id: Long)
@Serializable data class CommentsR(val postId: Long)
@Serializable data class NewChatR(val kind: String)
@Serializable data class JoinR(val code: String)
@Serializable data class GiftsR(val uid: Long)
@Serializable data class NoticeR(val id: Long, val text: String, val strike: Boolean, val date: String)

interface Nav {
    fun back()
    fun post(id: Long) {}
    fun profile(id: Long) {}
    fun handle(h: String) {}
    fun follows(id: Long, followers: Boolean) {}
    fun chat(id: Long) {}
    fun chatWith(uid: Long) {}
    fun replaceWithChat(id: Long) {}
    fun compose() {}
    fun editProfile() {}
    fun settings() {}
    fun sessions() {}
    fun changePassword() {}
    fun tickets() {}
    fun ticket(id: Long) {}
    fun newTicket() {}
    fun replaceWithTicket(id: Long) {}
    fun clip(id: Long) {}
    /** Full-screen player over a person's videos (or their liked ones), opened at [startId]. */
    fun userClips(uid: Long, startId: Long, liked: Boolean) {}
    fun camera() {}
    fun editor(path: String, soundId: Long = 0, offset: Long = 0, story: Boolean = false) {}
    fun stories(authorId: Long) {}
    fun storyCamera() {}
    fun tag(tag: String) {}
    fun blocks() {}
    fun archive() {}
    fun yourActivity() {}
    fun service() {}
    fun call() {}
    fun textMode(story: Boolean) {}
    fun wallet() {}
    fun room(id: Long) {}
    fun roomInfo(id: Long) {}
    fun comments(postId: Long) {}
    fun newChat(kind: String) {}
    fun replaceWithRoom(id: Long) {}
    fun joinInvite(code: String) {}
    fun myGifts() {}
    fun photoClip() {}
    fun backToHome() {}
    fun followRequests() {}
    fun accountStatus() {}
    fun myReports() {}
    fun experimental() {}
    fun search() {}
    fun cameraPhoto() {}
    fun music() {}
    fun live(uid: Long) {}
    fun goLive() {}
    fun notice(n: alochat.core.AppNotification) {}
}

private class NavImpl(private val nc: NavHostController, private val meId: () -> Long?) : Nav {
    override fun back() { nc.popBackStack() }
    override fun post(id: Long) = nc.navigate(PostR(id))
    override fun profile(id: Long) = if (id == meId()) nc.navigate(MeR) { launchSingleTop = true } else nc.navigate(ProfileR(id))
    override fun handle(h: String) = nc.navigate(HandleR(h))
    override fun follows(id: Long, followers: Boolean) = nc.navigate(FollowsR(id, followers))
    override fun chat(id: Long) = nc.navigate(ChatR(id))
    override fun chatWith(uid: Long) = nc.navigate(ChatWithR(uid))
    override fun replaceWithChat(id: Long) = nc.navigate(ChatR(id)) { popUpTo<ChatWithR> { inclusive = true } }
    override fun compose() = nc.navigate(ComposeR)
    override fun editProfile() = nc.navigate(EditProfileR)
    override fun settings() = nc.navigate(SettingsR)
    override fun sessions() = nc.navigate(SessionsR)
    override fun changePassword() = nc.navigate(PasswordR)
    override fun tickets() = nc.navigate(TicketsR)
    override fun ticket(id: Long) = nc.navigate(TicketR(id))
    override fun newTicket() = nc.navigate(NewTicketR)
    override fun replaceWithTicket(id: Long) = nc.navigate(TicketR(id)) { popUpTo<NewTicketR> { inclusive = true } }
    override fun clip(id: Long) = nc.navigate(ClipR(id))
    override fun userClips(uid: Long, startId: Long, liked: Boolean) = nc.navigate(UserClipsR(uid, startId, liked))
    override fun camera() = nc.navigate(CameraR(false))
    override fun cameraPhoto() = nc.navigate(CameraR(true))
    override fun editor(path: String, soundId: Long, offset: Long, story: Boolean) = nc.navigate(EditorR(path, soundId, offset, story))
    override fun stories(authorId: Long) = nc.navigate(StoriesR(authorId))
    override fun storyCamera() = nc.navigate(CameraR(photo = true, story = true))
    override fun tag(tag: String) = nc.navigate(TagR(tag))
    override fun blocks() = nc.navigate(BlocksR)
    override fun archive() = nc.navigate(ArchiveR)
    override fun yourActivity() = nc.navigate(YourActivityR)
    override fun service() = nc.navigate(ServiceR) { launchSingleTop = true }
    override fun call() = nc.navigate(CallR) { launchSingleTop = true }
    override fun textMode(story: Boolean) = nc.navigate(TextModeR(story)) { popUpTo<CameraR> { inclusive = true } }
    override fun wallet() = nc.navigate(WalletR)
    override fun room(id: Long) = nc.navigate(RoomR(id))
    override fun roomInfo(id: Long) = nc.navigate(RoomInfoR(id))
    override fun comments(postId: Long) = nc.navigate(CommentsR(postId))
    override fun newChat(kind: String) = nc.navigate(NewChatR(kind))
    // only the last popUpTo in a builder counts — pick the screen that is actually on top
    override fun replaceWithRoom(id: Long) {
        val fromJoin = nc.currentBackStackEntry?.destination?.hasRoute(JoinR::class) == true
        nc.navigate(RoomR(id)) {
            if (fromJoin) popUpTo<JoinR> { inclusive = true } else popUpTo<NewChatR> { inclusive = true }
            launchSingleTop = true
        }
    }
    override fun joinInvite(code: String) = nc.navigate(JoinR(code))
    override fun myGifts() { meId()?.let { nc.navigate(GiftsR(it)) } }
    override fun photoClip() {
        if (!nc.popBackStack<PhotoClipR>(inclusive = false)) nc.navigate(PhotoClipR) { popUpTo<CameraR> { inclusive = true } }
    }
    override fun backToHome() { nc.popBackStack<HomeR>(inclusive = false) }
    override fun followRequests() = nc.navigate(FollowRequestsR)
    override fun accountStatus() = nc.navigate(StatusR)
    override fun myReports() = nc.navigate(MyReportsR)
    override fun experimental() = nc.navigate(ExperimentalR)
    override fun search() = nc.navigate(SearchR)
    override fun music() = nc.navigate(MusicR) { launchSingleTop = true }
    override fun live(uid: Long) = nc.navigate(LiveR(uid)) { launchSingleTop = true }
    override fun goLive() = nc.navigate(GoLiveR) { launchSingleTop = true }
    override fun notice(n: alochat.core.AppNotification) = nc.navigate(NoticeR(n.id, n.text ?: "", n.strike, n.createdAt))
}

object UpdateState {
    val available = MutableStateFlow<Release?>(null)
}

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_INTERNAL_NAV_TOKEN = "alochat.internal_navigation_token"
    }

    private val pendingNav = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent { AloTheme(customFont()) { AppScale { AloTextMenuHost { Root(pendingNav) } } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val app = applicationContext as AloApp
        val trustedNav = intent.getStringExtra(EXTRA_INTERNAL_NAV_TOKEN)
            ?.takeIf { it == app.internalNavigationToken }
            ?.let { intent.getStringExtra("nav") }
        trustedNav?.let { raw ->
            var nav = raw
            if (raw.startsWith("acct:")) {
                val acc = raw.substringAfter("acct:").substringBefore(";").toLongOrNull()
                nav = raw.substringAfter(";", "")
                if (acc != null && acc != app.store.me.value?.id) app.account.switchTo(acc)
            }
            pendingNav.value = nav.ifBlank { null }
            return
        }
        val uri = intent.data ?: return
        val seg = uri.pathSegments
        if (seg.size >= 2) {
            when (seg[0]) {
                "p" -> seg[1].toLongOrNull()?.let { pendingNav.value = "post:$it" }
                "u" -> pendingNav.value = "handle:${seg[1]}"
                "v" -> seg[1].toLongOrNull()?.let { pendingNav.value = "clip:$it" }
                "c" -> pendingNav.value = "handle:${seg[1]}"
                "j" -> pendingNav.value = "invite:${seg[1]}"
            }
        }
    }
}

@Composable
private fun Root(pendingNav: MutableStateFlow<String?>) {
    val app = LocalContext.current.xd
    val me by app.store.me.collectAsState()
    val code by app.pendingRecoveryCode.collectAsState()
    val snack = remember { SnackbarHostState() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val ctx = LocalContext.current

    val active = me != null && me?.ban?.banned == false
    LaunchedEffect(active) {
        if (active) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            app.startRealtime()
            app.account.refreshMe()
            app.account.reportDevice()
        }
    }

    val adding by app.addingAccount.collectAsState()
    // E2E key self-check: the device key must match the account's public key.
    var keyPrompt by remember { mutableStateOf(false) }
    LaunchedEffect(me?.id, me?.publicKey, active) {
        keyPrompt = active && !app.account.keysOk()
    }

    // every media viewer (posts, chats, stories, avatars) can save to the gallery
    val saveScope = rememberCoroutineScope()
    val saver: (alochat.core.ui.ViewerItem) -> Unit = remember {
        { item ->
            saveScope.launch {
                runCatching {
                val m = item.model
                val src: Any? = if (m is String && m.startsWith("file:")) java.io.File(m.toUri().path!!) else m
                val kind = when {
                    item.isVideo -> "video"
                    src.toString().substringBefore('?').endsWith(".gif", ignoreCase = true) -> "gif"
                    else -> "image"
                }
                SaveMedia.save(app, ctx, src, kind, item.author ?: "aloChat")
                }.onSuccess { snack.showSnackbar(localized(alochat.app.R.string.saved_to_gallery)) }.onFailure { snack.showSnackbar(it.userMessage()) }
            }
        }
    }
    CompositionLocalProvider(LocalSnack provides snack, alochat.core.ui.LocalMediaSaver provides saver) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val m = me
            when {
                m == null -> AuthFlow()
                adding -> AuthFlow(onCancel = { app.addingAccount.value = false })
                code != null -> RecoveryCodeScreen(code!!) { app.pendingRecoveryCode.value = null }
                m.ban.banned -> BanScreen(m)
                else -> key(m.id) {
                    // fresh ViewModels and back stack per account
                    val owner = remember {
                        object : androidx.lifecycle.ViewModelStoreOwner {
                            override val viewModelStore = androidx.lifecycle.ViewModelStore()
                        }
                    }
                    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { owner.viewModelStore.clear() } }
                    CompositionLocalProvider(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides owner) {
                        MainNav(pendingNav)
                    }
                }
            }
            val toast by app.toast.collectAsState()
            LaunchedEffect(toast) { toast?.let { snack.showSnackbar(it); app.toast.value = null } }
            val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            SnackbarHost(
                snack,
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(bottom = if (imeOpen) 68.dp else 88.dp),
            )
            if (active && !adding) UpdateDialog()
            if (keyPrompt && !adding && code == null) KeyUnlockDialog(onDone = { keyPrompt = false })
            // Old usernames that break the rules: ask on every launch until changed.
            var usernameAsked by remember(me?.id) { mutableStateOf(false) }
            if (active && !adding && code == null && !keyPrompt && me?.usernameInvalid == true && !usernameAsked) {
                UsernameFixDialog(onDone = { usernameAsked = true })
            }
        }
    }
}

@Composable
private fun KeyUnlockDialog(onDone: () -> Unit) {
    val app = LocalContext.current.xd
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var fallback by remember { mutableStateOf("") }
    var needFallback by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        icon = { Icon(Icons.Rounded.Key, null) },
        title = { Text(localized(alochat.app.R.string.unlock_messages)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(localized(alochat.app.R.string.enter_your_current_password_to_restore_the_encryption_key_on_this_device))
                PasswordField(password, { password = it }, "Current password")
                if (needFallback) {
                    OutlinedTextField(
                        value = fallback,
                        onValueChange = { fallback = it },
                        label = { Text(localized(alochat.app.R.string.old_password_or_recovery_code)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    TextButton(onClick = { needFallback = true }) {
                        Text(localized(alochat.app.R.string.changed_password_use_recovery_code_or_old_password))
                    }
                }
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            app.account.unlockKeys(password, fallback.takeIf { needFallback })
                            onDone()
                        } catch (e: Exception) {
                            val msg = e.userMessage()
                            error = msg
                            if ("older password" in msg) needFallback = true
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = password.isNotEmpty() && !busy,
                shapes = ButtonDefaults.shapes(),
            ) { Text(localized(alochat.app.R.string.unlock)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(localized(alochat.app.R.string.later)) } },
    )
}

@Composable
private fun AccountSwitcher(onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val accounts by app.store.accounts.collectAsState()
    val me by app.store.me.collectAsState()
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(localized(alochat.app.R.string.accounts), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        accounts.forEach { a ->
            androidx.compose.material3.ListItem(
                leadingContent = { alochat.core.ui.Avatar(a.me.avatar, 40.dp) },
                headlineContent = { alochat.core.ui.UserName(a.me.brief()) },
                supportingContent = { Text("@${a.me.handle}") },
                trailingContent = { if (a.id == me?.id) Icon(Icons.Rounded.Check, "Current", tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.clickable {
                    onDismiss()
                    if (a.id != me?.id) app.account.switchTo(a.id)
                },
            )
        }
        if (accounts.size < alochat.core.SessionStore.MAX) {
            androidx.compose.material3.ListItem(
                leadingContent = { Icon(Icons.Rounded.PersonAdd, null) },
                headlineContent = { Text(localized(alochat.app.R.string.add_account)) },
                modifier = Modifier.clickable { onDismiss(); app.addingAccount.value = true },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CreateSheet(nav: Nav, onDismiss: () -> Unit) {
    val flags by LocalContext.current.xd.flags.collectAsState()
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(localized(alochat.app.R.string.create), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        listOf(
            Triple("Post", Icons.Rounded.Edit) { nav.compose() },
            Triple("Video", Icons.Rounded.Videocam) { nav.camera() },
            Triple("Photos", Icons.Rounded.PhotoLibrary) { nav.photoClip() },
            Triple("Story", Icons.Rounded.AddCircle) { nav.storyCamera() },
            Triple("Live", Icons.Rounded.LiveTv) { nav.goLive() },
        ).filter { (label, _, _) ->
            // features switched off in the admin app
            when (label) { "Post" -> flags.posts; "Story" -> flags.stories; "Live" -> flags.streams; else -> flags.videos }
        }.forEach { (label, icon, go) ->
            androidx.compose.material3.ListItem(
                leadingContent = { Icon(icon, null) },
                headlineContent = { Text(label) },
                modifier = Modifier.clickable { onDismiss(); go() },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

private data class TopTab(val route: Any, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

@Composable
private fun MainNav(pendingNav: MutableStateFlow<String?>) {
    val app = LocalContext.current.xd
    val nc = rememberNavController()
    val nav: Nav = remember(nc) { NavImpl(nc) { app.store.me.value?.id } }
    val entry by nc.currentBackStackEntryAsState()
    val dest = entry?.destination
    val tabs = remember {
        listOf(
            TopTab(HomeR, "Home", Icons.Outlined.Home, Icons.Rounded.Home),
            TopTab(ChatsR, "Messages", Icons.AutoMirrored.Outlined.Chat, Icons.AutoMirrored.Rounded.Chat),
            TopTab(CreateTab, "Create", Icons.Rounded.Add, Icons.Rounded.Add),
            TopTab(ActivityR, "Activity", Icons.Outlined.Notifications, Icons.Rounded.Notifications),
            TopTab(MeR, "Profile", Icons.Outlined.Person, Icons.Rounded.Person),
        )
    }
    val fullScreen = listOf(LiveR::class, GoLiveR::class, RoomR::class, RoomInfoR::class, CommentsR::class, TextModeR::class, ChatR::class, CameraR::class, EditorR::class, ClipR::class, ComposeR::class, PhotoClipR::class, StoriesR::class, PostR::class)
    val showBar = dest != null && fullScreen.none { dest.hasRoute(it) }
    var homeTick by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var switching by remember { mutableStateOf(false) }
    if (creating) CreateSheet(nav) { creating = false }
    if (switching) AccountSwitcher { switching = false }

    // an incoming call (or one started from a chat) opens the call screen
    val callState = LocalContext.current.xd.calls.state
    LaunchedEffect(callState) { if (callState == CallState.Incoming || callState == CallState.Outgoing) nav.call() }
    val pending by pendingNav.collectAsState()
    LaunchedEffect(pending) {
        val p = pending ?: return@LaunchedEffect
        pendingNav.value = null
        val (kind, value) = p.split(":", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        when (kind) {
            "post" -> value.toLongOrNull()?.let(nav::post)
            "chat" -> value.toLongOrNull()?.let(nav::chat)
            "user" -> value.toLongOrNull()?.let(nav::profile)
            "ticket" -> value.toLongOrNull()?.let(nav::ticket)
            "clip" -> value.toLongOrNull()?.let(nav::clip)
            "music" -> nav.music()
            "live" -> value.toLongOrNull()?.let(nav::live)
            "golive" -> nav.goLive()
            "handle" -> nav.handle(value)
            "room" -> value.toLongOrNull()?.let(nav::room)
            "invite" -> nav.joinInvite(value)
            "service" -> nav.service()
            "call" -> nav.call()
            "notice" -> value.toLongOrNull()?.let { nav.notice(alochat.core.AppNotification(id = it, type = "system", createdAt = "")) }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            Column {
            MiniPlayer()
            if (showBar) {
                NavigationBar {
                    tabs.forEach { t ->
                        val selected = dest?.hasRoute(t.route::class) == true
                        if (t.route == CreateTab) {
                            NavigationBarItem(
                                selected = false,
                                onClick = { creating = true },
                                icon = {
                                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primary) {
                                        Icon(Icons.Rounded.Add, "Create", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
                                    }
                                },
                            )
                            return@forEach
                        }
                        // Long press on Profile opens the account switcher; detected from the press state
                        // so it never swallows a normal tap.
                        val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        var longPressed by remember { mutableStateOf(false) }
                        if (t.route == MeR) {
                            LaunchedEffect(source) {
                                source.interactions.collectLatest { i ->
                                    if (i is androidx.compose.foundation.interaction.PressInteraction.Press) {
                                        longPressed = false
                                        kotlinx.coroutines.delay(450)
                                        longPressed = true
                                        switching = true
                                    }
                                }
                            }
                        }
                        NavigationBarItem(
                            selected = selected,
                            interactionSource = source,
                            onClick = {
                                if (longPressed) { longPressed = false; return@NavigationBarItem }
                                if (selected) {
                                    if (t.route == HomeR) homeTick++
                                    return@NavigationBarItem
                                }
                                // Every tap opens the tab's root screen (no stale nested screens).
                                nc.navigate(t.route) {
                                    popUpTo(nc.graph.findStartDestination().id)
                                    launchSingleTop = true
                                }
                            },
                            icon = { Icon(if (selected) t.selectedIcon else t.icon, t.label) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
            }
        },
    ) { pad ->
        val linkCtx = LocalContext.current
        CompositionLocalProvider(alochat.core.ui.LocalLinkHandler provides { type: String, value: String ->
            when (type) {
                "tag" -> nav.tag(value)
                "copy" -> linkCtx.copyText(value, "Copied")  // tap on `code` copies it
                else -> nav.handle(value)
            }
        }) {
        val tabRoutes = listOf(HomeR::class, ChatsR::class, ActivityR::class, MeR::class)
        fun androidx.navigation.NavBackStackEntry.isTab() = tabRoutes.any { destination.hasRoute(it) }
        val emphasized = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
        val enterSpec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(400, easing = emphasized)
        val fade = androidx.compose.animation.core.tween<Float>(250)
        NavHost(
            nc, startDestination = HomeR, modifier = Modifier.padding(pad).consumeWindowInsets(pad),
            // shared-axis X for drilling in/out, fade-through between tabs
            enterTransition = {
                if (initialState.isTab() && targetState.isTab()) androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 90)) +
                    androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(220, delayMillis = 90), initialScale = 0.92f)
                else androidx.compose.animation.slideInHorizontally(enterSpec) { it / 5 } + androidx.compose.animation.fadeIn(fade)
            },
            exitTransition = {
                if (initialState.isTab() && targetState.isTab()) androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90))
                else androidx.compose.animation.slideOutHorizontally(enterSpec) { -it / 5 } + androidx.compose.animation.fadeOut(fade)
            },
            popEnterTransition = {
                androidx.compose.animation.slideInHorizontally(enterSpec) { -it / 5 } + androidx.compose.animation.fadeIn(fade)
            },
            popExitTransition = {
                androidx.compose.animation.slideOutHorizontally(enterSpec) { it / 5 } + androidx.compose.animation.fadeOut(fade)
            },
        ) {
            composable<HomeR> { HomeScreen(nav, homeTick) }
            composable<SearchR> { SearchScreen(nav) }
            composable<ChatsR> { ChatsScreen(nav) }
            composable<ActivityR> { ActivityScreen(nav) }
            composable<MeR> {
                val id = currentMe()?.id
                if (id != null) ProfileScreen(id, nav, root = true)
            }
            composable<PostR> { PostScreen(it.toRoute<PostR>().id, nav) }
            composable<ProfileR> { ProfileScreen(it.toRoute<ProfileR>().id, nav, root = false) }
            composable<HandleR> { ProfileByHandleScreen(it.toRoute<HandleR>().handle, nav) }
            composable<FollowsR> { val r = it.toRoute<FollowsR>(); FollowListScreen(r.id, r.followers, nav) }
            composable<ChatR> { ChatScreen(it.toRoute<ChatR>().id, nav) }
            composable<ChatWithR> { ChatWithScreen(it.toRoute<ChatWithR>().uid, nav) }
            composable<ComposeR> { ComposeScreen(nav) }
            composable<EditProfileR> { EditProfileScreen(nav) }
            composable<SettingsR> { SettingsScreen(nav) }
            composable<SessionsR> { SessionsScreen(nav) }
            composable<PasswordR> { ChangePasswordScreen(nav) }
            composable<TicketsR> { TicketsScreen(nav) }
            composable<TicketR> { TicketScreen(it.toRoute<TicketR>().id, nav) }
            composable<NewTicketR> { NewTicketScreen(nav) }
            composable<ClipR> { ClipScreen(it.toRoute<ClipR>().id, nav) }
            composable<UserClipsR> { val r = it.toRoute<UserClipsR>(); UserClipsScreen(r.uid, r.startId, r.liked, nav) }
            composable<CameraR> { val r = it.toRoute<CameraR>(); CameraScreen(nav, r.photo, r.story) { path, s, off -> nav.editor(path, s?.id ?: 0, off, r.story) } }
            composable<EditorR> { val r = it.toRoute<EditorR>(); VideoEditorScreen(r.path, nav, r.soundId, r.offset, r.story) }
            composable<StoriesR> { StoryViewerScreen(it.toRoute<StoriesR>().authorId, nav) }
            composable<TagR> { TagScreen(it.toRoute<TagR>().tag, nav) }
            composable<BlocksR> { BlockedAccountsScreen(nav) }
            composable<ArchiveR> { ArchiveScreen(nav) }
            composable<YourActivityR> { YourActivityScreen(nav) }
            composable<ServiceR> { ServiceChatScreen(nav) }
            composable<CallR> { CallScreen(nav) }
            composable<TextModeR> { TextModeScreen(it.toRoute<TextModeR>().story, nav) }
            composable<WalletR> { WalletScreen(nav) }
            composable<RoomR> { RoomScreen(it.toRoute<RoomR>().id, nav) }
            composable<RoomInfoR> { RoomInfoScreen(it.toRoute<RoomInfoR>().id, nav) }
            composable<CommentsR> { CommentsScreen(it.toRoute<CommentsR>().postId, nav) }
            composable<NewChatR> { NewChatScreen(it.toRoute<NewChatR>().kind, nav) }
            composable<JoinR> { JoinScreen(it.toRoute<JoinR>().code, nav) }
            composable<GiftsR> { GiftsScreen(it.toRoute<GiftsR>().uid, nav) }
            composable<PhotoClipR> { PhotoClipScreen(nav) }
            composable<FollowRequestsR> { FollowRequestsScreen(nav) }
            composable<StatusR> { AccountStatusScreen(nav) }
            composable<MyReportsR> { MyReportsScreen(nav) }
            composable<ExperimentalR> { ExperimentalScreen(nav) }
            composable<MusicR> { MusicScreen(nav) }
            composable<LiveR> { LiveScreen(it.toRoute<LiveR>().uid, nav) }
            composable<GoLiveR> { GoLiveScreen(nav) }
            composable<NoticeR> { val r = it.toRoute<NoticeR>(); NoticeScreen(r.id, r.text, r.strike, r.date, nav) }
        }
        }
    }
}

@Composable
private fun HomeScreen(nav: Nav, homeTick: Int = 0) {
    val app = LocalContext.current.xd
    val all: PostListVm = viewModel(key = "feed-all") {
        PostListVm(app, FeedKind.All) { last, _ -> app.api.get(cursor("/posts?feed=all", last)) }
    }
    val following: PostListVm = viewModel(key = "feed-following") {
        PostListVm(app, FeedKind.Following) { last, _ -> app.api.get(cursor("/posts?feed=following", last)) }
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var storiesKey by remember { mutableIntStateOf(0) }
    // announcement banner from aloChat: one at a time, closing hides that one; a new one shows again
    var announcement by remember { mutableStateOf<alochat.core.Announcement?>(null) }
    var announceKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(announceKey) {
        runCatching { app.api.get<alochat.core.AnnouncementBox>("/me/announcement").announcement }
            .onSuccess { a -> announcement = a?.takeIf { it.id != app.prefs.closedAnnouncement } }
    }
    LaunchedEffect(Unit) { app.realtime.events.collect { ev -> if (ev.type == "announcement") announceKey++ } }
    // timed announcements: hide when the time is up
    LaunchedEffect(announcement?.id) {
        val end = announcement?.endsAt?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: return@LaunchedEffect
        kotlinx.coroutines.delay((end - System.currentTimeMillis()).coerceAtLeast(0))
        announcement = null
    }
    // also on return to the app (the socket may have missed the event while in the background)
    alochat.core.ui.AutoRefresh(300_000) { announceKey++ }
    // each feed keeps its own place
    val feedState = androidx.compose.foundation.lazy.rememberLazyListState()
    val followingState = androidx.compose.foundation.lazy.rememberLazyListState()
    var videosTop by remember { mutableIntStateOf(0) }
    val backScope = rememberCoroutineScope()
    // Home in the bottom bar: always All, at the very top
    LaunchedEffect(homeTick) {
        if (homeTick > 0) {
            if (tab != 0) {
                tab = 0
                androidx.compose.runtime.withFrameNanos { }
                feedState.scrollToItem(0)
            } else feedState.animateScrollToItem(0)
        }
    }
    // tapping the open tab again goes to its top
    fun pickTab(i: Int) {
        if (i != tab) { tab = i; return }
        backScope.launch {
            when (i) {
                0 -> feedState.animateScrollToItem(0)
                1 -> followingState.animateScrollToItem(0)
                else -> videosTop++
            }
        }
    }
    // Back never leaves the app from Home: Following/Videos go back to the feed, the feed scrolls to the top.
    // the banner is inserted above the stories after the feed is already shown, and the list keeps its anchor on the
    // stories, so the banner would sit just above the screen: scroll to it when the feed is at (or near) the top
    LaunchedEffect(announcement?.id) {
        if (announcement != null && feedState.firstVisibleItemIndex <= 1) {
            androidx.compose.runtime.withFrameNanos { }
            feedState.scrollToItem(0)
        }
    }
    androidx.activity.compose.BackHandler(enabled = true) {
        if (tab != 0) tab = 0 else backScope.launch { feedState.animateScrollToItem(0) }
    }
    Scaffold(
        topBar = {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                CenterAlignedTopAppBar(
                    title = { Text(localized(alochat.app.R.string.alochat), fontWeight = FontWeight.Bold) },
                    actions = { androidx.compose.material3.IconButton(onClick = nav::search) { Icon(Icons.Rounded.Search, "Search") } },
                )
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(tab == 0, { pickTab(0) }, text = { Text(localized(alochat.app.R.string.all)) })
                    Tab(tab == 1, { pickTab(1) }, text = { Text(localized(alochat.app.R.string.following)) })
                    Tab(tab == 2, { pickTab(2) }, text = { Text(localized(alochat.app.R.string.videos)) })
                }
            }
        },
    ) { pad ->
        // swipe left/right between All / Following / Videos
        val swipe = Modifier.swipeTabs(tab, 3) { tab = it }
        if (tab == 2) {
            Box(Modifier.padding(top = pad.calculateTopPadding()).fillMaxSize().then(swipe)) { ClipsTab(nav, active = true, topTick = videosTop) }
            return@Scaffold
        }
        val vm = if (tab == 0) all else following
        PostFeed(vm, nav, Modifier.padding(top = pad.calculateTopPadding()).then(swipe), state = if (tab == 0) feedState else followingState,
            header = {
                announcement?.let { a -> item(key = "announcement-${a.id}") { AnnouncementCard(a) { app.prefs.closedAnnouncement = a.id; announcement = null } } }
                item(key = "stories") { StoriesRow(nav, storiesKey) }
            }, onRefresh = { storiesKey++; announceKey++ }) {
            if (tab == 0) MessageBox(Icons.Rounded.Article, "No posts yet", Modifier.fillMaxWidth().padding(top = 48.dp))
            else MessageBox(
                Icons.Rounded.PersonAdd, "Nothing here yet",
                Modifier.fillMaxWidth().padding(top = 48.dp),
                text = "Posts from people you follow show up here",
            )
        }
    }
}

@Composable
private fun AnnouncementCard(a: alochat.core.Announcement, onClose: () -> Unit) {
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        androidx.compose.foundation.layout.Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 14.dp, end = 4.dp)) {
            Icon(Icons.Rounded.Campaign, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(top = 2.dp))
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 2.dp)) {
                Text(a.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                if (a.body.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(alochat.core.ui.linkify(a.body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            androidx.compose.material3.IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        }
    }
}

@Composable
private fun UpdateDialog() {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val release by UpdateState.available.collectAsState()
    var progress by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) {
        app.updater.check()?.let { UpdateState.available.value = it }
        app.realtime.events.collect { ev ->
            if (ev.type == "app.update") app.updater.check()?.let { UpdateState.available.value = it }
        }
    }
    val r = release ?: return
    AlertDialog(
        onDismissRequest = { if (progress == null) UpdateState.available.value = null },
        title = { Text(localized(alochat.app.R.string.update_available)) },
        text = {
            Column {
                Text("Version ${r.versionName} · ${bytes(r.size)}")
                if (r.changelog.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(r.changelog, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                progress?.let {
                    Spacer(Modifier.height(16.dp))
                    LinearWavyProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!app.updater.canInstall()) {
                        app.updater.openInstallPermission()
                        return@Button
                    }
                    progress = 0f
                    scope.launch {
                        try {
                            app.updater.install(r) { progress = it }
                            UpdateState.available.value = null
                        } catch (e: Exception) {
                            snack.showSnackbar(e.userMessage())
                        } finally {
                            progress = null
                        }
                    }
                },
                enabled = progress == null,
                shapes = ButtonDefaults.shapes(),
            ) { Text(localized(alochat.app.R.string.update)) }
        },
        dismissButton = {
            TextButton(onClick = { UpdateState.available.value = null }, enabled = progress == null) { Text(localized(alochat.app.R.string.later)) }
        },
    )
}

@Composable
private fun UsernameFixDialog(onDone: () -> Unit) {
    val app = LocalContext.current.xd
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val ok = USERNAME_RE.matches(name)
    AlertDialog(
        onDismissRequest = {},
        icon = { Icon(Icons.Rounded.Edit, null) },
        title = { Text(localized(alochat.app.R.string.update_your_username)) },
        text = {
            Column {
                Text(localized(alochat.app.R.string.usernames_now_use_only_english_letters_please_choose_a_new_one))
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.OutlinedTextField(
                    name, { if (it.length <= 32) name = it.trim().lowercase() },
                    prefix = { Text("@") },
                    singleLine = true,
                    isError = name.isNotEmpty() && !ok,
                    supportingText = { Text(error ?: "4–32 characters: a-z, 0-9, dot and underscore") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            app.store.updateMe(app.api.put("/me/username", alochat.core.json("username" to name)))
                            onDone()
                        } catch (e: Exception) {
                            error = e.userMessage()
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = ok && !busy,
                shapes = ButtonDefaults.shapes(),
            ) { Text(localized(alochat.app.R.string.update)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(localized(alochat.app.R.string.not_now)) } },
    )
}

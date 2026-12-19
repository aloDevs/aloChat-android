package alochat.app

import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Groups
import alochat.core.ui.LocalSnack
import alochat.core.ui.act
import alochat.core.ui.userMessage

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import alochat.core.ChatInfo
import alochat.core.ChatInviteInfo
import alochat.core.ChatMemberInfo
import alochat.core.ChatRights
import alochat.core.ChatUserEntry
import alochat.core.Config
import alochat.core.InviteJoin
import alochat.core.LocalMedia
import alochat.core.MediaPrep
import alochat.core.Ok
import alochat.core.UserBrief
import alochat.core.compactCount
import alochat.core.fullDate
import alochat.core.json
import alochat.core.name
import alochat.core.relativeTime
import alochat.core.type
import alochat.core.ui.Avatar
import alochat.core.ui.ErrorBox
import alochat.core.ui.LoadingBox
import alochat.core.ui.UserName
import alochat.core.ui.linkify

private val GroupRights = listOf(
    ChatRights.CHANGE_INFO to "Change info",
    ChatRights.DELETE_MESSAGES to "Delete messages",
    ChatRights.BAN_USERS to "Ban and mute users",
    ChatRights.INVITE_USERS to "Invite users",
    ChatRights.PIN_MESSAGES to "Pin messages",
    ChatRights.ADD_ADMINS to "Add new admins",
)
private val ChannelRights = listOf(
    ChatRights.CHANGE_INFO to "Change info",
    ChatRights.POST_MESSAGES to "Post messages",
    ChatRights.EDIT_MESSAGES to "Edit others' posts",
    ChatRights.DELETE_MESSAGES to "Delete posts",
    ChatRights.INVITE_USERS to "Invite users",
    ChatRights.BAN_USERS to "Remove subscribers",
    ChatRights.PIN_MESSAGES to "Pin posts",
    ChatRights.ADD_ADMINS to "Add new admins",
)

val HANDLE_RE = Regex("^[a-z0-9._]{4,32}$")

// =====================================================================
// info / management
// =====================================================================

@Composable
fun RoomInfoScreen(cid: Long, nav: Nav) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<ChatInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val members = remember { mutableStateListOf<ChatMemberInfo>() }
    var requests by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var rightsFor by remember { mutableStateOf<ChatMemberInfo?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val meId = currentMe()?.id ?: 0

    suspend fun load() {
        try {
            val i: ChatInfo = app.api.get("/chats/$cid")
            info = i
            members.clear(); members.addAll(app.api.get<List<ChatMemberInfo>>("/chats/$cid/members"))
            requests = if (i.me.can(ChatRights.INVITE_USERS)) runCatching { app.api.get<List<ChatUserEntry>>("/chats/$cid/requests").size }.getOrDefault(0) else 0
            error = null
        } catch (e: Exception) { if (info == null) error = e.userMessage() }
    }
    LaunchedEffect(cid, tick) { load() }
    fun memberAction(mm: ChatMemberInfo): (String, Int?) -> Unit = { action, arg ->
        scope.act(snack) {
            when (action) {
                "demote" -> app.api.delete<JsonObject>("/chats/$cid/admins/${mm.user.id}")
                "mute" -> app.api.post<JsonObject>("/chats/$cid/members/${mm.user.id}/restrict", json("minutes" to arg))
                "remove" -> app.api.delete<Ok>("/chats/$cid/members/${mm.user.id}")
                "ban" -> app.api.delete<Ok>("/chats/$cid/members/${mm.user.id}?ban=true")
            }
            tick++
        }
    }
    LaunchedEffect(Unit) {
        app.realtime.events.collect { ev ->
            val id = ev["chat_id"]?.toString()?.trim('"')?.toLongOrNull()
            if (id == cid && ev.type in setOf("chat.update", "chat.request")) tick++
            if (id == cid && ev.type == "chat.deleted") nav.backToHome()
        }
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.act(snack) {
            val m = MediaPrep.prepare(ctx, uri)
            app.api.upload<JsonObject>("/chats/$cid/avatar", m.file, m.mime)
            m.file.delete()
            tick++
        }
    }

    Scaffold(topBar = {
        BackTopBar(if (info?.channel == true) "Channel" else "Group", nav::back) {
            if (info?.me?.can(ChatRights.CHANGE_INFO) == true) IconButton(onClick = { editing = true }) { Icon(Icons.Rounded.Edit, "Edit") }
        }
    }) { pad ->
        val i = info
        when {
            i == null && error != null -> ErrorBox(error!!, Modifier.padding(pad)) { tick++ }
            i == null -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            else -> alochat.core.ui.RefreshBox(false, { tick++ }, Modifier.padding(pad)) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ChatAvatar(i.avatar, i.channel, 104.dp, onClick = if (i.me.can(ChatRights.CHANGE_INFO)) ({
                                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) else null)
                            Spacer(Modifier.height(12.dp))
                            alochat.core.ui.VerifiedTitle(i.title, i.verified, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                (if (i.channel) "Channel" else "Group") + " · " + alochat.core.memberLabel(i.memberCount, i.channel),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // like profiles: a numeric ID (search finds it with #123); tap copies it
                            Text(
                                "ID ${i.id}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { ctx.copyText("${i.id}", "ID copied") }.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                            if (i.blocked) Text(localized(alochat.app.R.string.blocked_by_alochat), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (i.me.member) {
                                InfoAction(if (i.me.muted) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff, if (i.me.muted) "Unmute" else "Mute", Modifier.weight(1f)) {
                                    scope.act(snack) { app.api.post<JsonObject>("/chats/$cid/mute", json("value" to !i.me.muted)); tick++ }
                                }
                            } else if (i.public) {
                                InfoAction(Icons.Rounded.PersonAdd, if (i.channel) "Subscribe" else "Join", Modifier.weight(1f)) {
                                    scope.act(snack) { app.api.post<ChatInfo>("/chats/$cid/join"); tick++ }
                                }
                            }
                            if (i.public && i.handle != null) InfoAction(Icons.Rounded.Link, "Copy link", Modifier.weight(1f)) {
                                ctx.copyText(Config.chatLink(i.handle!!), "Link copied")
                            }
                            if (i.me.member && i.me.role != "owner") InfoAction(Icons.AutoMirrored.Rounded.ExitToApp, "Leave", Modifier.weight(1f)) { confirmLeave = true }
                            if (i.me.role != "owner") InfoAction(Icons.Rounded.Flag, "Report", Modifier.weight(1f)) { reporting = true }
                        }
                    }
                    item {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            if (i.handle != null) {
                                Text(localized(alochat.app.R.string.link), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("@${i.handle}", color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable { ctx.copyText(Config.chatLink(i.handle!!), "Link copied") })
                                Spacer(Modifier.height(8.dp))
                            }
                            if (i.about.isNotBlank()) {
                                Text(localized(alochat.app.R.string.about), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(linkify(i.about))
                            }
                            i.linked?.let { l ->
                                Spacer(Modifier.height(8.dp))
                                Text(if (i.channel) "Discussion" else "Linked channel", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(l.title, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable { nav.room(l.id) })
                            }
                        }
                    }
                    val me = i.me
                    if (me.admin || me.rights != 0) {
                        item { HorizontalDivider(Modifier.padding(vertical = 4.dp)) }
                        if (me.can(ChatRights.INVITE_USERS)) {
                            item { InfoRow(Icons.Rounded.Link, "Invite links") { sheet = "invites" } }
                            item { InfoRow(Icons.Rounded.HowToReg, "Join requests" + if (requests > 0) " · $requests" else "") { sheet = "requests" } }
                        }
                        if (me.admin) item { InfoRow(Icons.Rounded.Schedule, if (i.channel) "Scheduled posts" else "Scheduled messages") { sheet = "scheduled" } }
                        if (i.channel && me.can(ChatRights.CHANGE_INFO)) item { InfoRow(Icons.Rounded.Forum, "Discussion group") { sheet = "discussion" } }
                        if (me.can(ChatRights.BAN_USERS)) item { InfoRow(Icons.Rounded.Block, "Removed users") { sheet = "bans" } }
                    }
                    item { HorizontalDivider(Modifier.padding(vertical = 4.dp)) }
                    // channels (like Telegram): admins and subscribers are separate lists, not one long mixed list
                    if (i.channel) {
                        val admins = members.filter { it.role != "member" }
                        // only the channel's own admins see who the admins and subscribers are
                        if (me.admin) item { InfoRow(Icons.Rounded.AdminPanelSettings, "Administrators · ${admins.size}") { sheet = "admins" } }
                        if (me.admin) item { InfoRow(Icons.Rounded.Groups, "Subscribers · ${compactCount(i.memberCount)}") { sheet = "subscribers" } }
                        if (me.canDelete) {
                            item { HorizontalDivider(Modifier.padding(vertical = 4.dp)) }
                            item { InfoRow(Icons.Rounded.Delete, "Delete channel", danger = true) { confirmDelete = true } }
                        }
                    }
                    if (!i.channel) item {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(localized(alochat.app.R.string.members), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            if (me.can(ChatRights.INVITE_USERS) || (!i.channel && me.member)) TextButton(onClick = { sheet = "add" }) {
                                Icon(Icons.Rounded.PersonAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(localized(alochat.app.R.string.add))
                            }
                        }
                    }
                    if (!i.channel) {
                        // owner first, then admins, then everyone else
                        items(members.sortedBy { roleOrder(it.role) }, key = { it.user.id }) { mm ->
                            MemberRow(mm, i, meId, nav, onRights = { rightsFor = mm }, onAction = memberAction(mm))
                        }
                        if (me.canDelete) {
                            item { HorizontalDivider(Modifier.padding(vertical = 4.dp)) }
                            item { InfoRow(Icons.Rounded.Delete, "Delete group", danger = true) { confirmDelete = true } }
                        }
                    }
                }
            }
        }
    }
    val i = info ?: return
    if (editing) EditChatDialog(i, onDismiss = { editing = false }) { tick++ }
    when (sheet) {
        "invites" -> InvitesSheet(cid) { sheet = null }
        "requests" -> RequestsSheet(cid, onChanged = { tick++ }) { sheet = null }
        "scheduled" -> RoomScheduledSheet(i.id, null) { sheet = null }
        "discussion" -> DiscussionSheet(i, onChanged = { tick++ }) { sheet = null }
        "bans" -> BansSheet(cid) { sheet = null }
        "add" -> AddMembersSheet(cid, onAdded = { tick++ }) { sheet = null }
        "admins", "subscribers" -> {
            val admins = sheet == "admins"
            MembersSheet(
                title = if (admins) "Administrators" else "Subscribers",
                list = members.filter { if (admins) it.role != "member" else true }.sortedBy { roleOrder(it.role) },
                onAdd = if (!admins && i.me.can(ChatRights.INVITE_USERS)) ({ sheet = "add" }) else null,
                onDismiss = { sheet = null },
            ) { mm -> MemberRow(mm, i, meId, nav, onRights = { rightsFor = mm }, onAction = memberAction(mm)) }
        }
    }
    rightsFor?.let { mm -> RightsDialog(i, mm, onDismiss = { rightsFor = null }) { tick++ } }
    if (confirmLeave) ConfirmDialog("Leave ${i.title}?", null, "Leave", onConfirm = {
        scope.act(snack) { app.api.post<Ok>("/chats/$cid/leave"); nav.backToHome() }
    }, onDismiss = { confirmLeave = false })
    if (confirmDelete) ConfirmDialog("Delete ${i.title}?", "All messages and files will be deleted for everyone.", "Delete", onConfirm = {
        scope.act(snack) { app.api.delete<Ok>("/chats/$cid"); nav.backToHome() }
    }, onDismiss = { confirmDelete = false })
    if (reporting) ReportDialog(onReport = { r ->
        scope.act(snack) { app.api.post<Ok>("/reports", json("target_type" to "chat", "target_id" to cid, "reason" to r)); snack.showSnackbar(localized(alochat.app.R.string.reported)) }
    }, onDismiss = { reporting = false })
}

@Composable
private fun InfoAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    ListItem(
        leadingContent = { Icon(icon, null, tint = color) },
        headlineContent = { Text(label, color = color) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun MemberRow(
    mm: ChatMemberInfo, info: ChatInfo, meId: Long, nav: Nav,
    onRights: () -> Unit, onAction: (String, Int) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var muting by remember { mutableStateOf(false) }
    var transferring by remember { mutableStateOf(false) }
    val me = info.me
    val isSelf = mm.user.id == meId
    val canTransfer = !isSelf && mm.role != "owner" && me.role == "owner"
    val canManage = !isSelf && mm.role != "owner" && (canTransfer || me.can(ChatRights.ADD_ADMINS) || me.can(ChatRights.BAN_USERS))
    if (muting) MuteDialog(mm.user.name(), onDismiss = { muting = false }) { minutes -> muting = false; onAction("mute", minutes) }
    if (transferring) TransferDialog(info, mm, onDismiss = { transferring = false }) { transferring = false; onAction("reload", 0) }
    ListItem(
        leadingContent = { Avatar(mm.user.avatar, 44.dp) },
        headlineContent = { UserName(mm.user) },
        supportingContent = {
            Text(when {
                mm.role == "owner" -> "Owner"
                mm.role == "admin" -> "Admin"
                mm.restrictedUntil != null -> mutedLabel(mm.restrictedUntil!!)
                else -> "@${mm.user.handle}"
            })
        },
        trailingContent = {
            if (canManage) Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Manage") }
                DropdownMenu(menu, { menu = false }) {
                    if (me.can(ChatRights.ADD_ADMINS)) {
                        MenuItem(if (mm.role == "admin") "Edit admin rights" else "Make admin", Icons.Rounded.AdminPanelSettings) { menu = false; onRights() }
                        if (mm.role == "admin") MenuItem("Dismiss admin", Icons.Rounded.PersonRemove) { menu = false; onAction("demote", 0) }
                    }
                    if (me.can(ChatRights.BAN_USERS) && mm.role == "member") {
                        if (!info.channel) {
                            if (mm.restrictedUntil != null) MenuItem("Unmute", Icons.Rounded.VolumeOff) { menu = false; onAction("mute", 0) }
                            else MenuItem("Mute", Icons.Rounded.VolumeOff) { menu = false; muting = true }
                        }
                        MenuItem("Remove", Icons.Rounded.PersonRemove) { menu = false; onAction("remove", 0) }
                        MenuItem("Ban", Icons.Rounded.Block) { menu = false; onAction("ban", 0) }
                    }
                    if (canTransfer) MenuItem("Transfer ownership", Icons.Rounded.Key) { menu = false; transferring = true }
                }
            }
        },
        modifier = Modifier.clickable { nav.profile(mm.user.id) },
    )
}

/** "Muted until …", or "Muted forever" (the server stores forever as year 9999). */
fun mutedLabel(until: String): String = if (until.startsWith("9999")) "Muted forever" else "Muted until ${fullDate(until)}"

/** Pick how long to mute; an empty field = forever. Returns minutes (-1 = forever). */
@Composable
private fun MuteDialog(name: String, onDismiss: () -> Unit, onMute: (Int) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var unit by remember { mutableIntStateOf(1) }
    val units = listOf("Minutes" to 1, "Hours" to 60, "Days" to 1440)
    val n = amount.toIntOrNull()
    val minutes = if (amount.isBlank()) -1 else n?.let { (it.toLong() * units[unit].second).coerceAtMost(60L * 24 * 366).toInt() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mute $name") },
        text = {
            Column {
                OutlinedTextField(
                    amount, { v -> amount = v.filter(Char::isDigit).take(4) },
                    label = { Text(units[unit].first) }, placeholder = { Text(localized(alochat.app.R.string.forever)) }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    units.forEachIndexed { idx, (label, _) -> FilterChip(unit == idx, { unit = idx }, label = { Text(label) }) }
                }
                Text(
                    if (amount.isBlank()) "Leave empty to mute forever" else "Can't send messages until unmuted or the time ends",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            Button(onClick = { minutes?.let(onMute) }, enabled = minutes != null && minutes != 0, shapes = ButtonDefaults.shapes()) { Text(localized(alochat.app.R.string.mute)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}

/** The owner hands the chat to a member; needs the account password. The old owner stays an admin. */
@Composable
private fun TransferDialog(info: ChatInfo, mm: ChatMemberInfo, onDismiss: () -> Unit, onDone: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localized(alochat.app.R.string.transfer_ownership)) },
        text = {
            Column {
                Text("${mm.user.name()} will become the owner of ${info.title}. You'll stay an admin, but only the new owner can delete it or give it back.")
                OutlinedTextField(
                    password, { password = it }, label = { Text(localized(alochat.app.R.string.your_password)) }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                busy = true
                scope.act(snack) {
                    try {
                        app.api.post<Ok>("/chats/${info.id}/transfer", json("user_id" to mm.user.id, "password" to password))
                        snack.showSnackbar("${mm.user.name()} is now the owner")
                        onDone()
                    } finally { busy = false }
                }
            }, enabled = password.isNotEmpty() && !busy, shapes = ButtonDefaults.shapes()) { Text(localized(alochat.app.R.string.transfer)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}

@Composable
private fun RightsDialog(info: ChatInfo, mm: ChatMemberInfo, onDismiss: () -> Unit, onDone: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val list = if (info.channel) ChannelRights else GroupRights
    val default = if (info.channel) ChatRights.POST_MESSAGES or ChatRights.EDIT_MESSAGES or ChatRights.DELETE_MESSAGES
    else ChatRights.DELETE_MESSAGES or ChatRights.BAN_USERS or ChatRights.INVITE_USERS or ChatRights.PIN_MESSAGES
    var rights by remember { mutableIntStateOf(if (mm.role == "admin") mm.rights else default) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Admin rights · ${mm.user.name()}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                list.forEach { (bit, label) ->
                    val allowed = info.me.canDelete || (bit != ChatRights.ADD_ADMINS && info.me.can(bit))
                    Row(Modifier.fillMaxWidth().clickable(enabled = allowed) { rights = rights xor bit }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(rights and bit != 0, { rights = rights xor bit }, enabled = allowed)
                        Text(label, color = if (allowed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onDismiss()
                scope.act(snack) { app.api.put<ChatMemberInfo>("/chats/${info.id}/admins/${mm.user.id}", json("rights" to rights)); onDone() }
            }, shapes = ButtonDefaults.shapes()) { Text(localized(alochat.app.R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}

@Composable
private fun EditChatDialog(info: ChatInfo, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(info.title) }
    var about by remember { mutableStateOf(info.about) }
    var public by remember { mutableStateOf(info.public) }
    var handle by remember { mutableStateOf(info.handle ?: "") }
    var slow by remember { mutableIntStateOf(info.slowMode) }
    var signatures by remember { mutableStateOf(info.signatures) }
    val handleOk = !public || HANDLE_RE.matches(handle)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${if (info.channel) "channel" else "group"}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { if (it.length <= 64) title = it }, label = { Text(localized(alochat.app.R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(about, { if (it.length <= 255) about = it }, label = { Text(localized(alochat.app.R.string.description)) }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(localized(alochat.app.R.string.public_visibility))
                        Text(localized(alochat.app.R.string.anyone_can_find_and_join_it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(public, { public = it })
                }
                if (public) OutlinedTextField(
                    handle, { if (it.length <= 32) handle = it.trim().lowercase() },
                    label = { Text(localized(alochat.app.R.string.link)) }, prefix = { Text(localized(alochat.app.R.string.xd_techaloxd_fun_c)) }, singleLine = true,
                    isError = handle.isNotEmpty() && !handleOk,
                    supportingText = { Text(localized(alochat.app.R.string.text_4_32_characters_a_z_0_9_dot_and_underscore)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!info.channel) {
                    Text(localized(alochat.app.R.string.slow_mode), style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Off", 10 to "10s", 30 to "30s", 60 to "1m", 300 to "5m", 900 to "15m", 3600 to "1h").forEach { (s, l) ->
                            FilterChip(slow == s, { slow = s }, label = { Text(l) })
                        }
                    }
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(localized(alochat.app.R.string.sign_messages))
                        Text(localized(alochat.app.R.string.show_the_admin_s_name_under_posts), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(signatures, { signatures = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                scope.act(snack) {
                    app.api.patch<ChatInfo>("/chats/${info.id}", json(
                        "title" to title.trim(), "about" to about.trim(), "public" to public, "handle" to if (public) handle else "",
                        "slow_mode" to slow, "signatures" to signatures,
                    ))
                    onDismiss(); onSaved()
                }
            }, enabled = title.isNotBlank() && handleOk, shapes = ButtonDefaults.shapes()) { Text(localized(alochat.app.R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}

@Composable
private fun InvitesSheet(cid: Long, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val list = remember { mutableStateListOf<ChatInviteInfo>() }
    var approval by remember { mutableStateOf(false) }
    suspend fun load() { runCatching { app.api.get<List<ChatInviteInfo>>("/chats/$cid/invites") }.onSuccess { list.clear(); list.addAll(it) } }
    LaunchedEffect(Unit) { load() }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text(localized(alochat.app.R.string.invite_links), style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(localized(alochat.app.R.string.request_admin_approval))
                    Text(localized(alochat.app.R.string.new_members_wait_until_an_admin_accepts_them), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(approval, { approval = it })
            }
            Button(onClick = {
                scope.act(snack) {
                    val i: ChatInviteInfo = app.api.post("/chats/$cid/invites", json("approval" to approval))
                    ctx.copyText(Config.inviteLink(i.code), "Link copied")
                    load()
                }
            }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text(localized(alochat.app.R.string.create_link)) }
            LazyColumn(Modifier.heightIn(max = 400.dp).padding(top = 8.dp)) {
                items(list, key = { it.code }) { i ->
                    ListItem(
                        headlineContent = { Text(Config.inviteLink(i.code).removePrefix("https://"), maxLines = 1) },
                        supportingContent = {
                            Text(listOfNotNull(
                                if (i.revoked) "Revoked" else null,
                                if (i.approval) "Needs approval" else null,
                                "${i.uses} joined",
                                relativeTime(i.createdAt),
                            ).joinToString(" · "))
                        },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { ctx.copyText(Config.inviteLink(i.code), "Link copied") }, enabled = !i.revoked) { Icon(Icons.Rounded.ContentCopy, "Copy") }
                                if (!i.revoked) IconButton(onClick = { scope.act(snack) { app.api.delete<Ok>("/chats/$cid/invites/${i.code}"); load() } }) {
                                    Icon(Icons.Rounded.Close, "Revoke", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun RequestsSheet(cid: Long, onChanged: () -> Unit, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val list = remember { mutableStateListOf<ChatUserEntry>() }
    var loaded by remember { mutableStateOf(false) }
    suspend fun load() { runCatching { app.api.get<List<ChatUserEntry>>("/chats/$cid/requests") }.onSuccess { list.clear(); list.addAll(it) }; loaded = true }
    LaunchedEffect(Unit) { load() }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(localized(alochat.app.R.string.join_requests), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        if (loaded && list.isEmpty()) Text(localized(alochat.app.R.string.no_requests), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        LazyColumn(Modifier.heightIn(max = 480.dp)) {
            items(list, key = { it.user.id }) { r ->
                ListItem(
                    leadingContent = { Avatar(r.user.avatar, 40.dp) },
                    headlineContent = { UserName(r.user) },
                    supportingContent = { Text("@${r.user.handle} · ${relativeTime(r.createdAt)}") },
                    trailingContent = {
                        Row {
                            TextButton(onClick = { scope.act(snack) { app.api.post<Ok>("/chats/$cid/requests/${r.user.id}/decline"); load(); onChanged() } }) { Text(localized(alochat.app.R.string.decline)) }
                            FilledTonalButton(onClick = { scope.act(snack) { app.api.post<Ok>("/chats/$cid/requests/${r.user.id}/approve"); load(); onChanged() } }, shapes = ButtonDefaults.shapes()) { Text(localized(alochat.app.R.string.add)) }
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BansSheet(cid: Long, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val list = remember { mutableStateListOf<ChatUserEntry>() }
    var loaded by remember { mutableStateOf(false) }
    suspend fun load() { runCatching { app.api.get<List<ChatUserEntry>>("/chats/$cid/bans") }.onSuccess { list.clear(); list.addAll(it) }; loaded = true }
    LaunchedEffect(Unit) { load() }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(localized(alochat.app.R.string.removed_users), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        if (loaded && list.isEmpty()) Text(localized(alochat.app.R.string.nobody_is_banned), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        LazyColumn(Modifier.heightIn(max = 480.dp)) {
            items(list, key = { it.user.id }) { r ->
                ListItem(
                    leadingContent = { Avatar(r.user.avatar, 40.dp) },
                    headlineContent = { UserName(r.user) },
                    supportingContent = { Text("@${r.user.handle}") },
                    trailingContent = { TextButton(onClick = { scope.act(snack) { app.api.delete<Ok>("/chats/$cid/bans/${r.user.id}"); load() } }) { Text(localized(alochat.app.R.string.unban)) } },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AddMembersSheet(cid: Long, onAdded: () -> Unit, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val picked = remember { mutableStateListOf<UserBrief>() }
    var busy by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text(localized(alochat.app.R.string.add_members), style = MaterialTheme.typography.titleLarge)
            PickedPeople(picked)
            UserPicker(null, { u -> if (u != null && picked.none { it.id == u.id }) picked.add(u) }, Modifier.padding(vertical = 8.dp))
            Button(onClick = {
                busy = true
                scope.act(snack) {
                    try {
                        val r: JsonObject = app.api.post("/chats/$cid/members", json("user_ids" to picked.map { it.id }))
                        val skipped = (r["skipped"] as? kotlinx.serialization.json.JsonArray)?.size ?: 0
                        onAdded(); onDismiss()
                        if (skipped > 0) snack.showSnackbar("$skipped couldn't be added (privacy settings)")
                    } finally { busy = false }
                }
            }, enabled = picked.isNotEmpty() && !busy, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (picked.isEmpty()) "Add" else "Add ${picked.size}")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun PickedPeople(picked: MutableList<UserBrief>) {
    if (picked.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        picked.toList().forEach { u ->
            androidx.compose.material3.InputChip(
                selected = true, onClick = { picked.remove(u) },
                label = { alochat.core.ui.UserName(u, style = MaterialTheme.typography.labelLarge, small = true) },
                avatar = { Avatar(u.avatar, 24.dp) },
                trailingIcon = { Icon(Icons.Rounded.Close, "Remove", Modifier.size(16.dp)) },
            )
        }
    }
}

@Composable
private fun DiscussionSheet(info: ChatInfo, onChanged: () -> Unit, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<ChatInfo>?>(null) }
    LaunchedEffect(Unit) {
        groups = runCatching { app.api.get<List<ChatInfo>>("/chats") }.getOrDefault(emptyList())
            .filter { !it.channel && it.me.can(ChatRights.CHANGE_INFO) && (it.linked == null || it.linked!!.id == info.id) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text(localized(alochat.app.R.string.discussion_group), style = MaterialTheme.typography.titleLarge)
            Text(localized(alochat.app.R.string.posts_get_a_comment_thread_in_this_group), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
            FilledTonalButton(onClick = {
                scope.act(snack) {
                    val g: ChatInfo = app.api.post("/chats", json("kind" to "group", "title" to "${info.title} Chat".take(64)))
                    app.api.put<ChatInfo>("/chats/${info.id}/discussion", json("group_id" to g.id))
                    onChanged(); onDismiss()
                }
            }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text(localized(alochat.app.R.string.create_a_new_group)) }
            if (info.linked != null) TextButton(onClick = {
                scope.act(snack) { app.api.put<ChatInfo>("/chats/${info.id}/discussion", json("group_id" to null)); onChanged(); onDismiss() }
            }, modifier = Modifier.fillMaxWidth()) { Text(localized(alochat.app.R.string.turn_off_comments), color = MaterialTheme.colorScheme.error) }
            val list = groups
            if (list == null) Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { LoadingIndicator() }
            else LazyColumn(Modifier.heightIn(max = 400.dp)) {
                items(list, key = { it.id }) { g ->
                    ListItem(
                        leadingContent = { ChatAvatar(g.avatar, false, 40.dp) },
                        headlineContent = { Text(g.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        supportingContent = { Text(if (info.linked?.id == g.id) "Linked" else alochat.core.memberLabel(g.memberCount)) },
                        modifier = Modifier.clickable {
                            scope.act(snack) { app.api.put<ChatInfo>("/chats/${info.id}/discussion", json("group_id" to g.id)); onChanged(); onDismiss() }
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// =====================================================================
// create
// =====================================================================

@Composable
fun NewChatScreen(kind: String, nav: Nav) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val channel = kind == "channel"
    var title by remember { mutableStateOf("") }
    var about by remember { mutableStateOf("") }
    // must be picked explicitly: private or public
    var visibility by remember { mutableStateOf<Boolean?>(null) }
    val public = visibility == true
    var handle by remember { mutableStateOf("") }
    var avatar by remember { mutableStateOf<LocalMedia?>(null) }
    val picked = remember { mutableStateListOf<UserBrief>() }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { runCatching { avatar = MediaPrep.prepare(ctx, uri) } }
    }
    val ok = title.isNotBlank() && visibility != null && (!public || HANDLE_RE.matches(handle))
    Scaffold(
        topBar = { BackTopBar(if (channel) "New channel" else "New group", nav::back) },
        bottomBar = {
            Button(
                onClick = {
                    busy = true
                    scope.act(snack) {
                        try {
                            val c: ChatInfo = app.api.post("/chats", json(
                                "kind" to kind, "title" to title.trim(), "about" to about.trim(), "public" to public,
                                "handle" to if (public) handle else null, "member_ids" to picked.map { it.id },
                            ))
                            avatar?.let { a -> runCatching { app.api.upload<JsonObject>("/chats/${c.id}/avatar", a.file, a.mime) }; a.file.delete() }
                            nav.replaceWithRoom(c.id)
                        } finally { busy = false }
                    }
                },
                enabled = ok && !busy,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
            ) { if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text(localized(alochat.app.R.string.create)) }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                Surface(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(104.dp),
                ) {
                    val a = avatar
                    if (a != null) AsyncImage(a.file, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.CameraAlt, "Photo", Modifier.size(36.dp)) }
                }
            }
            OutlinedTextField(title, { if (it.length <= 64) title = it }, label = { Text(if (channel) "Channel name" else "Group name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(about, { if (it.length <= 255) about = it }, label = { Text(localized(alochat.app.R.string.description)) }, minLines = 2, modifier = Modifier.fillMaxWidth())
            alochat.core.ui.SegmentedGroup(title = localized(alochat.app.R.string.who_can_join), horizontal = 0.dp) {
                listOf(
                    Triple(false, "Private", "People join with an invite link"),
                    Triple(true, "Public", "Anyone can find it in search and join"),
                ).forEach { (value, label, sub) ->
                    item {
                        alochat.core.ui.SegmentRow(
                            it, label, subtitle = sub,
                            leading = { androidx.compose.material3.Checkbox(checked = visibility == value, onCheckedChange = { visibility = value }) },
                        ) { visibility = value }
                    }
                }
            }
            if (public) OutlinedTextField(
                handle, { if (it.length <= 32) handle = it.trim().lowercase() },
                label = { Text(localized(alochat.app.R.string.link)) }, prefix = { Text(localized(alochat.app.R.string.xd_techaloxd_fun_c)) }, singleLine = true,
                isError = handle.isNotEmpty() && !HANDLE_RE.matches(handle),
                supportingText = { Text(localized(alochat.app.R.string.text_4_32_characters_a_z_0_9_dot_and_underscore)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(if (channel) "Add subscribers" else "Add members", style = MaterialTheme.typography.titleSmall)
            PickedPeople(picked)
            UserPicker(null, { u -> if (u != null && picked.none { it.id == u.id }) picked.add(u) })
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================
// invite links
// =====================================================================

@Composable
fun JoinScreen(code: String, nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<ChatInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var requested by remember { mutableStateOf(false) }
    LaunchedEffect(code) {
        runCatching { app.api.get<ChatInfo>("/invites/$code") }
            .onSuccess { i -> if (i.me.member) nav.replaceWithRoom(i.id) else { info = i; requested = i.me.requested } }
            .onFailure { error = it.userMessage() }
    }
    Scaffold(topBar = { BackTopBar("Invite", nav::back) }) { pad ->
        val i = info
        when {
            error != null -> alochat.core.ui.MessageBox(Icons.Rounded.Link, error!!, Modifier.padding(pad).fillMaxSize())
            i == null -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            else -> Column(Modifier.padding(pad).fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                ChatAvatar(i.avatar, i.channel, 112.dp)
                Spacer(Modifier.height(16.dp))
                alochat.core.ui.VerifiedTitle(i.title, i.verified, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(alochat.core.memberLabel(i.memberCount, i.channel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (i.about.isNotBlank()) Text(linkify(i.about), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = {
                        scope.act(snack) {
                            val r: InviteJoin = app.api.post("/invites/$code/join")
                            if (r.joined) nav.replaceWithRoom(i.id) else { requested = true; snack.showSnackbar(localized(alochat.app.R.string.request_sent)) }
                        }
                    },
                    enabled = !requested,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(when {
                        requested -> "Request sent"
                        i.approval -> "Request to join"
                        i.channel -> "Subscribe"
                        else -> "Join group"
                    })
                }
            }
        }
    }
}

private fun roleOrder(role: String?): Int = when (role) { "owner" -> 0; "admin" -> 1; else -> 2 }

/** A people list in a sheet (channel admins / subscribers). */
@Composable
private fun MembersSheet(
    title: String,
    list: List<ChatMemberInfo>,
    onAdd: (() -> Unit)?,
    onDismiss: () -> Unit,
    row: @Composable (ChatMemberInfo) -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$title · ${list.size}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (onAdd != null) TextButton(onClick = onAdd) {
                Icon(Icons.Rounded.PersonAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(localized(alochat.app.R.string.add))
            }
        }
        LazyColumn(Modifier.heightIn(max = 560.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(list, key = { it.user.id }) { row(it) }
        }
    }
}

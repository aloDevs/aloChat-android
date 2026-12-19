package alochat.app

import androidx.activity.compose.rememberLauncherForActivityResult
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Call
import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.ZoomIn
import alochat.core.ui.LocalSnack
import alochat.core.ui.act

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.RadioButton
import alochat.core.AccountStatus
import alochat.core.dateOnly
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.ui.draw.clip
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import alochat.core.Me
import alochat.core.Ok
import alochat.core.SessionInfo
import alochat.core.Ticket
import alochat.core.fullDate
import alochat.core.json
import alochat.core.relativeTime
import alochat.core.type
import alochat.core.ui.LoadingBox
import alochat.core.ui.MessageBox
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Shape
import alochat.core.ui.SegmentRow
import alochat.core.ui.SectionLabel

@Composable
fun SettingsScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val me by app.store.me.collectAsState()
    val notificationPrefs by app.prefs.state.collectAsState()
    var confirmLogout by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var policyFor by remember { mutableStateOf<Pair<String, String>?>(null) }
    var twofaAsk by remember { mutableStateOf<Boolean?>(null) }
    var deactivating by remember { mutableStateOf(false) }

    Scaffold(topBar = { BackTopBar("Settings", nav::back) }) { pad ->
        val pv = me?.privacy ?: alochat.core.PrivacySettings()
        val scale = app.prefs.state.observed().scale
        var scaling by remember { mutableStateOf(false) }
        if (scaling) ScaleDialog(scale, onPick = { v -> app.prefs.update { it.copy(scale = v) } }) { scaling = false }

        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CollapsibleSection(
                title = localized(alochat.app.R.string.account),
                subtitle = localized(alochat.app.R.string.profile_password_active_sessions),
                icon = Icons.Rounded.Person,
            ) {
                item { s -> SegmentRow(s, "Edit profile", Icons.Rounded.Person, chevron = true, onClick = nav::editProfile) }
                item { s -> SegmentRow(s, "Change password", Icons.Rounded.Key, chevron = true, onClick = nav::changePassword) }
                item { s -> SegmentRow(s, "Active sessions", Icons.Rounded.Devices, chevron = true, onClick = nav::sessions) }
            }

            CollapsibleSection(
                title = localized(alochat.app.R.string.privacy),
                subtitle = (if (me?.private == true) "Private" else "Public") + " · Messages: ${dmPolicyLabel(pv.messages)}",
                icon = Icons.Rounded.Lock,
            ) {
                item { s ->
                    SegmentRow(
                        s, "Private account", Icons.Rounded.Lock,
                        subtitle = localized(alochat.app.R.string.only_approved_followers_see_your_posts_and_videos),
                        trailing = {
                            Switch(
                                checked = me?.private == true,
                                onCheckedChange = { v -> scope.act(snack) { app.store.updateMe(app.api.patch<Me>("/me", json("private" to v))) } },
                            )
                        },
                    )
                }
                item { s -> SegmentRow(s, "Blocked accounts", Icons.Rounded.Block, chevron = true, onClick = nav::blocks) }
                item { s -> SegmentRow(s, "Messages", Icons.AutoMirrored.Rounded.Chat, subtitle = dmPolicyLabel(pv.messages), chevron = true) { policyFor = "dm_policy" to "Who can message me" } }
                item { s -> SegmentRow(s, "Calls", Icons.Rounded.Call, subtitle = dmPolicyLabel(pv.calls), chevron = true) { policyFor = "call_policy" to "Who can call me" } }
                item { s -> SegmentRow(s, "Online and last seen", Icons.Rounded.Visibility, subtitle = dmPolicyLabel(pv.seen), chevron = true) { policyFor = "seen_policy" to "Who sees when I'm online" } }
                item { s -> SegmentRow(s, "Groups and channels", Icons.Rounded.Groups, subtitle = dmPolicyLabel(pv.groups), chevron = true) { policyFor = "group_policy" to "Who can add me" } }
                item { s -> SegmentRow(s, "Mentions", Icons.Rounded.AlternateEmail, subtitle = dmPolicyLabel(pv.mentions), chevron = true) { policyFor = "mention_policy" to "Who can mention me" } }
                item { s -> SegmentRow(s, "Gifts", Icons.Rounded.CardGiftcard, subtitle = dmPolicyLabel(pv.gifts), chevron = true) { policyFor = "gifts_policy" to "Who sees my gifts" } }
                item { s ->
                    SegmentRow(
                        s, "Show my likes to everyone", Icons.Rounded.Favorite,
                        trailing = {
                            Switch(
                                checked = me?.likesPublic == true,
                                onCheckedChange = { v ->
                                    scope.act(snack) { app.store.updateMe(app.api.patch<Me>("/me", json("likes_public" to v))) }
                                },
                            )
                        },
                    )
                }
            }

            CollapsibleSection(
                title = localized(alochat.app.R.string.security_safety),
                subtitle = (if (me?.twofa == true) "2FA on" else "2FA off") + " · ${statusLabel(me?.strikes ?: 0)}",
                icon = Icons.Rounded.Shield,
            ) {
                item { s ->
                    SegmentRow(
                        s, "Two-step verification", Icons.Rounded.Password,
                        subtitle = if (me?.twofa == true) "On · your 6-digit PIN. Tap to change it" else "Off",
                        trailing = { Switch(checked = me?.twofa == true, onCheckedChange = { twofaAsk = it }) },
                        onClick = if (me?.twofa == true) ({ twofaAsk = true }) else null,
                    )
                }
                item { s -> SegmentRow(s, "Account status", Icons.Rounded.Shield, subtitle = statusLabel(me?.strikes ?: 0), chevron = true, onClick = nav::accountStatus) }
                item { s -> SegmentRow(s, "My reports", Icons.Rounded.Flag, subtitle = localized(alochat.app.R.string.results_of_reports_you_sent), chevron = true, onClick = nav::myReports) }
                item { s -> SegmentRow(s, "Support tickets", Icons.Rounded.SupportAgent, chevron = true, onClick = nav::tickets) }
            }

            CollapsibleSection(
                title = localized(alochat.app.R.string.notifications),
                subtitle = localized(alochat.app.R.string.push_notifications_delivered_by_firebase),
                icon = Icons.Rounded.Notifications,
            ) {
                item { s -> Toggle("Messages", "New direct and group messages", notificationPrefs.pushMessages) { v -> app.prefs.update { it.copy(pushMessages = v) } } }
                item { s -> Toggle("Activity", "Likes, comments, follows and system notices", notificationPrefs.pushActivity) { v -> app.prefs.update { it.copy(pushActivity = v) } } }
                item { s -> Toggle("Calls", "Incoming call alerts", notificationPrefs.pushCalls) { v -> app.prefs.update { it.copy(pushCalls = v) } } }
                item { s ->
                    SegmentRow(
                        s, "Android notification settings", Icons.Rounded.Notifications,
                        subtitle = localized(alochat.app.R.string.sound_vibration_and_lock_screen_visibility),
                        chevron = true,
                        onClick = {
                            val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, app.packageName)
                            app.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                    )
                }
            }

            CollapsibleSection(
                title = localized(alochat.app.R.string.app),
                subtitle = "Version ${BuildConfig.VERSION_NAME} · Scale ${(scale * 100).roundToInt()}%",
                icon = Icons.Rounded.SystemUpdate,
            ) {
                item { s -> SegmentRow(s, "App scale", Icons.Rounded.ZoomIn, subtitle = "${(scale * 100).roundToInt()}%", chevron = true) { scaling = true } }
                item { s ->
                    SegmentRow(
                        s, "Check for updates", Icons.Rounded.SystemUpdate,
                        subtitle = "Version ${BuildConfig.VERSION_NAME}",
                        enabled = !checking,
                        trailing = if (checking) ({ LoadingIndicator(Modifier.size(24.dp)) }) else null,
                        onClick = {
                            checking = true
                            scope.launch {
                                val r = app.updater.check()
                                checking = false
                                if (r != null) UpdateState.available.value = r else snack.showSnackbar(localized(alochat.app.R.string.you_re_up_to_date))
                            }
                        },
                    )
                }
                item { s -> SegmentRow(s, "Experimental", Icons.Rounded.Science, chevron = true, onClick = nav::experimental) }
            }

            CollapsibleSection(
                title = localized(alochat.app.R.string.account_actions),
                subtitle = localized(alochat.app.R.string.log_out_deactivate_or_delete),
                icon = Icons.AutoMirrored.Rounded.Logout,
            ) {
                item { s -> SegmentRow(s, "Log out", Icons.AutoMirrored.Rounded.Logout, onClick = { confirmLogout = true }) }
                item { s ->
                    SegmentRow(
                        s, "Deactivate account", Icons.Rounded.PauseCircle,
                        subtitle = localized(alochat.app.R.string.hide_your_profile_and_content_sign_in_any_time_to_restore_it),
                        onClick = { deactivating = true },
                    )
                }
                item { s ->
                    SegmentRow(
                        s, "Delete account", Icons.Rounded.DeleteForever,
                        subtitle = localized(alochat.app.R.string.deletes_everything_immediately_this_can_t_be_undone),
                        danger = true,
                        onClick = { deleting = true },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    policyFor?.let { (field, title) ->
        val pv = me?.privacy ?: alochat.core.PrivacySettings()
        val current = when (field) {
            "dm_policy" -> pv.messages; "call_policy" -> pv.calls; "seen_policy" -> pv.seen
            "group_policy" -> pv.groups; "mention_policy" -> pv.mentions; else -> pv.gifts
        }
        AlertDialog(
            onDismissRequest = { policyFor = null },
            title = { Text(title) },
            text = {
                Column {
                    listOf("everyone", "friends", "nobody").forEach { p ->
                        androidx.compose.foundation.layout.Row(
                            Modifier.fillMaxWidth().clickable {
                                policyFor = null
                                scope.act(snack) { app.store.updateMe(app.api.patch<Me>("/me", json(field to p))) }
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = current == p, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(dmPolicyLabel(p))
                        }
                    }
                    if (field == "seen_policy") Text(
                        "If you hide yours, you won't see other people's either.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { policyFor = null }) { Text(localized(alochat.app.R.string.close)) } },
        )
    }
    twofaAsk?.let { on ->
        if (on) TwoStepDialog(changing = me?.twofa == true, onDismiss = { twofaAsk = null }) { pin, pw ->
            twofaAsk = null
            scope.act(snack) { app.store.updateMe(app.api.post<Me>("/me/2fa", json("enabled" to true, "password" to pw, "method" to "pin", "pin" to pin))) }
        } else TextInputDialog(
            title = localized(alochat.app.R.string.turn_off_two_step_verification),
            label = localized(alochat.app.R.string.password), confirm = localized(alochat.app.R.string.turn_off), singleLine = true, password = true, maxLength = 64,
            onConfirm = { pw -> scope.act(snack) { app.store.updateMe(app.api.post<Me>("/me/2fa", json("enabled" to false, "password" to pw))) } },
            onDismiss = { twofaAsk = null },
        )
    }
    if (confirmLogout) {
        ConfirmDialog("Log out?", null, "Log out", { app.account.signOut(callServer = true) }, { confirmLogout = false })
    }
    if (deactivating) {
        TextInputDialog(
            title = localized(alochat.app.R.string.deactivate_account),
            label = localized(alochat.app.R.string.password),
            confirm = localized(alochat.app.R.string.deactivate),
            singleLine = true,
            password = true,
            maxLength = 12,
            onConfirm = { pw ->
                scope.act(snack) {
                    app.api.post<Ok>("/me/deactivate", json("password" to pw))
                    app.account.signOut("Your account is deactivated. Sign in to restore it.")
                }
            },
            onDismiss = { deactivating = false },
        )
    }
    if (deleting) {
        TextInputDialog(
            title = localized(alochat.app.R.string.delete_account),
            label = localized(alochat.app.R.string.password),
            confirm = localized(alochat.app.R.string.delete_forever),
            singleLine = true,
            password = true,
            maxLength = 12,
            onConfirm = { pw ->
                scope.act(snack) {
                    app.api.call("DELETE", "/me", app.api.jsonBody(json("password" to pw)), Ok.serializer())
                    app.account.signOut()
                }
            },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun Row(text: String, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(text) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
fun PasswordField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, supporting: String? = null) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 12) onChange(it) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Hide" else "Show")
            }
        },
        supportingText = supporting?.let { { Text(it) } },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun ChangePasswordScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val valid = old.isNotEmpty() && new.length in 8..12 && new == confirm
    Scaffold(topBar = { BackTopBar("Change password", nav::back) }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PasswordField(old, { old = it }, "Current password")
            PasswordField(new, { new = it }, "New password", supporting = "8–12 characters")
            PasswordField(confirm, { confirm = it }, "Repeat new password",
                supporting = if (confirm.isNotEmpty() && confirm != new) "Passwords don't match" else null)
            Button(
                onClick = {
                    busy = true
                    scope.act(snack) {
                        try {
                            app.account.changePassword(old, new)
                            snack.showSnackbar(localized(alochat.app.R.string.password_changed))
                            nav.back()
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = valid && !busy,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text(localized(alochat.app.R.string.change_password)) }
        }
    }
}

@Composable
fun SessionsScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val items = remember { mutableStateListOf<SessionInfo>() }
    var loaded by remember { mutableStateOf(false) }
    suspend fun load() {
        runCatching { app.api.get<List<SessionInfo>>("/me/sessions") }.onSuccess { items.clear(); items.addAll(it) }
        loaded = true
    }
    LaunchedEffect(Unit) { load() }
    alochat.core.ui.AutoRefresh(20_000) { load() }
    Scaffold(topBar = { BackTopBar("Active sessions", nav::back) }) { pad ->
        if (!loaded) LoadingBox(Modifier.padding(pad)) else LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
            items(items, key = { it.id }) { s ->
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.Devices, null) },
                    headlineContent = { Text(s.device.ifBlank { "Unknown device" }) },
                    supportingContent = {
                        Text(if (s.current) "This device" else "${s.ip} · active ${relativeTime(s.lastSeen)}")
                    },
                    trailingContent = {
                        if (!s.current) {
                            alochat.core.ui.TextAction("End", {
                                scope.act(snack) { app.api.delete<Ok>("/me/sessions/${s.id}"); load() }
                            })
                        }
                    },
                )
            }
            if (items.size > 1) {
                item {
                    OutlinedButton(
                        onClick = { scope.act(snack) { app.api.delete<Ok>("/me/sessions"); load() } },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) { Text(localized(alochat.app.R.string.end_all_other_sessions)) }
                }
            }
        }
    }
}

// ---------- tickets ----------

@Composable
fun TicketsScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val items = remember { mutableStateListOf<Ticket>() }
    var loaded by remember { mutableStateOf(false) }
    suspend fun load() {
        runCatching { app.api.get<List<Ticket>>("/tickets") }.onSuccess { items.clear(); items.addAll(it) }
        loaded = true
    }
    LaunchedEffect(Unit) { load() }
    LaunchedEffect(Unit) { app.realtime.events.collect { if (it.type.startsWith("ticket.")) load() } }
    alochat.core.ui.AutoRefresh(15_000) { load() }
    Scaffold(
        topBar = { BackTopBar("Support", nav::back) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = nav::newTicket,
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text(localized(alochat.app.R.string.new_ticket)) },
            )
        },
    ) { pad ->
        when {
            !loaded -> LoadingBox(Modifier.padding(pad))
            items.isEmpty() -> MessageBox(Icons.Rounded.SupportAgent, "No tickets", Modifier.padding(pad).fillMaxSize())
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
                items(items, key = { it.id }) { t -> TicketRow(t) { nav.ticket(t.id) } }
            }
        }
    }
}

@Composable
fun TicketRow(t: Ticket, subtitle: String? = null, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(t.subject, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        supportingContent = { Text(subtitle ?: "Updated ${relativeTime(t.updatedAt)}") },
        trailingContent = { StatusChip(t.status) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
fun StatusChip(status: String) {
    val open = status == "open"
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (open) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            if (open) "Open" else "Closed",
            style = MaterialTheme.typography.labelMedium,
            color = if (open) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun NewTicketScreen(nav: Nav, appeal: Boolean = false, onCreated: ((Ticket) -> Unit)? = null) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Scaffold(topBar = { BackTopBar(if (appeal) "Appeal" else "New ticket", nav::back) }) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!appeal) {
                OutlinedTextField(
                    subject, { if (it.length <= 120) subject = it },
                    label = { Text(localized(alochat.app.R.string.subject)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                text, { if (it.length <= 4000) text = it },
                label = { Text(if (appeal) "Why should your account be restored?" else "Message") },
                minLines = 6,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    busy = true
                    scope.act(snack) {
                        try {
                            val t: Ticket = app.api.post(
                                "/tickets",
                                json("kind" to if (appeal) "appeal" else "support", "subject" to subject, "text" to text),
                            )
                            if (onCreated != null) onCreated(t) else nav.replaceWithTicket(t.id)
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = text.isNotBlank() && !busy,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text(localized(alochat.app.R.string.send)) }
        }
    }
}

@Composable
fun TicketScreen(id: Long, nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var ticket by remember { mutableStateOf<Ticket?>(null) }
    var text by remember { mutableStateOf("") }
    suspend fun load() { runCatching { app.api.get<Ticket>("/tickets/$id") }.onSuccess { ticket = it } }
    LaunchedEffect(id) {
        load()
        app.realtime.events.collect { if (it.type == "ticket.message" && it.long("ticket_id") == id) load() }
    }
    // the socket is closed for banned accounts (appeals), so poll too
    alochat.core.ui.AutoRefresh(4_000, id) { load() }
    val t = ticket
    Scaffold(
        topBar = { BackTopBar(t?.subject ?: "", nav::back, subtitle = t?.let { if (it.status == "open") "Open" else "Closed" }) },
        bottomBar = {
            if (t?.status == "open") {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    androidx.compose.foundation.layout.Row(
                        Modifier.navigationBarsPadding().imePadding().padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextField(
                            text, { if (it.length <= 4000) text = it },
                            placeholder = { Text(localized(alochat.app.R.string.reply)) },
                            maxLines = 5,
                            shape = RoundedCornerShape(24.dp),
                            colors = TextFieldDefaults.colors(
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        FilledIconButton(
                            onClick = { scope.act(snack) { ticket = app.api.post("/tickets/$id/messages", json("text" to text)); text = "" } },
                            enabled = text.isNotBlank(),
                        ) { Icon(Icons.AutoMirrored.Rounded.Send, "Send") }
                    }
                }
            }
        },
    ) { pad ->
        if (t == null) LoadingBox(Modifier.padding(pad)) else TicketThread(t, pad)
    }
}

@Composable
fun TicketThread(t: Ticket, pad: PaddingValues, staffView: Boolean = false) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = pad.calculateTopPadding() + 8.dp,
            bottom = pad.calculateBottomPadding() + 8.dp,
            start = 12.dp,
            end = 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(t.messages.orEmpty(), key = { it.id }) { m ->
            val mine = if (staffView) m.staff else !m.staff
            Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                Column(
                    Modifier.widthIn(max = 320.dp)
                        .background(
                            if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            RoundedCornerShape(20.dp),
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (m.staff) {
                        Text(localized(alochat.app.R.string.support), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(m.text, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "${fullDate(m.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

fun dmPolicyLabel(p: String) = when (p) {
    "followers", "friends" -> "Friends"
    "nobody" -> "Nobody"
    else -> "Everyone"
}

/** A privacy setting row: title + current choice. */
private class CollapsibleScope {
    val rows = mutableListOf<@Composable (Shape) -> Unit>()
    fun item(row: @Composable (shape: Shape) -> Unit) { rows += row }
}

/** MD3 Expressive collapsible segmented section: 20 dp card when collapsed, segmented group when expanded. */
@Composable
private fun CollapsibleSection(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    initiallyExpanded: Boolean = false,
    content: CollapsibleScope.() -> Unit,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val motion = MaterialTheme.motionScheme
    val arrow by animateFloatAsState(if (expanded) 180f else 0f, motion.fastSpatialSpec(), label = localized(alochat.app.R.string.arrow))
    val headerShape = if (expanded) {
        androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
    } else {
        androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    }
    val scope = CollapsibleScope().apply(content)
    Column(Modifier.fillMaxWidth()) {
        Surface(
            onClick = { expanded = !expanded },
            shape = headerShape,
            color = if (expanded) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ListItem(
                leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
                supportingContent = { Text(subtitle, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                trailingContent = { Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.rotate(arrow)) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                scope.rows.forEachIndexed { i, row ->
                    val bottom = if (i == scope.rows.lastIndex) 20.dp else 4.dp
                    row(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = bottom, bottomEnd = bottom))
                }
            }
        }
    }
}

@kotlinx.serialization.Serializable
data class MyReportItem(
    val id: Long = 0,
    val targetType: String = "",
    val targetId: Long = 0,
    val reason: String = "",
    val status: String = "open",
    val createdAt: String? = null,
)

@Composable
fun MyReportsScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<MyReportItem>?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    suspend fun load() {
        runCatching { list = app.api.get("/me/reports") }
    }
    LaunchedEffect(Unit) { load() }
    alochat.core.ui.AutoRefresh(20_000) { load() }

    Scaffold(topBar = { BackTopBar("My reports", nav::back) }) { pad ->
        alochat.core.ui.RefreshBox(
            refreshing = refreshing,
            onRefresh = { scope.launch { refreshing = true; load(); refreshing = false } },
            modifier = Modifier.padding(pad).fillMaxSize(),
        ) {
            val items = list
            when {
                items == null -> alochat.core.ui.LoadingBox(Modifier.fillMaxSize())
                items.isEmpty() -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Alignment.Center) {
                    Text(localized(alochat.app.R.string.you_haven_t_sent_any_reports), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> {
                    val resolved = items.count { it.status == "resolved" }
                    val pending = items.count { it.status == "open" }
                    val dismissed = items.count { it.status == "dismissed" }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                        Card(
                            Modifier.fillMaxWidth().padding(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                listOf(
                                    "Total" to "${items.size}",
                                    "Removed" to "$resolved",
                                    "Under review" to "$pending",
                                    "No violation" to "$dismissed",
                                ).forEach { (l, v) ->
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(v, style = MaterialTheme.typography.titleMedium)
                                        Text(l, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        alochat.core.ui.SegmentedGroup(title = localized(alochat.app.R.string.history)) {
                            items.forEach { r ->
                                val statusText = when (r.status) {
                                    "resolved" -> "Content removed"
                                    "dismissed" -> "No violations found"
                                    else -> "Under review"
                                }
                                val target = r.targetType.replace('_', ' ').replaceFirstChar { it.uppercase() } + " #${r.targetId}"
                                item { s ->
                                    SegmentRow(
                                        s,
                                        title = target,
                                        icon = Icons.Rounded.Flag,
                                        overline = statusText + (r.createdAt?.let { " · ${alochat.core.relativeTime(it)}" } ?: ""),
                                        subtitle = r.reason.ifBlank { null },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun statusLabel(strikes: Int) = when {
    strikes == 0 -> "Good standing"
    strikes == 1 -> "First violation"
    strikes < 6 -> "Repeated violations"
    else -> "Ban warning"
}

@Composable
fun AccountStatusScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<AccountStatus?>(null) }
    var appealing by remember { mutableStateOf<Pair<Long, String>?>(null) }
    LaunchedEffect(Unit) {
        runCatching { app.api.get<AccountStatus>("/me/status") }.onSuccess { status = it }
        app.realtime.events.collect { if (it.type == "account.update") runCatching { status = app.api.get("/me/status") } }
    }
    alochat.core.ui.AutoRefresh(20_000) { status = app.api.get("/me/status") }
    Scaffold(topBar = { BackTopBar("Account status", nav::back) }) { pad ->
        val s = status
        val ro = currentMe()?.readonly
        if (s == null) LoadingBox(Modifier.padding(pad)) else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 32.dp)) {
            if (ro != null) item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(localized(alochat.app.R.string.read_only_mode), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            (if (ro.until != null) "Until ${fullDate(ro.until)}. " else "Until aloChat lifts it. ") +
                                "Your account can view content, but can't post, comment, message, react or follow, because of repeated violations of the Community Guidelines.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
            item {
                val warn = s.level == "warning"
                val good = s.level == "good"
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            warn -> MaterialTheme.colorScheme.errorContainer
                            good -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.tertiaryContainer
                        }
                    ),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Icon(if (warn) Icons.Rounded.Warning else if (good) Icons.Rounded.CheckCircle else Icons.Rounded.Shield, null, Modifier.size(32.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(statusLabel(s.active), style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                good -> "Your account has no active strikes."
                                warn -> "Your account is close to a permanent ban. ${s.limit - s.active} more strike${if (s.limit - s.active == 1) "" else "s"} will suspend it."
                                else -> "Strikes expire 90 days after they're issued."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(16.dp))
                        LinearWavyProgressIndicatorCompat(s.active / s.limit.toFloat())
                        Spacer(Modifier.height(6.dp))
                        Text("${s.active} of ${s.limit} active strikes", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    StatusRow("Good standing", "No active strikes", s.active == 0)
                    StatusRow("First violation", "1 strike", s.active == 1)
                    StatusRow("Repeated violations", "2–5 strikes", s.active in 2..5)
                    StatusRow("Ban warning", "6–7 strikes", s.active in 6..7)
                    StatusRow("Permanent ban", "${s.limit} strikes", false)
                }
            }
            if (s.strikes.isNotEmpty()) {
                item { SectionLabel("History") }
                items(s.strikes, key = { it.id }) { st ->
                    ListItem(
                        headlineContent = { Text(st.summary.ifBlank { "Strike" }) },
                        supportingContent = {
                            Text(
                                (if (st.reason.isNotBlank()) "Reason: ${st.reason}\n" else "") +
                                    "${dateOnly(st.createdAt)} · " + if (st.active) "expires ${dateOnly(st.expiresAt)}" else "expired"
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Rounded.Warning, null, tint = if (st.active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        trailingContent = if (st.active) {
                            { TextButton(onClick = { appealing = st.id to st.summary }) { Text(localized(alochat.app.R.string.appeal)) } }
                        } else null,
                    )
                }
            }
        }
    }
    appealing?.let { (strikeId, strikeSummary) ->
        var text by remember(strikeId) { mutableStateOf("") }
        var busy by remember(strikeId) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!busy) appealing = null },
            title = { Text(localized(alochat.app.R.string.appeal_strike)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strikeSummary.ifBlank { "Strike" }, style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(4000) },
                        label = { Text(localized(alochat.app.R.string.why_should_this_strike_be_removed)) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = text.isNotBlank() && !busy,
                    onClick = {
                        busy = true
                        scope.act(snack) {
                            try {
                                val created = app.api.post<Ticket>("/tickets", json("kind" to "content", "strike_id" to strikeId, "text" to text.trim()))
                                appealing = null
                                nav.ticket(created.id)
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { if (busy) LoadingIndicator(Modifier.size(20.dp)) else Text(localized(alochat.app.R.string.send)) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { appealing = null }) { Text(localized(alochat.app.R.string.cancel)) } },
        )
    }
}

@Composable
private fun StatusRow(title: String, sub: String, current: Boolean) {
    ListItem(
        headlineContent = { Text(title, fontWeight = if (current) androidx.compose.ui.text.font.FontWeight.Bold else null) },
        supportingContent = { Text(sub) },
        trailingContent = { if (current) Icon(Icons.Rounded.CheckCircle, "Current", tint = MaterialTheme.colorScheme.primary) },
        colors = if (current) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) else ListItemDefaults.colors(),
        modifier = Modifier.clip(RoundedCornerShape(16.dp)),
    )
}

@Composable
private fun LinearWavyProgressIndicatorCompat(p: Float) =
    androidx.compose.material3.LinearWavyProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())

@Composable
fun ExperimentalScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val s by app.prefs.state.collectAsState()
    // a .ttf / .otf from the phone: checked, previewed, and only then copied into the app and used everywhere
    var preview by remember { mutableStateOf<FontPreview?>(null) }
    val fontPicker = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.act(snack) {
            preview?.file?.delete()
            preview = withContext(Dispatchers.IO) { loadFont(ctx, uri) }
        }
    }
    preview?.let { p ->
        FontPreviewDialog(p,
            onApply = {
                preview = null
                scope.act(snack) {
                    withContext(Dispatchers.IO) {
                        val dest = app.prefs.fontFile
                        dest.delete()
                        if (!p.file.renameTo(dest)) { p.file.copyTo(dest, overwrite = true); p.file.delete() }
                    }
                    app.prefs.update { it.copy(fontName = p.name, fontStamp = System.currentTimeMillis()) }
                    snack.showSnackbar(localized(alochat.app.R.string.font_applied))
                }
            },
            onDismiss = { p.file.delete(); preview = null },
        )
    }
    Scaffold(topBar = { BackTopBar("Experimental", nav::back) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())) {
            SectionLabel("Font")
            ListItem(
                headlineContent = { Text(localized(alochat.app.R.string.app_font)) },
                supportingContent = { Text(s.fontName ?: "Google Sans Flex (default)") },
                trailingContent = { Icon(Icons.Rounded.FontDownload, null) },
                modifier = Modifier.clickable {
                    fontPicker.launch(arrayOf("font/ttf", "font/otf", "font/sfnt", "font/*", "application/x-font-ttf", "application/x-font-otf", "application/font-sfnt", "application/vnd.ms-opentype", "application/octet-stream"))
                },
            )
            if (s.fontName != null) ListItem(
                headlineContent = { Text(localized(alochat.app.R.string.reset_font)) },
                supportingContent = { Text(localized(alochat.app.R.string.back_to_google_sans_flex)) },
                trailingContent = { Icon(Icons.Rounded.RestartAlt, null) },
                modifier = Modifier.clickable {
                    app.prefs.fontFile.delete()
                    app.prefs.update { it.copy(fontName = null, fontStamp = System.currentTimeMillis()) }
                },
            )
            SectionLabel("Camera")
            Toggle("1080p recording", "Default is 720p", s.quality1080) { v -> app.prefs.update { it.copy(quality1080 = v) } }
            Toggle("60 fps (Camera2)", "Used when the camera supports it", s.fps60) { v -> app.prefs.update { it.copy(fps60 = v) } }
            SectionLabel("Display")
            Toggle("Show IDs", "Show user IDs on profiles", s.showIds) { v -> app.prefs.update { it.copy(showIds = v) } }
            Toggle("Show region", "Flag and country code on new posts, videos and accounts", s.showRegion) { v -> app.prefs.update { it.copy(showRegion = v) } }
            Toggle("Watermark on saved media", "Adds “aloChat · @author” to photos and videos you save", s.watermark) { v -> app.prefs.update { it.copy(watermark = v) } }
            Toggle("Exact date and time", "Use your phone's date and time format instead of “5m”", s.absoluteTime) { v -> app.prefs.update { it.copy(absoluteTime = v) } }
            SectionLabel("Chats")
            Toggle("Hide voice button", "Show the send button instead of the microphone", s.hideVoice) { v -> app.prefs.update { it.copy(hideVoice = v) } }
        }
    }
}

@Composable
private fun Toggle(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(sub) },
        trailingContent = { Switch(value, onChange) },
        modifier = Modifier.clickable { onChange(!value) },
    )
}
/**
 * Details of a System notice: what was removed, the strike, and the appeal — its status and result
 * (approved / rejected) live here too. Opened from System notifications everywhere.
 */
@Composable
fun NoticeScreen(id: Long, text: String, strike: Boolean, date: String, nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<alochat.core.NoticeDetail?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var appealing by remember { mutableStateOf(false) }
    var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(id, tick) {
        runCatching { app.api.get<alochat.core.NoticeDetail>("/me/notices/$id") }.onSuccess { detail = it }
        loaded = true
    }
    LaunchedEffect(Unit) { app.realtime.events.collect { if (it.type == "notification" || it.type == "ticket.message") tick++ } }
    alochat.core.ui.AutoRefresh(15_000, id) { tick++ }
    val n = detail?.notice
    val body = n?.text ?: text
    val isStrike = n?.strike ?: strike
    val appeal = detail?.appeal
    Scaffold(topBar = { BackTopBar(if (isStrike) "Strike" else "Notice", nav::back) }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = if (isStrike) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(Modifier.padding(20.dp).fillMaxWidth()) {
                    Icon(if (isStrike) Icons.Rounded.Warning else Icons.Rounded.Shield, null, Modifier.size(32.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(body, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(fullDate(n?.createdAt ?: date), style = MaterialTheme.typography.labelMedium)
                }
            }
            if (detail?.canAppeal == true || isStrike) Text(
                if (isStrike) "Strikes expire after 90 days. 8 active strikes lead to a permanent ban."
                else "This removal didn't add a strike to your account.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (appeal != null) {
                // appeal status and result
                val (title, color) = when (appeal.outcome) {
                    "approved" -> "Appeal approved" to MaterialTheme.colorScheme.primary
                    "rejected" -> "Appeal rejected — the decision stays" to MaterialTheme.colorScheme.error
                    else -> (if (appeal.status == "open") "Appeal under review" else "Appeal closed") to MaterialTheme.colorScheme.onSurface
                }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(16.dp).fillMaxWidth()) {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = color)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { nav.ticket(appeal.ticketId) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text(localized(alochat.app.R.string.view_appeal)) }
                    }
                }
            }
            when {
                !loaded -> LoadingIndicator()
                appeal == null && detail?.canAppeal == true ->
                    Button(onClick = { appealing = true }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text(localized(alochat.app.R.string.submit_an_appeal)) }
            }
            OutlinedButton(onClick = nav::accountStatus, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text(localized(alochat.app.R.string.account_status)) }
        }
    }
    if (appealing) {
        TextInputDialog(localized(alochat.app.R.string.appeal), label = localized(alochat.app.R.string.why_was_this_a_mistake), confirm = localized(alochat.app.R.string.send), onConfirm = { msg ->
            scope.act(snack) {
                val t: Ticket = app.api.post("/tickets", json("kind" to "content", "notice_id" to id, "text" to msg))
                tick++
                nav.ticket(t.id)
            }
        }, onDismiss = { appealing = false })
    }
}private val SCALES = listOf(0.85f, 0.9f, 1f, 1.1f, 1.2f)

/** Picks the whole-app zoom; the change is applied right away. */
@Composable
private fun ScaleDialog(current: Float, onPick: (Float) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localized(alochat.app.R.string.app_scale)) },
        text = {
            Column {
                SCALES.forEach { v ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(v) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = kotlin.math.abs(current - v) < 0.01f, onClick = { onPick(v) })
                        Text("${(v * 100).roundToInt()}%" + if (v == 1f) " · default" else "")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.done)) } },
    )
}

/**
 * Two-step verification with your own 6-digit PIN (typed twice), asked when you sign in on a new device.
 * Needs the password. When it's already on, this sets a new PIN.
 */
@Composable
private fun TwoStepDialog(changing: Boolean, onDismiss: () -> Unit, onConfirm: (pin: String, password: String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val pinOk = pin.length == 6 && pin == pin2
    val digits = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (changing) "Change PIN" else "Two-step verification") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (changing) "Choose a new 6-digit PIN." else "Choose a 6-digit PIN. You'll enter it when you sign in on a new device. Forgot it? Your recovery code turns it off.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    pin, { v -> pin = v.filter(Char::isDigit).take(6) }, label = { Text(localized(alochat.app.R.string.pin)) }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), keyboardOptions = digits,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    pin2, { v -> pin2 = v.filter(Char::isDigit).take(6) }, label = { Text(localized(alochat.app.R.string.repeat_pin)) }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), keyboardOptions = digits,
                    isError = pin2.length == 6 && pin2 != pin,
                    supportingText = { if (pin2.length == 6 && pin2 != pin) Text(localized(alochat.app.R.string.pins_don_t_match)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    password, { if (it.length <= 64) password = it }, label = { Text(localized(alochat.app.R.string.password)) }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pin, password) }, enabled = pinOk && password.isNotEmpty()) {
                Text(if (changing) "Save" else "Turn on")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}

/** A picked font waiting for Apply: the checked file in the cache, its name, and which scripts it covers. */
class FontPreview(val file: java.io.File, val name: String, val family: androidx.compose.ui.text.font.FontFamily, val latin: Boolean, val cyrillic: Boolean)

/** Reads a picked file into the cache and checks it really is a font. */
private fun loadFont(ctx: android.content.Context, uri: android.net.Uri): FontPreview {
    val name = ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: "Custom font"
    // a new name each time: font caches are keyed by path, so a reused path could show the previous font
    ctx.cacheDir.listFiles { f -> f.name.startsWith("font_preview_") }?.forEach { it.delete() }
    val tmp = java.io.File(ctx.cacheDir, "font_preview_${System.nanoTime()}")
    ctx.contentResolver.openInputStream(uri)?.use { input ->
        tmp.outputStream().use { out ->
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > 30L * 1024 * 1024) { tmp.delete(); throw alochat.core.ApiException(0, "This font is too large") }
                out.write(buf, 0, n)
            }
        }
    } ?: throw alochat.core.ApiException(0, "Couldn't open the file")
    // Typeface.Builder returns null for anything that isn't a valid TrueType/OpenType font
    val tf = android.graphics.Typeface.Builder(tmp).build()
    if (tf == null) {
        tmp.delete()
        throw alochat.core.ApiException(0, "This file isn't a font (TTF or OTF)")
    }
    // hasGlyph is true only for glyphs in this font (not the system fallback)
    val paint = android.graphics.Paint().apply { typeface = tf }
    val has = { chars: String -> chars.all { paint.hasGlyph(it.toString()) } }
    return FontPreview(
        tmp, name.substringBeforeLast('.').ifBlank { name },
        androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(tmp)),
        latin = has("AaZz"), cyrillic = has("АаЯяЁё"),
    )
}

@Composable
private fun FontPreviewDialog(p: FontPreview, onApply: () -> Unit, onDismiss: () -> Unit) {
    val f = p.family
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(p.name, fontFamily = f, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(localized(alochat.app.R.string.aa), fontFamily = f, style = MaterialTheme.typography.displaySmall)
                        Text(localized(alochat.app.R.string.abcdefghijklmnopqrstuvwxyz_nabcdefghijklmnopqrstuvwxyz), fontFamily = f, style = MaterialTheme.typography.bodyLarge)
                        Text(localized(alochat.app.R.string.n), fontFamily = f, style = MaterialTheme.typography.bodyLarge)
                        Text(localized(alochat.app.R.string.text_0123456789), fontFamily = f, style = MaterialTheme.typography.bodyMedium)
                        Text(localized(alochat.app.R.string.the_quick_brown_fox_jumps_over_the_lazy_dog), fontFamily = f, style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        Text("Съешь же ещё этих мягких французских булок, да выпей чаю.", fontFamily = f, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val missing = listOfNotNull(if (!p.latin) "Latin" else null, if (!p.cyrillic) "Cyrillic" else null)
                if (missing.isNotEmpty()) Text(
                    "No ${missing.joinToString(" or ")} letters in this font: the system font is used for them.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = { Button(onClick = onApply, shapes = ButtonDefaults.shapes()) { Text(localized(alochat.app.R.string.apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
    )
}

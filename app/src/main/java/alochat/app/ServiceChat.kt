package alochat.app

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import alochat.core.ui.LoadingBox
import alochat.core.ui.MessageBox
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import alochat.core.ServiceMessage
import alochat.core.ServicePage
import alochat.core.clockTime
import alochat.core.listTime
import alochat.core.type

/** The "aloChat" service chat avatar: not a person, the platform itself. */
@Composable
fun ServiceAvatar(size: Dp) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(size * 0.5f))
        }
    }
}

@Composable
private fun ServiceTitle(style: androidx.compose.ui.text.TextStyle) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(localized(alochat.app.R.string.alochat), style = style, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.Verified, "Official", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
    }
}

/** Row always on top of the Messages list; while there are no alerts yet it just says what the chat is for. */
@Composable
fun ServiceRow(page: ServicePage, onClick: () -> Unit) {
    val last = page.messages.firstOrNull()
    ListItem(
        leadingContent = { ServiceAvatar(52.dp) },
        headlineContent = { ServiceTitle(MaterialTheme.typography.titleMedium) },
        supportingContent = {
            Text(
                last?.text?.lineSequence()?.first() ?: "Security alerts about your account", maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (page.unread > 0) FontWeight.SemiBold else null,
                color = if (page.unread > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                if (last != null) Text(listTime(last.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (page.unread > 0) {
                    Spacer(Modifier.height(6.dp))
                    Badge(containerColor = MaterialTheme.colorScheme.primary) { Text("${page.unread}") }
                }
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** Read-only chat with aloChat: security alerts (sign-ins, two-step verification, password) and important notices. */
@Composable
fun ServiceChatScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val items = remember { mutableStateListOf<ServiceMessage>() }
    var loaded by remember { mutableStateOf(false) }
    suspend fun load() {
        runCatching { app.api.get<ServicePage>("/me/service") }.onSuccess { items.clear(); items.addAll(it.messages) }
        loaded = true
        runCatching { app.api.post<alochat.core.Ok>("/me/service/read") }
    }
    LaunchedEffect(Unit) {
        load()
        app.realtime.events.collect { if (it.type in setOf("service.message", "service.edited", "service.deleted", "service.cleared")) load() }
    }
    Scaffold(topBar = {
        androidx.compose.material3.TopAppBar(
            navigationIcon = {
                androidx.compose.material3.IconButton(onClick = nav::back) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                }
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ServiceAvatar(36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        ServiceTitle(MaterialTheme.typography.titleMedium)
                        Text(localized(alochat.app.R.string.official_notifications), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
        )
    }) { pad ->
        if (!loaded) LoadingBox(Modifier.padding(pad).fillMaxSize())
        else LazyColumn(
            Modifier.fillMaxSize(), reverseLayout = true,
            contentPadding = PaddingValues(top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 16.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(items, key = { it.id }) { m ->
                Column(
                    Modifier.widthIn(max = 320.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    val code = if (m.kind == "login_code") Regex("\\b(\\d{6})\\b").find(m.text)?.value else null
                    if (code != null) {
                        // tap the code to copy it
                        Row(
                            Modifier.clip(RoundedCornerShape(10.dp)).clickable { ctx.copyText(code, "Code copied") }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(code, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Icon(Icons.Rounded.ContentCopy, "Copy", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(m.text.substringAfter("\n").trim(), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(alochat.core.ui.linkify(m.text), style = MaterialTheme.typography.bodyLarge)
                    }
                    Text(clockTime(m.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End))
                }
            }
            if (items.isEmpty()) item {
                MessageBox(
                    Icons.Rounded.Shield, "No security alerts", Modifier.fillMaxWidth().padding(vertical = 64.dp),
                    text = "aloChat tells you here about new sign-ins, two-step verification and password changes",
                )
            }
        }
    }
}


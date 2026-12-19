package alochat.app

import androidx.compose.material.icons.rounded.PushPin
import alochat.core.ui.LocalSnack
import alochat.core.ui.act

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import alochat.core.Gift
import alochat.core.GiftType
import alochat.core.Ok
import alochat.core.Profile
import alochat.core.Wallet
import alochat.core.json
import alochat.core.name
import alochat.core.relativeTime
import alochat.core.type
import alochat.core.ui.Avatar
import alochat.core.ui.LoadingBox
import alochat.core.ui.MessageBox
import alochat.core.ui.GiftView

/** The in-app currency mark. */
const val SPARK = "✦"

fun sparks(n: Long): String = "$SPARK " + "%,d".format(n)

private fun GiftType.preview() = Gift(id = -id, type = this, number = 0)

// ---------- wallet ----------

@Composable
fun WalletScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var wallet by remember { mutableStateOf<Wallet?>(null) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    suspend fun load() { runCatching { wallet = app.api.get("/wallet") } }
    LaunchedEffect(Unit) { load() }
    alochat.core.ui.AutoRefresh(15_000) { load() }
    LaunchedEffect(Unit) { app.realtime.events.collect { if (it.type == "wallet.update") load() } }

    var walletRefreshing by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    if (sending) SendSparksSheet(onDismiss = { sending = false; scope.launch { load() } })
    Scaffold(topBar = { BackTopBar("Wallet", nav::back) }) { pad ->
        val w = wallet
        if (w == null) { LoadingBox(Modifier.padding(pad).fillMaxSize()); return@Scaffold }
        alochat.core.ui.RefreshBox(walletRefreshing, {
            walletRefreshing = true
            scope.launch { load(); app.account.refreshMe(); walletRefreshing = false }
        }, Modifier.padding(pad)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    Column(Modifier.padding(24.dp)) {
                        Text(localized(alochat.app.R.string.balance), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(sparks(w.balance), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(localized(alochat.app.R.string.sparks), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { sending = true }, enabled = w.balance > 0, shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Send, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(localized(alochat.app.R.string.send))
                        }
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        code, { if (it.length <= 24) code = it.uppercase() },
                        label = { Text(localized(alochat.app.R.string.activation_code)) },
                        placeholder = { Text(localized(alochat.app.R.string.xxxx_xxxx_xxxx_xxxx)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            busy = true
                            scope.act(snack) {
                                try {
                                    val r: kotlinx.serialization.json.JsonObject = app.api.post("/wallet/redeem", json("code" to code))
                                    code = ""
                                    load()
                                    app.account.refreshMe()
                                    snack.showSnackbar("+${r["amount"]} Sparks")
                                } finally { busy = false }
                            }
                        },
                        enabled = code.count { it.isLetterOrDigit() } >= 16 && !busy,
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(localized(alochat.app.R.string.redeem)) }
                }
            }
            item {
                Text(localized(alochat.app.R.string.history), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 4.dp))
            }
            if (w.history.isEmpty()) item {
                Text(localized(alochat.app.R.string.no_transactions_yet), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
            items(w.history, key = { it.id }) { t ->
                ListItem(
                    headlineContent = {
                        Text(
                            when (t.kind) {
                                "redeem" -> "Activation code"
                                "grant" -> t.note.ifBlank { "From aloChat" }
                                "transfer" -> t.note
                                "gift_buy" -> "Gift: ${t.note}"
                                "upgrade" -> t.note
                                else -> t.note
                            },
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = { Text(relativeTime(t.createdAt)) },
                    trailingContent = {
                        Text(
                            (if (t.amount > 0) "+" else "−") + "%,d".format(kotlin.math.abs(t.amount)),
                            fontWeight = FontWeight.SemiBold,
                            color = if (t.amount > 0) androidx.compose.ui.graphics.Color(0xFF66BB6A) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }
        }
    }
}

// ---------- gift shop ----------

@Composable
fun GiftShopSheet(to: Profile, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val me by app.store.me.collectAsState()
    var catalog by remember { mutableStateOf<List<GiftType>?>(null) }
    var picked by remember { mutableStateOf<GiftType?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { catalog = app.api.get("/gifts/catalog") } }
    val balance = me?.balance ?: 0
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (to.id == me?.id) "Gift for yourself" else "Gift for ${to.name()}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(sparks(balance), Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(12.dp))
            val list = catalog
            when {
                list == null -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { LoadingIndicator() }
                list.isEmpty() -> Text(localized(alochat.app.R.string.no_gifts_yet), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 32.dp))
                else -> list.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        row.forEach { t ->
                            val soldOut = t.supply != null && t.sold >= t.supply!!
                            val sel = picked?.id == t.id
                            Column(
                                Modifier.weight(1f).clickable(enabled = !soldOut) { picked = t }
                                    .border(if (sel) 2.dp else 0.dp, if (sel) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(20.dp)),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                GiftView(t.preview(), Modifier.fillMaxWidth(), animate = sel)
                                Text(t.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                Text(
                                    if (soldOut) "Sold out" else sparks(t.price),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (soldOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                                if (t.supply != null && !soldOut) Text(
                                    "${t.supply!! - t.sold} of ${t.supply} left", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            val p = picked
            if (p != null) {
                OutlinedTextField(
                    message, { if (it.length <= 200) message = it },
                    label = { Text(localized(alochat.app.R.string.message)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Button(
                    onClick = {
                        busy = true
                        scope.act(snack) {
                            try {
                                app.api.post<Gift>("/gifts/buy", json("type_id" to p.id, "to_user_id" to to.id, "message" to message.trim()))
                                app.account.refreshMe()
                                onDismiss()
                                snack.showSnackbar(if (to.id == me?.id) "Gift added to your profile" else "Gift sent")
                            } finally { busy = false }
                        }
                    },
                    enabled = !busy && balance >= p.price,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(52.dp),
                ) {
                    if (busy) LoadingIndicator(Modifier.size(24.dp))
                    else Text(if (balance >= p.price) "Send for ${sparks(p.price)}" else "Not enough Sparks")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ---------- gifts on profiles ----------

fun LazyListScope.giftGrid(gifts: List<Gift>?, onOpen: (Gift) -> Unit) {
    when {
        gifts == null -> item { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { LoadingIndicator() } }
        gifts.isEmpty() -> item { MessageBox(Icons.Rounded.CardGiftcard, "No gifts yet", Modifier.fillMaxWidth().padding(top = 32.dp)) }
        else -> {
            val rows = gifts.chunked(3)
            items(rows.size) { r ->
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows[r].forEach { g ->
                        Column(Modifier.weight(1f).clickable { onOpen(g) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                GiftView(g, Modifier.fillMaxWidth(), animate = g.upgraded)
                                if (g.hidden) Icon(Icons.Rounded.VisibilityOff, "Hidden", Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp))
                                if (g.pinned) Icon(Icons.Rounded.PushPin, "Pinned", Modifier.align(Alignment.TopStart).padding(6.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                if (g.upgraded) "${g.type.name} #${g.number}" else g.type.name,
                                style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    repeat(3 - rows[r].size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
fun GiftDetailSheet(initial: Gift, nav: Nav, onChanged: () -> Unit, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val me by app.store.me.collectAsState()
    var gift by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var confirmUpgrade by remember { mutableStateOf(false) }
    var transferring by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(initial.id) { runCatching { gift = app.api.get("/gifts/${initial.id}") } }
    val mine = gift.owner?.id == me?.id

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.padding(horizontal = 24.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedContent(
                gift.upgraded,
                transitionSpec = { (scaleIn(spring(dampingRatio = 0.45f, stiffness = 200f), initialScale = 0.4f) + fadeIn()) togetherWith fadeOut() },
                label = localized(alochat.app.R.string.upgrade),
            ) { upgraded -> GiftView(gift.copy(upgraded = upgraded), Modifier.fillMaxWidth(0.7f)) }
            Spacer(Modifier.height(16.dp))
            Text(gift.type.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                if (gift.upgraded) "Collectible #${gift.number}" + (gift.type.supply?.let { " of $it" } ?: "")
                else "Gift #${gift.number}" + (gift.type.supply?.let { " of $it" } ?: ""),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (gift.upgraded) {
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOfNotNull("Model" to gift.model, "Backdrop" to gift.backdrop, "Symbol" to gift.symbol).forEach { (label, a) ->
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.weight(1f)) {
                            Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(a?.name ?: "—", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                Text("${a?.rarity ?: 0}%", style = MaterialTheme.typography.labelSmall, color = rarityColor(a?.rarity ?: 100.0))
                            }
                        }
                    }
                }
            }
            gift.sender?.let { s ->
                Spacer(Modifier.height(16.dp))
                ListItem(
                    leadingContent = { Avatar(s.avatar, 40.dp) },
                    headlineContent = { Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text(localized(alochat.app.R.string.from)); alochat.core.ui.UserName(s, style = MaterialTheme.typography.bodyLarge) } },
                    supportingContent = if (gift.message.isNotBlank()) ({ Text(alochat.core.ui.linkify(gift.message)) }) else null,
                    modifier = Modifier.clickable { onDismiss(); nav.profile(s.id) },
                )
            }
            if (gift.history.size > 1) {
                Text(localized(alochat.app.R.string.history), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                gift.history.forEach { h ->
                    Text(
                        when (h.kind) {
                            "sent" -> "Sent to ${h.to?.name() ?: "?"} by ${h.from?.name() ?: "?"}"
                            "upgraded" -> "Upgraded by ${h.to?.name() ?: "?"}"
                            else -> "${h.from?.name() ?: "?"} → ${h.to?.name() ?: "?"}"
                        } + " · " + relativeTime(h.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    )
                }
            }
            if (mine) {
                Spacer(Modifier.height(16.dp))
                if (!gift.upgraded) Button(
                    onClick = { confirmUpgrade = true },
                    enabled = !busy,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Upgrade for ${sparks(gift.type.upgradePrice)}")
                } else Button(
                    onClick = { transferring = true },
                    enabled = !busy,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Rounded.Send, null)
                    Spacer(Modifier.width(8.dp))
                    Text(localized(alochat.app.R.string.transfer))
                }
                // up to 3 gifts can sit at the top of the profile
                OutlinedButton(
                    onClick = {
                        scope.act(snack) {
                            app.api.post<kotlinx.serialization.json.JsonObject>("/gifts/${gift.id}/pin", json("value" to !gift.pinned))
                            gift = gift.copy(pinned = !gift.pinned, hidden = if (!gift.pinned) false else gift.hidden)
                            onChanged()
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Icon(Icons.Rounded.PushPin, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (gift.pinned) "Unpin from profile" else "Pin to profile")
                }
                OutlinedButton(
                    onClick = {
                        scope.act(snack) {
                            app.api.post<kotlinx.serialization.json.JsonObject>("/gifts/${gift.id}/hide", json("value" to !gift.hidden))
                            gift = gift.copy(hidden = !gift.hidden, pinned = if (!gift.hidden) false else gift.pinned)
                            onChanged()
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Icon(if (gift.hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (gift.hidden) "Show on profile" else "Hide from profile")
                }
            }
            if (mine || me?.owner == true) {
                androidx.compose.material3.TextButton(
                    onClick = { deleting = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) { Text(if (mine) "Delete gift" else "Remove from profile") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (deleting) {
        ConfirmDialog(
            "Delete gift?",
            if (mine) "It will be removed from your profile forever." else "It will be removed from ${gift.owner?.name() ?: "this"} profile forever.",
            "Delete",
            onConfirm = {
                scope.act(snack) {
                    app.api.delete<Ok>("/gifts/${gift.id}")
                    onChanged()
                    onDismiss()
                    snack.showSnackbar(localized(alochat.app.R.string.gift_deleted))
                }
            },
            onDismiss = { deleting = false },
        )
    }
    if (confirmUpgrade) {
        ConfirmDialog(
            "Upgrade gift?",
            "It becomes a unique collectible with a random model, backdrop and symbol. ${sparks(gift.type.upgradePrice)} · Balance ${sparks(me?.balance ?: 0)}",
            "Upgrade",
            onConfirm = {
                busy = true
                scope.act(snack) {
                    try {
                        gift = app.api.post("/gifts/${gift.id}/upgrade")
                        runCatching { gift = app.api.get("/gifts/${gift.id}") }
                        app.account.refreshMe()
                        onChanged()
                    } finally { busy = false }
                }
            },
            onDismiss = { confirmUpgrade = false },
            destructive = false,
        )
    }
    if (transferring) {
        var target by remember { mutableStateOf<alochat.core.UserBrief?>(null) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { transferring = false },
            title = { Text("Transfer ${gift.type.name} #${gift.number}") },
            text = { UserPicker(target, { target = it }) },
            confirmButton = {
                Button(
                    onClick = {
                        val p = target ?: return@Button
                        transferring = false
                        busy = true
                        scope.act(snack) {
                            try {
                                app.api.post<Ok>("/gifts/${gift.id}/transfer", json("to_user_id" to p.id))
                                onChanged()
                                onDismiss()
                                snack.showSnackbar("Transferred to ${p.name()}")
                            } finally { busy = false }
                        }
                    },
                    enabled = target != null,
                    shapes = ButtonDefaults.shapes(),
                ) { Text(localized(alochat.app.R.string.transfer)) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { transferring = false }) { Text(localized(alochat.app.R.string.cancel)) } },
        )
    }
}

@Composable
private fun rarityColor(r: Double) = when {
    r <= 3 -> androidx.compose.ui.graphics.Color(0xFFFFB300)
    r <= 8 -> androidx.compose.ui.graphics.Color(0xFFAB47BC)
    r <= 15 -> androidx.compose.ui.graphics.Color(0xFF42A5F5)
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Standalone list of someone's gifts (used from notifications). */
@Composable
fun GiftsScreen(uid: Long, nav: Nav) {
    val app = LocalContext.current.xd
    var gifts by remember { mutableStateOf<List<Gift>?>(null) }
    var open by remember { mutableStateOf<Gift?>(null) }
    var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var giftsRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(uid, tick) { runCatching { gifts = app.api.get("/users/$uid/gifts") }; giftsRefreshing = false }
    Scaffold(topBar = { BackTopBar("Gifts", nav::back) }) { pad ->
        alochat.core.ui.RefreshBox(giftsRefreshing, { giftsRefreshing = true; tick++ }, Modifier.padding(pad)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
                giftGrid(gifts) { open = it }
            }
        }
    }
    open?.let { g -> GiftDetailSheet(g, nav, onChanged = { tick++ }, onDismiss = { open = null }) }
}

@Composable
fun SendGiftButton(p: Profile, modifier: Modifier = Modifier) {
    var shop by remember { mutableStateOf(false) }
    FilledTonalButton(onClick = { shop = true }, shapes = ButtonDefaults.shapes(), modifier = modifier) {
        Icon(Icons.Rounded.CardGiftcard, "Send gift", Modifier.size(18.dp))
    }
    if (shop) GiftShopSheet(p) { shop = false }
}

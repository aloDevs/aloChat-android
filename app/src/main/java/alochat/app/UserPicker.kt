package alochat.app

import alochat.core.ui.LocalSnack
import alochat.core.ui.act

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import alochat.core.UserBrief
import alochat.core.json
import alochat.core.name
import alochat.core.ui.Avatar

/**
 * Pick a person by username, display name or ID (also "#123" / "id123").
 * Suggestions appear while typing; the chosen person is shown as a removable row.
 */
@Composable
fun UserPicker(selected: UserBrief?, onSelect: (UserBrief?) -> Unit, modifier: Modifier = Modifier, excludeMe: Boolean = true) {
    val app = LocalContext.current.xd
    val meId = currentMe()?.id
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<UserBrief>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) { results = emptyList(); return@LaunchedEffect }
        delay(250)
        searching = true
        results = runCatching { app.api.get<List<UserBrief>>("/search/users?q=${java.net.URLEncoder.encode(q, "UTF-8")}") }
            .getOrDefault(emptyList()).filter { !excludeMe || it.id != meId }.take(6)
        searching = false
    }
    Column(modifier) {
        if (selected != null) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                ListItem(
                    leadingContent = { Avatar(selected.avatar, 40.dp) },
                    headlineContent = { alochat.core.ui.UserName(selected) },
                    supportingContent = { Text("@${selected.handle} · ID ${selected.id}") },
                    trailingContent = { IconButton(onClick = { onSelect(null) }) { Icon(Icons.Rounded.Close, "Change") } },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                )
            }
            return@Column
        }
        OutlinedTextField(
            query, { if (it.length <= 40) query = it },
            label = { Text(localized(alochat.app.R.string.username_or_id)) },
            singleLine = true,
            trailingIcon = { if (searching) LoadingIndicator(Modifier.size(24.dp)) },
            modifier = Modifier.fillMaxWidth(),
        )
        results.forEach { u ->
            ListItem(
                leadingContent = { Avatar(u.avatar, 36.dp) },
                headlineContent = { alochat.core.ui.UserName(u) },
                supportingContent = { Text("@${u.handle} · ID ${u.id}") },
                modifier = Modifier.clickable { onSelect(u); query = ""; results = emptyList() },
            )
        }
        if (query.isNotBlank() && !searching && results.isEmpty()) {
            Text(localized(alochat.app.R.string.no_one_found), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
        }
    }
}

/** Send Sparks to another person. */
@Composable
fun SendSparksSheet(initial: UserBrief? = null, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val me by app.store.me.collectAsState()
    var to by remember { mutableStateOf(initial) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val balance = me?.balance ?: 0
    val n = amount.toLongOrNull() ?: 0
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.padding(horizontal = 16.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(localized(alochat.app.R.string.send_sparks), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(sparks(balance), Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
            UserPicker(to, { to = it })
            OutlinedTextField(
                amount, { amount = it.filter(Char::isDigit).take(9) },
                label = { Text(localized(alochat.app.R.string.amount)) },
                prefix = { Text("$SPARK ") },
                singleLine = true,
                isError = n > balance,
                supportingText = if (n > balance) ({ Text(localized(alochat.app.R.string.not_enough_sparks)) }) else null,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(note, { if (it.length <= 200) note = it }, label = { Text(localized(alochat.app.R.string.note)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    val target = to ?: return@Button
                    busy = true
                    scope.act(snack) {
                        try {
                            app.api.post<JsonObject>("/wallet/transfer", json("to_user_id" to target.id, "amount" to n, "note" to note.trim()))
                            app.account.refreshMe()
                            onDismiss()
                            snack.showSnackbar("Sent ${sparks(n)} to ${target.name()}")
                        } finally { busy = false }
                    }
                },
                enabled = to != null && n in 1..balance && !busy,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text(if (n > 0) "Send ${sparks(n)}" else "Send") }
            Spacer(Modifier.height(8.dp))
        }
    }
}


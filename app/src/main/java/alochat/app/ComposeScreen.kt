package alochat.app

import alochat.core.ui.LocalSnack
import alochat.core.ui.act

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import alochat.core.Post
import alochat.core.json
import alochat.core.ui.Avatar

private const val POST_MAX = alochat.core.Limits.POST

@Composable
fun ComposeScreen(nav: Nav) {
    val app = LocalContext.current.xd
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val me = currentMe()
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    FormatBar(field, { field = it })
    val text = field.text
    /** Wraps the selection (or inserts a pair) with a formatting marker. */
    fun wrap(marker: String) {
        val s = field.selection
        val sel = text.substring(s.min, s.max)
        val next = text.substring(0, s.min) + marker + sel + marker + text.substring(s.max)
        field = androidx.compose.ui.text.input.TextFieldValue(next, androidx.compose.ui.text.TextRange(s.min + marker.length, s.min + marker.length + sel.length))
    }
    var sending by remember { mutableStateOf(false) }
    val att = rememberAttachments(snack)
    val poll = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = { att.clear(); nav.back() }) { Icon(Icons.Rounded.Close, "Close") } },
                actions = {
                    Button(
                        onClick = {
                            sending = true
                            scope.act(snack) {
                                try {
                                    val ids = uploadPlain(app, att.items.toList())
                                    app.api.post<Post>("/posts", json("text" to text, "media_ids" to ids, "poll" to poll.toList().takeIf { it.isNotEmpty() }))
                                    att.clear()
                                    nav.back()
                                } finally {
                                    sending = false
                                }
                            }
                        },
                        enabled = !sending && (text.isNotBlank() || att.items.isNotEmpty() || poll.isNotEmpty()) && text.length <= POST_MAX &&
                            (poll.isEmpty() || (poll.size >= 2 && poll.all { it.isNotBlank() })),
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        if (sending) LoadingIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                        else Text(localized(alochat.app.R.string.post))
                    }
                },
            )
        },
        bottomBar = {
            androidx.compose.foundation.layout.Column(Modifier.navigationBarsPadding().imePadding()) {
            MentionSuggestions(field, { q -> searchPeople(app, q) }) { field = it }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(
                    "**" to Icons.Rounded.FormatBold,
                    "*" to Icons.Rounded.FormatItalic,
                    "__" to Icons.Rounded.FormatUnderlined,
                    "~~" to Icons.Rounded.FormatStrikethrough,
                    "`" to Icons.Rounded.Code,
                ).forEach { (mk, icon) ->
                    IconButton(onClick = { wrap(mk) }, enabled = !sending) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                IconButton(onClick = att.launch, enabled = !att.full && !sending) {
                    Icon(Icons.Rounded.AddPhotoAlternate, "Add media")
                }
                IconButton(onClick = { if (poll.isEmpty()) { poll.add(""); poll.add("") } else poll.clear() }, enabled = !sending) {
                    Icon(Icons.Rounded.Poll, if (poll.isEmpty()) "Add poll" else "Remove poll",
                        tint = if (poll.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.weight(1f))
                if (text.length > POST_MAX - 300) {
                    Text(
                        "${POST_MAX - text.length}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (text.length > POST_MAX) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
            }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(horizontal = 16.dp)) {
                Avatar(me?.avatar, 40.dp, Modifier.padding(top = 8.dp))
                Spacer(Modifier.width(4.dp))
                TextField(
                    value = field,
                    onValueChange = { field = it },
                    placeholder = { Text(localized(alochat.app.R.string.what_s_new)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            AttachmentStrip(att, Modifier.padding(start = 72.dp, end = 16.dp, top = 8.dp))
            if (poll.isNotEmpty()) {
                Column(Modifier.padding(start = 72.dp, end = 16.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    poll.forEachIndexed { i, o ->
                        androidx.compose.material3.OutlinedTextField(
                            o, { if (it.length <= 80) poll[i] = it },
                            label = { Text("Option ${i + 1}") },
                            singleLine = true,
                            trailingIcon = if (poll.size > 2) ({ IconButton(onClick = { poll.removeAt(i) }) { Icon(Icons.Rounded.Close, "Remove") } }) else null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (poll.size < 4) androidx.compose.material3.TextButton(onClick = { poll.add("") }) { Text(localized(alochat.app.R.string.add_option)) }
                }
            }
        }
    }
}

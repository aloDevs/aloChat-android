package alochat.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import alochat.core.UserBrief
import alochat.core.ui.Avatar
import alochat.core.ui.UserName

private val MENTION_AT_CURSOR = Regex("(?:^|\\s)@([A-Za-z0-9._]{0,32})$")

/** The "@abc" being typed right before the cursor (without "@"), or null. */
fun mentionQuery(v: TextFieldValue): String? {
    if (!v.selection.collapsed) return null
    val before = v.text.substring(0, v.selection.start.coerceIn(0, v.text.length))
    return MENTION_AT_CURSOR.find(before)?.groupValues?.get(1)
}

/** Replaces the "@abc" before the cursor with "@handle ". */
fun insertMention(v: TextFieldValue, handle: String): TextFieldValue {
    val cursor = v.selection.start.coerceIn(0, v.text.length)
    val before = v.text.substring(0, cursor)
    val m = MENTION_AT_CURSOR.find(before) ?: return v
    val start = m.range.first + m.value.indexOf('@')
    val text = v.text.substring(0, start) + "@$handle " + v.text.substring(cursor)
    val pos = start + handle.length + 2
    return TextFieldValue(text, TextRange(pos))
}

/**
 * Suggestions above a composer while typing "@…". [load] returns people for the query
 * (group members for groups, everyone for posts and comments). Shows up to 5.
 */
@Composable
fun MentionSuggestions(field: TextFieldValue, load: suspend (String) -> List<UserBrief>, onPick: (TextFieldValue) -> Unit) {
    val q = mentionQuery(field)
    var people by remember { mutableStateOf<List<UserBrief>>(emptyList()) }
    LaunchedEffect(q) {
        if (q == null) { people = emptyList(); return@LaunchedEffect }
        delay(150)
        people = runCatching { load(q) }.getOrDefault(emptyList()).take(5)
    }
    if (q == null || people.isEmpty()) return
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Column(Modifier.heightIn(max = 280.dp)) {
            people.forEach { u ->
                ListItem(
                    leadingContent = { Avatar(u.avatar, 32.dp) },
                    headlineContent = { UserName(u) },
                    supportingContent = { Text("@${u.handle}", maxLines = 1) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onPick(insertMention(field, u.handle)) },
                )
            }
        }
    }
}

/** People for "@" suggestions in posts and comments. */
suspend fun searchPeople(app: AloApp, q: String): List<UserBrief> =
    if (q.isEmpty()) emptyList() else app.api.get("/search/users?q=${android.net.Uri.encode(q)}")
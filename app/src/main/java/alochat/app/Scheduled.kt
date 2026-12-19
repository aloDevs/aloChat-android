package alochat.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import alochat.core.ChatMsg
import alochat.core.Ok
import alochat.core.fullDate
import alochat.core.json
import alochat.core.parseTime
import alochat.core.ui.LocalSnack
import alochat.core.ui.act

// Scheduled messages: the time picker, the send button that schedules on long press,
// the "Scheduled · N" pill above a composer and the queue sheet. Shared by private chats and groups/channels.

/** Date + time picker; returns an ISO-8601 timestamp with the device offset. [initial] (ISO) preselects a time. */
@Composable
fun ScheduleDialog(onDismiss: () -> Unit, initial: String? = null, title: String = "Send at", onPick: (String) -> Unit) {
    val zone = ZoneId.systemDefault()
    val start = remember(initial) {
        parseTime(initial)?.atZone(zone) ?: ZonedDateTime.now(zone).plusMinutes(10)
    }
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val day = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                val today = LocalDate.now(zone)
                return !day.isBefore(today) && !day.isAfter(today.plusDays(365))
            }
        },
    )
    val timeState = rememberTimePickerState(start.hour, start.minute, is24Hour = true)
    var step by remember { mutableIntStateOf(0) }
    if (step == 0) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(onClick = { step = 1 }, enabled = dateState.selectedDateMillis != null) { Text(localized(alochat.app.R.string.next)) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(localized(alochat.app.R.string.cancel)) } },
        ) { DatePicker(dateState) }
    } else {
        val picked = dateState.selectedDateMillis?.let { ms ->
            val date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
            ZonedDateTime.of(date, LocalTime.of(timeState.hour, timeState.minute), zone)
        }
        // the server sends anything under ~30 s right away, so ask for at least a minute
        val tooSoon = picked == null || picked.isBefore(ZonedDateTime.now(zone).plusMinutes(1))
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = {
                androidx.compose.foundation.layout.Column {
                    TimePicker(timeState)
                    if (tooSoon) Text(localized(alochat.app.R.string.pick_a_later_time), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onDismiss()
                    onPick(picked!!.toOffsetDateTime().toString())
                }, enabled = !tooSoon, shapes = ButtonDefaults.shapes()) { Text(localized(alochat.app.R.string.schedule)) }
            },
            dismissButton = { TextButton(onClick = { step = 0 }) { Text(localized(alochat.app.R.string.back)) } },
        )
    }
}

/** Round send button; a long press (when [onLongClick] is set) opens scheduling. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SendButton(enabled: Boolean, sending: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, description: String = "Send") {
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = if (enabled) cs.primary else cs.onSurface.copy(alpha = 0.12f),
            contentColor = if (enabled) cs.onPrimary else cs.onSurface.copy(alpha = 0.38f),
            modifier = Modifier.size(40.dp).clip(CircleShape).combinedClickable(
                enabled = enabled,
                onClickLabel = description,
                onClick = onClick,
                onLongClickLabel = if (onLongClick != null) "Schedule" else null,
                onLongClick = onLongClick?.let { f -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); f() } },
            ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (sending) LoadingIndicator(Modifier.size(20.dp), color = cs.onPrimary)
                else Icon(Icons.AutoMirrored.Rounded.Send, description, Modifier.size(22.dp))
            }
        }
    }
}

/** "Scheduled · N" above a composer; opens the queue. Nothing when the queue is empty. */
@Composable
fun ScheduledPill(count: Int, onClick: () -> Unit) {
    if (count <= 0) return
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
        Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Schedule, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Scheduled · $count", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** One message waiting in a queue. [text] is null when it can't be edited (e.g. not decryptable). */
class QueueItem(val id: Long, val at: String?, val preview: String, val text: String?)

/** The queue of scheduled messages, soonest first: send now, edit text, reschedule, delete. Reloads when [refreshKey] changes. */
@Composable
fun ScheduledQueueSheet(
    title: String,
    refreshKey: Any?,
    load: suspend () -> List<QueueItem>,
    onSendNow: suspend (QueueItem) -> Unit,
    onEdit: suspend (QueueItem, String) -> Unit,
    onReschedule: suspend (QueueItem, String) -> Unit,
    onDelete: suspend (QueueItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val list = remember { mutableStateListOf<QueueItem>() }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<QueueItem?>(null) }
    var moving by remember { mutableStateOf<QueueItem?>(null) }
    suspend fun reload() {
        runCatching { load() }.onSuccess { list.clear(); list.addAll(it) }
        loaded = true
    }
    LaunchedEffect(refreshKey) { reload() }
    fun run(block: suspend () -> Unit) = scope.act(snack) { block(); reload() }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        when {
            !loaded -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
            list.isEmpty() -> Text(
                "Nothing scheduled. Hold the send button to pick a time.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp),
            )
            else -> LazyColumn(Modifier.heightIn(max = 520.dp)) {
                items(list, key = { it.id }) { item ->
                    var menu by remember { mutableStateOf(false) }
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        overlineContent = { Text(fullDate(item.at), color = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(item.preview, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                        trailingContent = {
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Actions") }
                                DropdownMenu(menu, { menu = false }) {
                                    MenuItem("Send now", Icons.AutoMirrored.Rounded.Send) { menu = false; run { onSendNow(item) } }
                                    if (item.text != null) MenuItem("Edit text", Icons.Rounded.Edit) { menu = false; editing = item }
                                    MenuItem("Reschedule", Icons.Rounded.Schedule) { menu = false; moving = item }
                                    MenuItem("Delete", Icons.Rounded.Delete) { menu = false; run { onDelete(item) } }
                                }
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    editing?.let { item ->
        var value by remember(item.id) { mutableStateOf(item.text ?: "") }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(localized(alochat.app.R.string.edit_message)) },
            text = {
                OutlinedTextField(
                    value, { if (it.length <= alochat.core.Limits.MESSAGE) value = it },
                    maxLines = 8, modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = { editing = null; run { onEdit(item, value.trim()) } }, shapes = ButtonDefaults.shapes()) { Text(localized(alochat.app.R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(localized(alochat.app.R.string.cancel)) } },
        )
    }
    moving?.let { item ->
        ScheduleDialog(onDismiss = { moving = null }, initial = item.at, title = localized(alochat.app.R.string.move_to)) { at -> run { onReschedule(item, at) } }
    }
}

/** Queue of scheduled posts of a group or channel (its admins see all of them). */
@Composable
fun RoomScheduledSheet(cid: Long, refreshKey: Any?, onDismiss: () -> Unit) {
    val app = LocalContext.current.xd
    ScheduledQueueSheet(
        title = localized(alochat.app.R.string.scheduled),
        refreshKey = refreshKey,
        load = {
            app.api.get<List<ChatMsg>>("/chats/$cid/messages?scheduled=true").map { QueueItem(it.id, it.scheduledAt, it.preview(), if (it.poll == null) it.text else null) }
        },
        onSendNow = { app.api.post<ChatMsg>("/chat-messages/${it.id}/publish") },
        onEdit = { item, text -> app.api.patch<ChatMsg>("/chat-messages/${item.id}", json("text" to text)) },
        onReschedule = { item, at -> app.api.patch<ChatMsg>("/chat-messages/${item.id}", json("schedule_at" to at)) },
        onDelete = { app.api.delete<Ok>("/chat-messages/${it.id}") },
        onDismiss = onDismiss,
    )
}

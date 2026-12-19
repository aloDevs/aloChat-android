package alochat.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp


fun Context.copyText(text: String, toast: String = "Copied") {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(localized(alochat.app.R.string.alochat), text))
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, toast, Toast.LENGTH_SHORT).show()
}



@Composable
fun BackTopBar(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    scroll: TopAppBarScrollBehavior? = null,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = {
            Column {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        },
        actions = actions,
        scrollBehavior = scroll,
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String?,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            TextButton(
                onClick = { onDismiss(); onConfirm() },
                colors = if (destructive) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                else ButtonDefaults.textButtonColors(),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String = "",
    label: String? = null,
    confirm: String = "Save",
    maxLength: Int = 4000,
    singleLine: Boolean = false,
    password: Boolean = false,
    allowEmpty: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { if (it.length <= maxLength) value = it },
                label = label?.let { { Text(it) } },
                singleLine = singleLine,
                minLines = if (singleLine) 1 else 3,
                maxLines = 10,
                visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation()
                else androidx.compose.ui.text.input.VisualTransformation.None,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onDismiss(); onConfirm(value) },
                enabled = allowEmpty || value.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun ReportDialog(onReport: (String) -> Unit, onDismiss: () -> Unit) =
    TextInputDialog(
        title = stringResource(R.string.report),
        label = stringResource(R.string.reason),
        confirm = stringResource(R.string.report),
        maxLength = 500,
        allowEmpty = true,
        onConfirm = onReport,
        onDismiss = onDismiss,
    )

val ScreenPadding = Modifier.padding(horizontal = 16.dp)

/** Wraps the selection with a formatting marker (**, *, __, ~~, `). */
fun androidx.compose.ui.text.input.TextFieldValue.wrapWith(marker: String): androidx.compose.ui.text.input.TextFieldValue {
    val s = selection
    val sel = text.substring(s.min, s.max)
    val next = text.substring(0, s.min) + marker + sel + marker + text.substring(s.max)
    return androidx.compose.ui.text.input.TextFieldValue(next, androidx.compose.ui.text.TextRange(s.min + marker.length, s.min + marker.length + sel.length))
}


/** The signed-in account, observed so screens update when it changes (never read StateFlow.value in composition). */
@Composable
fun currentMe(): alochat.core.Me? = LocalContext.current.xd.store.me.collectAsState().value
/** Reads a StateFlow in composition (recomposes on change). */
@Composable
fun <T> kotlinx.coroutines.flow.StateFlow<T>.observed(): T = collectAsState().value

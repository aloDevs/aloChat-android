package alochat.app

import alochat.core.ui.act
import alochat.core.ui.userMessage

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import alochat.core.Me
import alochat.core.Ticket
import alochat.core.dateOnly

private enum class AuthPage { Start, Login, Register, Recover }

@Composable
fun AuthFlow(onCancel: (() -> Unit)? = null) {
    var page by rememberSaveable { mutableStateOf(AuthPage.Start) }
    androidx.activity.compose.BackHandler(page != AuthPage.Start || onCancel != null) {
        if (page == AuthPage.Start) onCancel?.invoke()
        else page = if (page == AuthPage.Recover) AuthPage.Login else AuthPage.Start
    }
    AnimatedContent(page, label = localized(alochat.app.R.string.auth)) { p ->
        when (p) {
            AuthPage.Start -> StartPage(onLogin = { page = AuthPage.Login }, onRegister = { page = AuthPage.Register })
            AuthPage.Login -> LoginPage(onBack = { page = AuthPage.Start }, onForgot = { page = AuthPage.Recover }, onRegister = { page = AuthPage.Register })
            AuthPage.Register -> RegisterPage(onBack = { page = AuthPage.Start }, onLogin = { page = AuthPage.Login })
            AuthPage.Recover -> RecoverPage(onBack = { page = AuthPage.Login })
        }
    }
}

@Composable
private fun StartPage(onLogin: () -> Unit, onRegister: () -> Unit) {
    val app = LocalContext.current.xd
    val reason by app.signOutReason.collectAsState()
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Surface(
            shape = MaterialShapes.Cookie9Sided.toShape(),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(120.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(localized(alochat.app.R.string.xd), fontSize = 44.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(localized(alochat.app.R.string.alochat), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
        if (reason != null) {
            Spacer(Modifier.height(16.dp))
            Text(reason!!, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = onRegister, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(localized(alochat.app.R.string.create_account), style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(onClick = onLogin, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(localized(alochat.app.R.string.sign_in), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun FormPage(title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Scaffold(topBar = {
        androidx.compose.material3.TopAppBar(
            title = {},
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun SubmitButton(text: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(top = 4.dp),
    ) {
        if (busy) LoadingIndicator(Modifier.size(28.dp)) else Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ErrorText(error: String?) {
    if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun LoginPage(onBack: () -> Unit, onForgot: () -> Unit, onRegister: () -> Unit) {
    val app = LocalContext.current.xd
    val scope = rememberCoroutineScope()
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // two-step verification: after the password, the person's own 6-digit PIN
    var challenge by rememberSaveable { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf("") }
    // forgot the PIN: the recovery code turns two-step verification off
    var resetting by rememberSaveable { mutableStateOf(false) }
    var recovery by remember { mutableStateOf("") }
    val ch = challenge
    if (ch != null && resetting) {
        androidx.activity.compose.BackHandler { resetting = false; error = null }
        FormPage("Forgot your PIN?", { resetting = false; error = null }) {
            Text(
                "Enter your recovery code. Two-step verification will be turned off and you'll be signed in. Your password stays the same.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                recovery, { if (it.length <= 32) recovery = it.uppercase() },
                label = { Text(localized(alochat.app.R.string.recovery_code)) }, singleLine = true, keyboardOptions = NoAutoCorrect,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
            )
            ErrorText(error)
            SubmitButton("Turn off and sign in", recovery.length >= 16, busy) {
                busy = true
                error = null
                scope.act(LocalSnackFallback) {
                    try {
                        app.account.loginRecovery(ch, recovery, password)
                    } catch (e: Exception) {
                        error = e.userMessage()
                        if (e is alochat.core.ApiException && e.code == 410) { challenge = null; resetting = false; code = "" }
                    } finally {
                        busy = false
                    }
                }
            }
        }
        return
    }
    if (ch != null) {
        androidx.activity.compose.BackHandler { challenge = null; code = ""; error = null }
        FormPage("Enter your PIN", { challenge = null; code = ""; error = null }) {
            Text(
                "Two-step verification is on. Enter the 6-digit PIN you set.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                code, { v -> code = v.filter(Char::isDigit).take(6) },
                label = { Text(localized(alochat.app.R.string.pin)) }, singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                textStyle = MaterialTheme.typography.headlineSmall.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(6f, androidx.compose.ui.unit.TextUnitType.Sp)),
                modifier = Modifier.fillMaxWidth(),
            )
            ErrorText(error)
            SubmitButton("Confirm", code.length == 6, busy) {
                busy = true
                error = null
                scope.act(LocalSnackFallback) {
                    try {
                        app.account.loginCode(ch, code, password)
                    } catch (e: Exception) {
                        error = e.userMessage()
                        if (e is alochat.core.ApiException && e.code == 410) { challenge = null; code = "" }
                    } finally {
                        busy = false
                    }
                }
            }
            TextButton(onClick = { resetting = true; error = null }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(localized(alochat.app.R.string.forgot_your_pin))
            }
        }
        return
    }
    FormPage("Sign in", onBack) {
        OutlinedTextField(username, { username = it.trim() }, label = { Text(localized(alochat.app.R.string.username)) }, singleLine = true, keyboardOptions = NoAutoCorrect, modifier = Modifier.fillMaxWidth())
        PasswordField(password, { password = it }, "Password")
        ErrorText(error)
        SubmitButton("Sign in", username.isNotEmpty() && password.isNotEmpty(), busy) {
            busy = true
            error = null
            scope.act(LocalSnackFallback) {
                try {
                    app.account.login(username, password)
                } catch (e: Account.CodeRequired) {
                    challenge = e.challenge
                } catch (e: Exception) {
                    error = e.userMessage()
                } finally {
                    busy = false
                }
            }
        }
        TextButton(onClick = onForgot, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(localized(alochat.app.R.string.forgot_password)) }
        SwitchAuthLink("No account?", "Create one", onRegister)
    }
}

@Composable
private fun RegisterPage(onBack: () -> Unit, onLogin: () -> Unit) {
    val app = LocalContext.current.xd
    val scope = rememberCoroutineScope()
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val open = app.flags.collectAsState().value.registration
    LaunchedEffect(Unit) { app.refreshFlags() }
    val valid = open && USERNAME_RE.matches(username) && password.length in 8..12 && password == confirm
    FormPage("Create account", onBack) {
        if (!open) Text(localized(alochat.app.R.string.sign_ups_are_closed_for_now_try_again_later), color = MaterialTheme.colorScheme.error)
        OutlinedTextField(
            username, { if (it.length <= 32) username = it.trim().lowercase() },
            label = { Text(localized(alochat.app.R.string.username)) },
            keyboardOptions = NoAutoCorrect,
            isError = username.isNotEmpty() && !USERNAME_RE.matches(username),
            supportingText = { Text(localized(alochat.app.R.string.text_4_32_characters_a_z_0_9_dot_and_underscore)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        PasswordField(password, { password = it }, "Password", supporting = "8–12 characters")
        PasswordField(confirm, { confirm = it }, "Repeat password",
            supporting = if (confirm.isNotEmpty() && confirm != password) "Passwords don't match" else null)
        ErrorText(error)
        SubmitButton("Create account", valid, busy) {
            busy = true
            error = null
            scope.act(LocalSnackFallback) {
                try {
                    app.account.register(username, password)
                } catch (e: Exception) {
                    error = e.userMessage()
                } finally {
                    busy = false
                }
            }
        }
        SwitchAuthLink("Already have an account?", "Sign in", onLogin)
    }
}

/** "Already have an account? Sign in" / "No account? Create one" under the form. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SwitchAuthLink(text: String, action: String, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onClick) { Text(action, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun RecoverPage(onBack: () -> Unit) {
    val app = LocalContext.current.xd
    val scope = rememberCoroutineScope()
    var username by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    FormPage("Reset password", onBack) {
        OutlinedTextField(username, { username = it.trim() }, label = { Text(localized(alochat.app.R.string.username)) }, singleLine = true, keyboardOptions = NoAutoCorrect, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            code, { if (it.length <= 32) code = it.uppercase() },
            label = { Text(localized(alochat.app.R.string.recovery_code)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth(),
        )
        PasswordField(password, { password = it }, "New password", supporting = "8–12 characters")
        ErrorText(error)
        SubmitButton("Reset password", username.isNotEmpty() && code.length >= 16 && password.length in 8..12, busy) {
            busy = true
            error = null
            scope.act(LocalSnackFallback) {
                try {
                    app.account.recover(username, code, password)
                } catch (e: Exception) {
                    error = e.userMessage()
                } finally {
                    busy = false
                }
            }
        }
    }
}

@Composable
fun RecoveryCodeScreen(code: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var saved by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Surface(shape = MaterialShapes.Sunny.toShape(), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.size(96.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Key, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(localized(alochat.app.R.string.recovery_code), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            "The only way to reset your password. It won't be shown again.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Text(
            code,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, letterSpacing = 1.sp),
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
                .padding(horizontal = 20.dp, vertical = 16.dp),
        )
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = { ctx.copyText(code) }) {
            Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(localized(alochat.app.R.string.copy))
        }
        Spacer(Modifier.weight(1f))
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(saved, { saved = it })
            Text(localized(alochat.app.R.string.i_saved_my_recovery_code))
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onDone, enabled = saved, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(localized(alochat.app.R.string.continue_action), style = MaterialTheme.typography.titleMedium)
        }
    }
}

// ---------- ban ----------

@Composable
fun BanScreen(me: Me) {
    val app = LocalContext.current.xd
    var appealing by remember { mutableStateOf(false) }
    var viewTicket by remember { mutableStateOf<Long?>(null) }
    var appealId by remember { mutableStateOf<Long?>(null) }
    val nav = remember { BanNav(onBack = { appealing = false; viewTicket = null }) }

    LaunchedEffect(Unit) {
        while (true) {
            app.account.refreshMe()
            runCatching { app.api.get<List<Ticket>>("/tickets") }.onSuccess { list ->
                appealId = list.firstOrNull { it.kind == "appeal" }?.id
            }
            delay(10_000)
        }
    }
    androidx.activity.compose.BackHandler(appealing || viewTicket != null) { appealing = false; viewTicket = null }

    when {
        appealing -> NewTicketScreen(nav, appeal = true, onCreated = {
            appealing = false
            appealId = it.id
            app.scope.act(LocalSnackFallback) { app.account.refreshMe() }
        })
        viewTicket != null -> TicketScreen(viewTicket!!, nav)
        else -> Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.size(112.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Block, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(localized(alochat.app.R.string.your_account_has_been_permanently_banned), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            val body = when (me.ban.appeal) {
                "rejected" -> "We've reviewed your appeal. Your account will not be restored and will be permanently deleted in 30 days."
                "pending" -> "Your account was permanently banned for violating the Community Guidelines."
                else -> "Your account was permanently banned for violating the Community Guidelines. You can submit an appeal."
            }
            Text(body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (me.ban.appeal == "rejected" && me.ban.deleteAt != null) {
                Spacer(Modifier.height(12.dp))
                Text("Deletion date: ${dateOnly(me.ban.deleteAt)}", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(20.dp))
            when (me.ban.appeal) {
                "none" -> TextButton(onClick = { appealing = true }) {
                    Text(localized(alochat.app.R.string.submit_an_appeal), style = MaterialTheme.typography.titleMedium)
                }
                "pending" -> {
                    Text(localized(alochat.app.R.string.your_appeal_is_under_review), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { viewTicket = appealId }, enabled = appealId != null) { Text(localized(alochat.app.R.string.view_appeal)) }
                }
            }
            Spacer(Modifier.weight(1f))
            FilledTonalButton(
                onClick = { app.account.signOut(callServer = true) },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text(localized(alochat.app.R.string.log_out)) }
        }
    }
}

/** Minimal navigator for screens reused inside the ban flow. */
private class BanNav(private val onBack: () -> Unit) : Nav {
    override fun back() = onBack()
}

/** Errors on auth pages are shown inline; this host swallows the rest. */
val LocalSnackFallback = androidx.compose.material3.SnackbarHostState()

private val NoAutoCorrect = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = false, capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None)

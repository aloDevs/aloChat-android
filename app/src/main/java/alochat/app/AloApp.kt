package alochat.app

import androidx.core.content.edit

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import alochat.core.Api
import alochat.core.ApiException
import alochat.core.AuthEvent
import alochat.core.AuthResult
import alochat.core.Crypto
import alochat.core.Me
import alochat.core.Ok
import alochat.core.Realtime
import alochat.core.SessionStore
import alochat.core.Updater
import alochat.core.json
import com.google.firebase.messaging.FirebaseMessaging
import java.util.UUID

class AloApp : Application(), SingletonImageLoader.Factory {
    /**
     * Only intents created by this process may carry an internal navigation command.
     * A fresh value per process prevents another application from guessing the marker.
     */
    val internalNavigationToken: String = UUID.randomUUID().toString()

    lateinit var store: SessionStore
    lateinit var api: Api
    lateinit var realtime: Realtime
    lateinit var updater: Updater
    lateinit var account: Account
    lateinit var prefs: Prefs
    lateinit var music: Music
    /** Voice/video calls (WebRTC). */
    lateinit var calls: CallManager
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Recovery code waiting to be shown once after sign up / key setup. */
    val pendingRecoveryCode = MutableStateFlow<String?>(null)

    /** One-off message shown in a snackbar. */
    val toast = MutableStateFlow<String?>(null)

    /** True while the sign-in flow is shown to add another account. */
    val addingAccount = MutableStateFlow(false)

    /** Features switched on/off from the admin app (the server enforces them too; this only hides the UI). */
    val flags = MutableStateFlow(alochat.core.Flags())

    fun refreshFlags() {
        scope.launch { runCatching { api.get<alochat.core.Flags>("/flags") }.onSuccess { flags.value = it } }
    }

    /** Message shown on the sign-in screen after a forced sign out. */
    val signOutReason = MutableStateFlow<String?>(null)

    @Volatile var openChatId: Long? = null
    @Volatile var openRoomId: Long? = null

    /** Foreground events from the active account. Background delivery is handled by FCM. */
    val allEvents = kotlinx.coroutines.flow.MutableSharedFlow<Pair<Long, kotlinx.serialization.json.JsonObject>>(extraBufferCapacity = 256)

    fun syncBackgroundAccounts() {
        // FCM is used for inactive/background accounts; no background sockets are needed.
    }

    fun stopBackgroundAccounts() {
        // Kept as a compatibility hook for account switching.
    }

    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    override fun onCreate() {
        instance = this
        // Use the classic TextToolbar path so our own selection menu replaces the system one.
        androidx.compose.foundation.ComposeFoundationFlags.isNewContextMenuEnabled = false
        super.onCreate()
        store = SessionStore(this)
        api = Api({ store.token }, { deviceRegion(this) })
        realtime = Realtime(api.http, { store.token })
        // "online" = the app is on screen: tell the server when it comes to the front or goes to the background
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> {
                    realtime.setActive(true)
                    if (store.me.value != null) realtime.start()
                }
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    realtime.setActive(false)
                    realtime.stop()
                }
                else -> Unit
            }
        })
        updater = Updater(this, api, "client", BuildConfig.VERSION_CODE)
        account = Account(this)
        prefs = Prefs(this)
        music = Music(this)
        calls = CallManager(this)
        ViewTracker.app = this
        createChannels()
        refreshFlags()
        scope.launch {
            realtime.events.collect {
                when (it["type"]?.toString()?.trim('"')) {
                    "account.banned" -> account.signOut("Your account has been permanently banned.")
                    "session.revoked", "account.deleted" -> account.signOut()
                    "account.update", "wallet.update" -> account.refreshMe()
                    "flags" -> refreshFlags()
                }
            }
        }
        scope.launch { realtime.events.collect { ev -> store.me.value?.id?.let { allEvents.tryEmit(it to ev) } } }
        scope.launch {
            api.authEvents.collect {
                when (it) {
                    AuthEvent.SignedOut -> account.signOut()
                    AuthEvent.Banned -> account.refreshMe()
                }
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = alochat.core.ui.xdImageLoader(context, api.http)

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_SERVICE, "Background connection", NotificationManager.IMPORTANCE_MIN).apply {
                    setShowBadge(false)
                },
                NotificationChannel(CH_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CH_ACTIVITY, "Activity", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CH_CALLS, "Calls", NotificationManager.IMPORTANCE_HIGH).apply {
                    // the app plays the ringtone itself while the call screen is up
                    setSound(null, null)
                },
                NotificationChannel(CH_ONGOING_CALL, "Ongoing call", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
            )
        )
    }

    fun startRealtime() {
        refreshFlags()
        realtime.start()
        registerFcmToken()
    }

    fun stopRealtime() {
        realtime.stop()
        stopBackgroundAccounts()
    }

    fun registerFcmToken(token: String? = null) {
        if (store.me.value == null) return
        fun send(value: String) {
            scope.launch {
                runCatching { api.post<Ok>("/me/push-token", json("token" to value, "enabled" to true)) }
            }
        }
        if (token != null) send(token) else FirebaseMessaging.getInstance().token.addOnSuccessListener(::send)
    }

    companion object {
        lateinit var instance: AloApp

        const val CH_SERVICE = "service"
        const val CH_MESSAGES = "messages"
        const val CH_ACTIVITY = "activity"
        const val CH_CALLS = "calls"
        const val CH_ONGOING_CALL = "ongoing_call"
    }
}

/** Reads a translated app resource from callbacks and background code where stringResource() is unavailable. */
fun localized(@StringRes id: Int, vararg args: Any): String = AloApp.instance.getString(id, *args)

val Context.xd: AloApp get() = applicationContext as AloApp

fun AloApp.registerFcmTokenWhenReady(token: String) {
    runCatching { if (store.me.value != null) registerFcmToken(token) }
}

fun Prefs.pushEnabled(kind: String): Boolean = when (kind) {
    "messages" -> state.value.pushMessages
    "calls" -> state.value.pushCalls
    else -> state.value.pushActivity
}

@kotlinx.serialization.Serializable
data class KeysOut(val publicKey: String? = null, val encKeyPw: String? = null, val encKeyRec: String? = null)

/** Country of the mobile network (falls back to the SIM country). */
fun deviceRegion(context: Context): String? = runCatching {
    val tm = context.getSystemService(android.telephony.TelephonyManager::class.java)
    (tm.networkCountryIso?.takeIf { it.length == 2 } ?: tm.simCountryIso?.takeIf { it.length == 2 })?.uppercase()
}.getOrNull()

fun deviceName(): String = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

class Account(private val app: AloApp) {
    private val api get() = app.api
    private val store get() = app.store

    suspend fun register(username: String, password: String) {
        val (priv, pub) = Crypto.generateKeyPair()
        val code = Crypto.newRecoveryCode()
        val (wrapPw, wrapRec) = withContext(Dispatchers.Default) {
            Crypto.wrapKey(priv, password) to Crypto.wrapKey(priv, Crypto.normalizeCode(code))
        }
        val r: AuthResult = api.post(
            "/auth/register",
            json(
                "username" to username,
                "password" to password,
                "recovery_code" to code,
                "public_key" to Crypto.b64(pub),
                "enc_key_pw" to wrapPw,
                "enc_key_rec" to wrapRec,
                "device" to deviceName(),
            ),
        )
        withContext(kotlinx.coroutines.NonCancellable) {
            app.pendingRecoveryCode.value = code
            store.signIn(r.token, r.me, priv)
            app.addingAccount.value = false
        }
    }

    /** Password was right but two-step verification is on: the PIN is needed. */
    class CodeRequired(val challenge: String) : Exception("Enter your PIN")

    suspend fun login(username: String, password: String) {
        val raw: kotlinx.serialization.json.JsonObject = api.post(
            "/auth/login",
            json("username" to username, "password" to password, "device" to deviceName()),
        )
        val challenge = (raw["challenge"] as? kotlinx.serialization.json.JsonPrimitive)?.content
        if (challenge != null) throw CodeRequired(challenge)
        finishLogin(alochat.core.JsonX.decodeFromJsonElement(AuthResult.serializer(), raw), password)
    }

    /** Forgot the PIN: the recovery code turns two-step verification off and finishes the sign-in (password unchanged). */
    suspend fun loginRecovery(challenge: String, recoveryCode: String, password: String) {
        val r: AuthResult = api.post("/auth/login/recovery", json("challenge" to challenge, "recovery_code" to recoveryCode, "device" to deviceName()))
        finishLogin(r, password)
    }

    /** Second step of a two-step login. */
    suspend fun loginCode(challenge: String, code: String, password: String) {
        val r: AuthResult = api.post("/auth/login/code", json("challenge" to challenge, "code" to code, "device" to deviceName()))
        finishLogin(r, password)
    }

    private suspend fun finishLogin(r: AuthResult, password: String) = withContext(kotlinx.coroutines.NonCancellable) {
        val priv = r.encKeyPw?.let { blob ->
            runCatching { withContext(Dispatchers.Default) { Crypto.unwrapKey(blob, password) } }.getOrNull()
        }
        app.signOutReason.value = null
        store.signIn(r.token, r.me, priv)
        if (r.reactivated) app.toast.value = "Welcome back! Your account is active again."
        if (r.encKeyPw == null && !r.me.ban.banned) setupKeys(password)
        app.addingAccount.value = false
    }

    /** Accounts created on the server (owner) get their keys on first sign in. */
    suspend fun setupKeys(password: String) {
        val (priv, pub) = Crypto.generateKeyPair()
        val code = Crypto.newRecoveryCode()
        val (wrapPw, wrapRec) = withContext(Dispatchers.Default) {
            Crypto.wrapKey(priv, password) to Crypto.wrapKey(priv, Crypto.normalizeCode(code))
        }
        val me: Me = api.put(
            "/me/keys",
            json("public_key" to Crypto.b64(pub), "enc_key_pw" to wrapPw, "enc_key_rec" to wrapRec, "recovery_code" to code),
        )
        store.setPrivateKey(priv)
        store.updateMe(me)
        if (me.hasRecovery) app.pendingRecoveryCode.value = code
    }

    suspend fun recover(username: String, code: String, newPassword: String) = withContext(kotlinx.coroutines.NonCancellable) {
        val r: AuthResult = api.post(
            "/auth/recover",
            json(
                "username" to username,
                "recovery_code" to code,
                "new_password" to newPassword,
                "device" to deviceName(),
            ),
        )
        val rec = r.encKeyRec
        val priv = rec?.let {
            runCatching { withContext(Dispatchers.Default) { Crypto.unwrapKey(it, Crypto.normalizeCode(code)) } }.getOrNull()
        }
        val wrapped = priv?.let {
            withContext(Dispatchers.Default) { Crypto.wrapKey(it, newPassword) }
        }
        store.signIn(r.token, r.me, priv)
        app.addingAccount.value = false
        if (wrapped != null) {
            runCatching { store.updateMe(api.put("/me/keys", json("enc_key_pw" to wrapped))) }
        }
        app.signOutReason.value = null
    }

    suspend fun changePassword(old: String, new: String) = withContext(kotlinx.coroutines.NonCancellable) {
        val priv = store.privateKey ?: throw ApiException(0, "Encryption key is missing on this device")
        val wrapped = withContext(Dispatchers.Default) { Crypto.wrapKey(priv, new) }
        api.post<Ok>("/me/password", json("old_password" to old, "new_password" to new, "enc_key_pw" to wrapped))
    }

    /** Device model, Android version, app version and time zone: sent on first launch and after each update (per account). */
    fun reportDevice() {
        val id = store.me.value?.id ?: return
        val sp = app.getSharedPreferences("device_report", Context.MODE_PRIVATE)
        if (sp.getInt("acc_$id", 0) == BuildConfig.VERSION_CODE) return
        app.scope.launch {
            runCatching {
                api.post<Ok>(
                    "/me/device",
                    json(
                        "model" to "${Build.MANUFACTURER} ${Build.MODEL}",
                        "os" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                        "app_version" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        "timezone" to java.util.TimeZone.getDefault().id,
                    ),
                )
            }.onSuccess { sp.edit { putInt("acc_$id", BuildConfig.VERSION_CODE) } }
        }
    }

    suspend fun refreshMe(): Me? = runCatching { api.get<Me>("/me") }.getOrNull()?.also { store.updateMe(it) }

    /**
     * Signs out the account that is active right now. If other accounts are signed in on this device,
     * the app switches to the next one instead of going to the sign-in screen.
     */
    fun signOut(reason: String? = null, callServer: Boolean = false) {
        val id = store.me.value?.id ?: return
        val handle = store.me.value?.handle
        app.scope.launch {
            if (callServer) runCatching { api.post<Ok>("/auth/logout") }
            if (!store.has(id)) return@launch  // already signed out (e.g. ban event + 401 both arrive)
            val wasActive = store.me.value?.id == id
            if (wasActive) app.realtime.stop()
            if (store.remove(id)) {
                // still signed in with another account: say what happened there instead of the sign-in screen
                if (reason != null) app.toast.value = "@$handle: $reason"
                if (wasActive) {
                    app.startRealtime()
                    refreshMe()
                    reportDevice()
                } else app.syncBackgroundAccounts()
            } else {
                app.signOutReason.value = reason
                app.stopRealtime()
            }
        }
    }

    /** A background (not active) account lost its session or was banned: drop it from the device. */
    fun dropBackground(id: Long) {
        app.scope.launch {
            if (store.me.value?.id == id || !store.has(id)) return@launch
            store.remove(id)
            app.syncBackgroundAccounts()
        }
    }

    fun switchTo(id: Long) {
        app.scope.launch {
            app.realtime.stop()
            store.switchTo(id)
            app.startRealtime()
            refreshMe()
            reportDevice()
        }
    }

    /** True when this device holds the private key that matches the account's public key. */
    fun keysOk(): Boolean = Crypto.matches(store.privateKey, store.me.value?.publicKey)

    /** Restores (or creates) the E2E key using the current password, or an old password / recovery code if enc_key_pw is out of sync. */
    suspend fun unlockKeys(password: String, fallbackSecret: String? = null) = withContext(kotlinx.coroutines.NonCancellable) {
        api.post<Ok>("/me/verify-password", json("password" to password))
        val k: KeysOut = api.get("/me/keys")
        val blob = k.encKeyPw
        if (k.publicKey == null || (blob == null && k.encKeyRec == null)) {
            setupKeys(password)
            return@withContext
        }
        var repaired = false
        var priv = blob?.let {
            runCatching { withContext(Dispatchers.Default) { Crypto.unwrapKey(it, password) } }.getOrNull()
        }
        val fb = fallbackSecret?.trim().orEmpty()
        if (priv == null && fb.isNotEmpty()) {
            priv = k.encKeyRec?.let {
                runCatching { withContext(Dispatchers.Default) { Crypto.unwrapKey(it, Crypto.normalizeCode(fb)) } }.getOrNull()
            } ?: blob?.let {
                runCatching { withContext(Dispatchers.Default) { Crypto.unwrapKey(it, fb) } }.getOrNull()
            }
            if (priv != null) repaired = true
        }
        if (priv == null) {
            throw ApiException(
                0,
                if (fb.isEmpty()) "Key is encrypted with an older password. Enter your old password or recovery code below."
                else "Couldn't unlock the key with this password or recovery code",
            )
        }
        if (!Crypto.matches(priv, k.publicKey)) throw ApiException(0, "Stored key doesn't match this account")
        store.setPrivateKey(priv)
        if (repaired) {
            val wrapped = withContext(Dispatchers.Default) { Crypto.wrapKey(priv, password) }
            runCatching { store.updateMe(api.put("/me/keys", json("enc_key_pw" to wrapped))) }
        }
    }
}

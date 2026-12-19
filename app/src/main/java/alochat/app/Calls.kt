package alochat.app

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.webrtc.AudioTrack
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import alochat.core.JsonX
import alochat.core.UserBrief
import alochat.core.name
import alochat.core.type
import alochat.core.ui.Avatar
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

enum class CallState { Idle, Outgoing, Incoming, Connecting, Active }

/**
 * One 1:1 voice call at a time over WebRTC (audio only). Signaling goes through the app WebSocket (call.invite / answer / ice / end),
 * media peer-to-peer or through the aloChat TURN server. UI: [CallScreen].
 */
class CallManager(private val app: AloApp) {
    var state by mutableStateOf(CallState.Idle); private set
    var peer by mutableStateOf<UserBrief?>(null); private set
    var micOn by mutableStateOf(true); private set
    var speaker by mutableStateOf(false); private set
    var startedAt by mutableLongStateOf(0L); private set
    /** Why the last call ended, shown briefly ("Busy", "Declined"...). */
    var lastReason by mutableStateOf<String?>(null); private set

    private val factory: PeerConnectionFactory by lazy {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(app).createInitializationOptions())
        PeerConnectionFactory.builder().createPeerConnectionFactory()
    }
    private var pc: PeerConnection? = null
    private var callId: String? = null
    private var offer: String? = null
    private var audio: AudioTrack? = null
    private val pendingIce = mutableListOf<IceCandidate>()
    /** Our ICE candidates found before the server knows the call (sent right after call.invite). */
    private val outIce = mutableListOf<JsonObject>()
    @Volatile private var signalReady = false
    private var remoteSet = false
    private var ringtone: Ringtone? = null
    private var tone: ToneGenerator? = null
    private val audioManager get() = app.getSystemService(AudioManager::class.java)

    init {
        app.scope.launch { app.realtime.events.collect { runCatching { handle(it) } } }
    }

    // ---------- outgoing ----------

    fun call(to: UserBrief) {
        if (state != CallState.Idle) return
        val id = UUID.randomUUID().toString().replace("-", "")
        callId = id; peer = to; micOn = true; speaker = false; lastReason = null
        signalReady = false; synchronized(outIce) { outIce.clear() }
        state = CallState.Outgoing
        startService()
        app.scope.launch {
            runCatching {
                val c = createPeer()
                addLocalTracks(c)
                val sdp = c.create(true)
                c.setLocal(sdp)
                send("call.invite") { put("to", to.id); put("sdp", sdp.description) }
                flushOutIce()
                ringback(true)
                // nobody answered in time
                delay(45_000)
                if (state == CallState.Outgoing && callId == id) hangup("No answer")
            }.onFailure { end("Call failed") }
        }
    }

    // ---------- incoming ----------

    fun accept() {
        val sdp = offer ?: return
        if (state != CallState.Incoming) return
        stopRinging()
        state = CallState.Connecting
        speaker = false
        startService()
        app.scope.launch {
            runCatching {
                val c = createPeer()
                addLocalTracks(c)
                c.setRemote(SessionDescription(SessionDescription.Type.OFFER, sdp))
                remoteSet = true
                flushIce()
                val answer = c.create(false)
                c.setLocal(answer)
                send("call.answer") { put("sdp", answer.description) }
            }.onFailure { end("Call failed") }
        }
    }

    fun decline() {
        if (state == CallState.Incoming) send("call.decline") {}
        end(null)
    }

    fun hangup(reason: String? = null) {
        if (state != CallState.Idle) send("call.end") {}
        end(reason)
    }

    // ---------- controls ----------

    fun toggleMic() { micOn = !micOn; audio?.setEnabled(micOn) }

    fun toggleSpeaker() { speaker = !speaker; applySpeaker() }


    // ---------- signaling ----------

    private suspend fun handle(ev: JsonObject) {
        val id = ev["call_id"]?.jsonPrimitive?.content
        when (ev.type) {
            "call.incoming" -> {
                val from = ev["from"]?.let { JsonX.decodeFromJsonElement(UserBrief.serializer(), it) } ?: return
                if (state != CallState.Idle) {
                    // already in a call: tell the caller we're busy
                    app.realtime.send(buildJsonObject { put("type", "call.decline"); put("call_id", id ?: "") }.toString())
                    return
                }
                callId = id; peer = from; offer = ev["sdp"]?.jsonPrimitive?.content
                micOn = true; lastReason = null; remoteSet = false; pendingIce.clear(); signalReady = true
                state = CallState.Incoming
                ring()
                showIncoming(from)
            }
            "call.answered" -> if (id == callId && state == CallState.Outgoing) {
                ringback(false)
                state = CallState.Connecting
                pc?.setRemote(SessionDescription(SessionDescription.Type.ANSWER, ev["sdp"]!!.jsonPrimitive.content))
                remoteSet = true
                flushIce()
            }
            "call.ice" -> if (id == callId) {
                val c = ev["candidate"]?.jsonObject ?: return
                val cand = IceCandidate(c["sdpMid"]?.jsonPrimitive?.content, c["sdpMLineIndex"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0, c["candidate"]!!.jsonPrimitive.content)
                if (remoteSet) pc?.addIceCandidate(cand) else pendingIce += cand
            }
            "call.taken" -> if (id == callId && state == CallState.Incoming) end(null)  // answered on another device
            "call.ended" -> if (id == callId) end(when (ev["reason"]?.jsonPrimitive?.content) { "declined" -> "Declined"; else -> "Call ended" })
            "call.failed" -> if (id == callId) end(ev["reason"]?.jsonPrimitive?.content ?: "Call failed")
        }
    }

    private fun send(type: String, body: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) {
        val id = callId ?: return
        app.realtime.send(buildJsonObject { put("type", type); put("call_id", id); body() }.toString())
    }

    private fun flushOutIce() {
        val list = synchronized(outIce) { signalReady = true; outIce.toList().also { outIce.clear() } }
        list.forEach { c -> send("call.ice") { put("candidate", c) } }
    }

    private fun flushIce() {
        pendingIce.forEach { pc?.addIceCandidate(it) }
        pendingIce.clear()
    }

    // ---------- WebRTC ----------

    private suspend fun createPeer(): PeerConnection {
        val ice: JsonObject = app.api.get("/calls/ice")
        val servers = (ice["ice_servers"] as kotlinx.serialization.json.JsonArray).map { s ->
            val o = s.jsonObject
            val urls = (o["urls"] as kotlinx.serialization.json.JsonArray).map { it.jsonPrimitive.content }
            PeerConnection.IceServer.builder(urls).apply {
                o["username"]?.let { setUsername(it.jsonPrimitive.content) }
                o["credential"]?.let { setPassword(it.jsonPrimitive.content) }
            }.createIceServer()
        }
        val config = PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val c = factory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(c: IceCandidate) {
                val cand = buildJsonObject { put("sdpMid", c.sdpMid); put("sdpMLineIndex", c.sdpMLineIndex); put("candidate", c.sdp) }
                synchronized(outIce) { if (!signalReady) { outIce += cand; return } }
                send("call.ice") { put("candidate", cand) }
            }
            override fun onConnectionChange(s: PeerConnection.PeerConnectionState) {
                when (s) {
                    PeerConnection.PeerConnectionState.CONNECTED -> app.scope.launch {
                        if (state != CallState.Active && callId != null) { state = CallState.Active; startedAt = System.currentTimeMillis(); applySpeaker() }
                    }
                    PeerConnection.PeerConnectionState.FAILED -> app.scope.launch { hangup("Connection lost") }
                    else -> Unit
                }
            }
            override fun onTrack(t: RtpTransceiver) {}
            override fun onSignalingChange(s: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) {}
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) {}
            override fun onAddStream(s: MediaStream) {}
            override fun onRemoveStream(s: MediaStream) {}
            override fun onDataChannel(d: org.webrtc.DataChannel) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(r: RtpReceiver, s: Array<out MediaStream>) {}
        }) ?: throw IllegalStateException("No peer connection")
        pc = c
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        applySpeaker()
        return c
    }

    private fun addLocalTracks(c: PeerConnection) {
        val a = factory.createAudioTrack("a0", factory.createAudioSource(MediaConstraints()))
        a.setEnabled(micOn)
        audio = a
        c.addTrack(a, listOf("s0"))
    }

    private suspend fun PeerConnection.create(offer: Boolean): SessionDescription = suspendCoroutine { cont ->
        val obs = object : SdpObserver {
            override fun onCreateSuccess(d: SessionDescription) = cont.resume(d)
            override fun onCreateFailure(e: String?) = cont.resumeWithException(IllegalStateException(e))
            override fun onSetSuccess() {}
            override fun onSetFailure(e: String?) {}
        }
        val mc = MediaConstraints().apply {
            mandatory += MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true")
        }
        if (offer) createOffer(obs, mc) else createAnswer(obs, mc)
    }

    private suspend fun PeerConnection.setLocal(d: SessionDescription) = setDesc(d, true)
    private suspend fun PeerConnection.setRemote(d: SessionDescription) = setDesc(d, false)
    private suspend fun PeerConnection.setDesc(d: SessionDescription, local: Boolean): Unit = suspendCoroutine { cont ->
        val obs = object : SdpObserver {
            override fun onCreateSuccess(d: SessionDescription) {}
            override fun onCreateFailure(e: String?) {}
            override fun onSetSuccess() = cont.resume(Unit)
            override fun onSetFailure(e: String?) = cont.resumeWithException(IllegalStateException(e))
        }
        if (local) setLocalDescription(obs, d) else setRemoteDescription(obs, d)
    }

    @Suppress("DEPRECATION")
    private fun applySpeaker() {
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                val am = audioManager
                val want = if (speaker) android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                am.availableCommunicationDevices.firstOrNull { it.type == want }?.let { am.setCommunicationDevice(it) }
            } else audioManager.isSpeakerphoneOn = speaker
        }
    }

    // ---------- sounds, notification, cleanup ----------

    private fun ring() {
        runCatching {
            ringtone = RingtoneManager.getRingtone(app, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply {
                isLooping = true
                play()
            }
        }
    }

    private fun ringback(on: Boolean) {
        runCatching {
            if (on) { tone = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70).apply { startTone(ToneGenerator.TONE_SUP_RINGTONE) } }
            else { tone?.stopTone(); tone?.release(); tone = null }
        }
    }

    private fun stopRinging() {
        runCatching { ringtone?.stop() }
        ringtone = null
        app.getSystemService(android.app.NotificationManager::class.java).cancel(NOTIF_INCOMING)
    }

    /** Full-screen incoming call notification (also wakes the screen / shows over the lock screen). */
    private fun showIncoming(from: UserBrief) {
        val open = PendingIntent.getActivity(
            app, 41, Intent(app, MainActivity::class.java)
                .putExtra("nav", "call:")
                .putExtra(MainActivity.EXTRA_INTERNAL_NAV_TOKEN, app.internalNavigationToken)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val decline = PendingIntent.getService(
            app, 42, Intent(app, CallService::class.java).setAction(CallService.ACTION_DECLINE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val person = Person.Builder().setName(from.name()).setImportant(true).build()
        val n = NotificationCompat.Builder(app, AloApp.CH_CALLS)
            .setSmallIcon(R.drawable.ic_stat)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(person, decline, open))
            .setContentText(localized(alochat.app.R.string.voice_call))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(open, true)
            .setOngoing(true)
            .build()
        runCatching { app.getSystemService(android.app.NotificationManager::class.java).notify(NOTIF_INCOMING, n) }
    }

    private fun startService() {
        runCatching { app.startForegroundService(Intent(app, CallService::class.java)) }
    }

    private fun end(reason: String?) {
        stopRinging()
        ringback(false)
        runCatching { audio?.dispose() }
        runCatching { pc?.close() }
        runCatching { pc?.dispose() }
        pc = null; audio = null
        callId = null; offer = null; remoteSet = false; pendingIce.clear(); signalReady = false; synchronized(outIce) { outIce.clear() }
        runCatching { audioManager.mode = AudioManager.MODE_NORMAL }
        if (Build.VERSION.SDK_INT >= 31) runCatching { audioManager.clearCommunicationDevice() }
        lastReason = reason
        state = CallState.Idle
        app.stopService(Intent(app, CallService::class.java))
    }

    companion object {
        const val NOTIF_INCOMING = 950_001
        const val NOTIF_ONGOING = 950_002
    }
}

/** Keeps the microphone working while a call runs in the background. */
class CallService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val calls = (application as AloApp).calls
        if (intent?.action == ACTION_DECLINE) { calls.decline(); stopSelf(); return START_NOT_STICKY }
        if (intent?.action == ACTION_HANGUP) { calls.hangup(); stopSelf(); return START_NOT_STICKY }
        val open = PendingIntent.getActivity(
            this, 43, Intent(this, MainActivity::class.java)
                .putExtra("nav", "call:")
                .putExtra(MainActivity.EXTRA_INTERNAL_NAV_TOKEN, (application as AloApp).internalNavigationToken)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val hang = PendingIntent.getService(this, 44, Intent(this, CallService::class.java).setAction(ACTION_HANGUP), PendingIntent.FLAG_IMMUTABLE)
        val person = Person.Builder().setName(calls.peer?.name() ?: "aloChat").build()
        val n: Notification = NotificationCompat.Builder(this, AloApp.CH_ONGOING_CALL)
            .setSmallIcon(R.drawable.ic_stat)
            .setStyle(NotificationCompat.CallStyle.forOngoingCall(person, hang))
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .build()
        runCatching {
            if (Build.VERSION.SDK_INT >= 30) startForeground(CallManager.NOTIF_ONGOING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(CallManager.NOTIF_ONGOING, n)
        }
        return START_NOT_STICKY
    }

    companion object {
        const val ACTION_DECLINE = "alochat.call.DECLINE"
        const val ACTION_HANGUP = "alochat.call.HANGUP"
    }
}

/** Full-screen call UI: incoming (accept/decline), calling, and the active call with its controls. */
@Composable
fun CallScreen(nav: Nav) {
    val ctx = LocalContext.current
    val calls = ctx.xd.calls
    val activity = ctx as? android.app.Activity
    // over the lock screen only while there is a call
    DisposableEffect(Unit) {
        activity?.setShowWhenLocked(true); activity?.setTurnScreenOn(true)
        onDispose { activity?.setShowWhenLocked(false); activity?.setTurnScreenOn(false) }
    }
    LaunchedEffect(calls.state) { if (calls.state == CallState.Idle) { delay(900); nav.back() } }
    var now by androidx.compose.runtime.remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }
    val peer = calls.peer
    val acceptPerms = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[android.Manifest.permission.RECORD_AUDIO] == true) calls.accept() else calls.decline()
    }
    fun accept() {
        val need = arrayOf(android.Manifest.permission.RECORD_AUDIO)
        if (need.all { ctx.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }) calls.accept() else acceptPerms.launch(need)
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF101014))) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(peer?.avatar, 120.dp)
            Spacer(Modifier.height(20.dp))
            peer?.let { alochat.core.ui.UserName(it, style = MaterialTheme.typography.headlineSmall, color = Color.White, badge = 24.dp) }
            Spacer(Modifier.height(6.dp))
            Text(
                when (calls.state) {
                    CallState.Incoming -> "Incoming call"
                    CallState.Outgoing -> "Calling…"
                    CallState.Connecting -> "Connecting…"
                    CallState.Active -> fmtMs(now - calls.startedAt)
                    CallState.Idle -> calls.lastReason ?: "Call ended"
                },
                color = Color.White.copy(alpha = 0.75f),
            )
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (calls.state == CallState.Incoming) {
                Row(horizontalArrangement = Arrangement.spacedBy(72.dp)) {
                    CallButton(Icons.Rounded.CallEnd, "Decline", Color(0xFFE5484D)) { calls.decline() }
                    CallButton(Icons.Rounded.Call, "Accept", Color(0xFF30A46C)) { accept() }
                }
            } else if (calls.state != CallState.Idle) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ToggleButton(Icons.Rounded.VolumeUp, Icons.Rounded.PhoneInTalk, "Speaker", calls.speaker) { calls.toggleSpeaker() }
                    ToggleButton(Icons.Rounded.Mic, Icons.Rounded.MicOff, "Microphone", calls.micOn) { calls.toggleMic() }
                }
                Spacer(Modifier.height(28.dp))
                CallButton(Icons.Rounded.CallEnd, "End call", Color(0xFFE5484D)) { calls.hangup() }
            }
        }
    }
}

@Composable
private fun CallButton(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(onClick = onClick, modifier = Modifier.size(72.dp), shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = color, contentColor = Color.White)) {
            Icon(icon, label, Modifier.size(32.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ToggleButton(on: ImageVector, off: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    FilledIconButton(onClick = onClick, modifier = Modifier.size(56.dp), shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (active) Color.White else Color.White.copy(alpha = 0.18f),
            contentColor = if (active) Color.Black else Color.White,
        )) { Icon(if (active) on else off, label) }
}

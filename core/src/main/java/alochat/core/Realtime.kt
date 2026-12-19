package alochat.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Single WebSocket per process with automatic reconnect.
 * [presence]: this app shows the user as "online" while it is on screen (the admin app passes false).
 */
class Realtime(private val http: OkHttpClient, private val tokenProvider: () -> String?, private val presence: Boolean = true) {
    /** App on screen; the server counts the user online only then (the socket also lives in the background for notifications). */
    @Volatile private var active = false

    fun setActive(value: Boolean) {
        active = value
        if (presence) ws?.send("""{"type":"state","active":$value}""")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<JsonObject>(extraBufferCapacity = 256)
    val events = _events.asSharedFlow()
    private val _connected = MutableStateFlow(false)
    val connected = _connected.asStateFlow()

    private var ws: WebSocket? = null
    private var loop: Job? = null
    @Volatile private var wanted = false

    fun start() {
        if (wanted) return
        wanted = true
        loop = scope.launch {
            var backoff = 1000L
            while (wanted) {
                val token = tokenProvider() ?: break
                val closed = kotlinx.coroutines.CompletableDeferred<Int>()
                ws = http.newWebSocket(
                    Request.Builder().url("${Config.WS}?token=$token&fg=${if (presence && active) 1 else 0}").build(),
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            _connected.value = true
                            backoff = 1000L
                            _events.tryEmit(JsonObject(mapOf("type" to kotlinx.serialization.json.JsonPrimitive("ws.open"))))
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            runCatching { JsonX.parseToJsonElement(text).jsonObject }.getOrNull()?.let { _events.tryEmit(it) }
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            closed.complete(code)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            closed.complete(response?.code ?: -1)
                        }
                    },
                )
                val code = closed.await()
                _connected.value = false
                if (code == 4401) {
                    // Session revoked / banned: the server already pushed the reason event.
                    break
                }
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(30_000L)
            }
            wanted = false
        }
    }

    fun stop() {
        wanted = false
        ws?.close(1000, null)
        ws = null
        loop?.cancel()
        _connected.value = false
    }

    fun restart() {
        stop()
        start()
    }

    /** Sends a raw JSON message (call signaling). False when not connected. */
    fun send(json: String): Boolean = ws?.send(json) ?: false

    fun sendTyping(conversationId: Long) {
        ws?.send("""{"type":"typing","conversation_id":$conversationId}""")
    }
}

val JsonObject.type: String get() = this["type"]?.jsonPrimitive?.content ?: ""

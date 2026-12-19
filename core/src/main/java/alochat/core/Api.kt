package alochat.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ApiException(val code: Int, override val message: String) : Exception(message)

enum class AuthEvent { SignedOut, Banned }

/** [app] goes into X-App ("admin" unlocks the aloChat owner's moderation powers in groups/channels on the server). */
class Api(private val tokenProvider: () -> String?, private val regionProvider: () -> String? = { null }, private val app: String = "client") {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val _authEvents = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 4)
    val authEvents = _authEvents.asSharedFlow()

    private val jsonType = "application/json".toMediaType()

    suspend fun <T> call(method: String, path: String, body: RequestBody?, ser: KSerializer<T>): T =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(Config.API + path)
            val sent = tokenProvider()
            sent?.let { b.header("Authorization", "Bearer $it") }
            regionProvider()?.let { b.header("X-Region", it) }
            b.header("X-App", app)
            b.method(method, body ?: if (method == "GET" || method == "DELETE") null else ByteArray(0).toRequestBody())
            val resp = try {
                http.newCall(b.build()).await()
            } catch (e: IOException) {
                throw ApiException(0, "No connection")
            }
            resp.use {
                val text = it.body.string()
                if (!it.isSuccessful) {
                    val msg = parseError(text, it.code)
                    // only when the token we sent is still the active one (not after a switch or sign-out)
                    if (it.code == 401 && sent != null && tokenProvider() == sent && !path.startsWith("/auth/")) {
                        _authEvents.tryEmit(AuthEvent.SignedOut)
                    }
                    if (it.code == 403 && msg == "banned") _authEvents.tryEmit(AuthEvent.Banned)
                    throw ApiException(it.code, msg)
                }
                JsonX.decodeFromString(ser, text.ifEmpty { "{}" })
            }
        }

    private fun parseError(text: String, code: Int): String = try {
        when (val d = (JsonX.parseToJsonElement(text) as JsonObject)["detail"]) {
            is JsonPrimitive -> d.content
            is JsonArray -> {
                val first = d.firstOrNull() as? JsonObject
                val field = (first?.get("loc") as? JsonArray)?.lastOrNull()?.jsonPrimitive?.content
                if (field != null) "Invalid ${field.replace('_', ' ')}" else "Invalid input"
            }
            else -> "Error $code"
        }
    } catch (_: Exception) {
        if (code >= 500) "Server error" else "Error $code"
    }

    fun jsonBody(obj: JsonElement): RequestBody = obj.toString().toRequestBody(jsonType)

    inline fun <reified T> body(value: T): RequestBody = jsonBody(JsonX.encodeToJsonElement(serializer<T>(), value))

    suspend inline fun <reified T> get(path: String): T = call("GET", path, null, serializer())
    suspend inline fun <reified T> delete(path: String): T = call("DELETE", path, null, serializer())
    suspend inline fun <reified T> post(path: String, json: JsonElement? = null): T =
        call("POST", path, json?.let { jsonBody(it) }, serializer())
    suspend inline fun <reified T> patch(path: String, json: JsonElement): T = call("PATCH", path, jsonBody(json), serializer())
    suspend inline fun <reified T> put(path: String, json: JsonElement): T = call("PUT", path, jsonBody(json), serializer())

    suspend inline fun <reified T> upload(
        path: String,
        file: File,
        mime: String,
        fields: Map<String, String> = emptyMap(),
    ): T {
        val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
        fields.forEach { (k, v) -> mb.addFormDataPart(k, v) }
        mb.addFormDataPart("file", file.name, file.asRequestBodyCompat(mime))
        return call("POST", path, mb.build(), serializer())
    }
}

fun File.asRequestBodyCompat(mime: String): RequestBody =
    object : RequestBody() {
        override fun contentType() = mime.toMediaType()
        override fun contentLength() = length()
        override fun writeTo(sink: okio.BufferedSink) {
            inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    sink.write(buf, 0, n)
                }
            }
        }
    }

suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = cont.resume(response)
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }
    })
    cont.invokeOnCancellation { cancel() }
}

@kotlinx.serialization.Serializable
class Ok

fun json(vararg pairs: Pair<String, Any?>): JsonObject = buildJsonObject {
    for ((k, v) in pairs) put(k, v.toJsonElement())
}

private fun Any?.toJsonElement(): JsonElement = when (this) {
    null -> kotlinx.serialization.json.JsonNull
    is JsonElement -> this
    is String -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is List<*> -> JsonArray(map { it.toJsonElement() })
    else -> JsonPrimitive(toString())
}

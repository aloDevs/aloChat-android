package alochat.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import alochat.core.ApiException
import alochat.core.ChatMsg
import alochat.core.ChatPoll
import alochat.core.LocalMedia
import alochat.core.MediaItem
import alochat.core.Message
import alochat.core.json
import alochat.core.name
import alochat.core.ui.userMessage
import java.io.File

/** One attachment of a message being forwarded; [fetch] returns the plain (decrypted) local file. */
class FwdMedia(
    val kind: String,
    val mime: String,
    val name: String?,
    val w: Int?,
    val h: Int?,
    val fetch: suspend () -> File,
)

/**
 * Everything a forwarded message carries, independent of where it came from (encrypted DM or group/channel).
 * [voiceMs] set = a voice message (its audio is media[0]). [roomMessageId] set = a group/channel message,
 * which the server copies itself (media, poll, voice) when the target is a group/channel too.
 */
class FwdItem(
    val text: String,
    val from: String,
    val fromUserId: Long?,
    val share: ShareRef? = null,
    val poll: ChatPoll? = null,
    val voiceMs: Long? = null,
    val wave: List<Int>? = null,
    val media: List<FwdMedia> = emptyList(),
    val missingMedia: Int = 0,
    val roomMessageId: Long? = null,
)

private fun mimeOf(kind: String, name: String?): String = when (kind) {
    "image" -> "image/webp"
    "gif" -> "image/gif"
    "video" -> "video/mp4"
    "voice" -> "audio/mp4"
    else -> name?.substringAfterLast('.', "")?.lowercase()?.let { android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
        ?: "application/octet-stream"
}

private fun extOf(kind: String) = when (kind) { "gif" -> "gif"; "video" -> "mp4"; "voice" -> "m4a"; else -> "webp" }

/** A decrypted DM message as a forward item. [senderName] = who wrote it (used unless it was forwarded already). */
fun dmFwd(app: AloApp, m: Message, p: DmPayload, senderName: String): FwdItem {
    fun row(id: String): MediaItem? = m.media.firstOrNull { it.id == id }?.takeIf { it.url != null && !it.expired }
    val voice = p.m.firstOrNull { it.kind == "voice" }
    val refs = if (voice != null) listOf(voice) else p.m
    val media = refs.mapNotNull { r ->
        val url = row(r.id)?.url ?: return@mapNotNull null
        FwdMedia(r.kind, r.mime.ifBlank { mimeOf(r.kind, r.n) }, r.n, r.w, r.h) { Dm.file(app, app, r, url) }
    }
    return FwdItem(
        text = p.t,
        from = p.f ?: senderName,
        fromUserId = p.fu ?: if (p.f == null) m.senderId else null,
        share = p.s,
        voiceMs = voice?.let { it.d ?: 0L },
        wave = voice?.wv,
        media = media,
        missingMedia = refs.size - media.size,
    )
}

/** A group/channel message as a forward item ([channelTitle] = the channel it was posted in, if any). */
fun roomFwd(app: AloApp, m: ChatMsg, channelTitle: String?): FwdItem {
    val src = m.mirror?.message ?: m
    val chan = m.mirror?.chat?.title ?: channelTitle
    val all = if (src.voice) src.media.take(1) else src.media
    val media = all.filter { it.url != null && !it.expired }.map { x ->
        val kind = if (src.voice) "voice" else x.kind
        FwdMedia(kind, mimeOf(kind, x.name), x.name, x.width, x.height) {
            downloadPlainFile(app, app, x.id, x.name ?: "${x.id}.${extOf(kind)}", x.url!!)
        }
    }
    return FwdItem(
        text = src.text,
        from = src.fwd?.name ?: chan ?: src.sender?.name() ?: "Deleted account",
        fromUserId = src.fwd?.userId ?: if (src.fwd == null && chan == null) (src.sender?.id ?: src.senderId) else null,
        share = src.share?.let { ShareRef(it.type, it.id) },
        poll = src.poll,
        voiceMs = if (src.voice) (src.voiceMs ?: 0L) else null,
        wave = src.wave,
        media = media,
        missingMedia = all.size - media.size,
        roomMessageId = m.id,
    )
}

private fun FwdItem.nothingLeft(text: String) =
    text.isBlank() && share == null && media.isEmpty() && poll == null

private fun FwdItem.emptyError() = ApiException(410, if (missingMedia > 0) "Media unavailable" else "Nothing to forward")

/** Sends [items] in order; one failing doesn't stop the rest. Returns the snackbar text (throws when nothing went). */
private suspend fun forwardAll(items: List<FwdItem>, send: suspend (FwdItem) -> Unit): String {
    var ok = 0
    var err: Throwable? = null
    for (it in items) {
        try { send(it); ok++ } catch (e: CancellationException) { throw e } catch (e: Exception) { err = e }
    }
    return when {
        err == null -> if (items.size > 1) "Forwarded ${items.size} messages" else "Forwarded"
        ok == 0 -> throw ApiException(0, err.userMessage())
        else -> "Forwarded $ok of ${items.size} · ${err.userMessage()}"
    }
}

/** Forwards into a group/channel: a server-side copy for group/channel messages, re-upload for DM ones. */
suspend fun forwardToRoom(app: AloApp, chatId: Long, items: List<FwdItem>): String = forwardAll(items) { sendToRoom(app, chatId, it) }

private suspend fun sendToRoom(app: AloApp, chatId: Long, item: FwdItem) {
    item.roomMessageId?.let { id ->
        val r: JsonObject = app.api.post("/chat-messages/$id/forward", json("chat_ids" to listOf(chatId)))
        val done = r["forwarded_to"]?.jsonArray?.mapNotNull { it.jsonPrimitive.longOrNull }.orEmpty()
        if (chatId !in done) throw ApiException(403, "You can't post there")
        return
    }
    // groups/channels only show posts and videos as cards
    val share = item.share?.takeIf { it.type == "post" || it.type == "clip" }
    val text = item.text
    if (text.isBlank() && share == null && item.media.isEmpty() && item.poll == null) {
        throw if (item.share != null) ApiException(422, "Stories can't be forwarded here") else item.emptyError()
    }
    if (item.voiceMs != null && item.media.isNotEmpty()) {
        val audio = item.media.first().fetch()
        val up: MediaItem = app.api.upload("/media", audio, "audio/mp4")
        app.api.post<ChatMsg>("/chats/$chatId/messages", json(
            "media_ids" to listOf(up.id), "voice" to true, "voice_ms" to item.voiceMs, "wave" to item.wave?.take(64), "fwd_user_id" to item.fromUserId,
        ))
        return
    }
    val ids = item.media.map { f ->
        val file = f.fetch()
        if (f.kind == "file") app.api.upload<MediaItem>("/media", file, "application/octet-stream", mapOf("name" to (f.name ?: file.name))).id
        else app.api.upload<MediaItem>("/media", file, f.mime).id
    }
    app.api.post<ChatMsg>("/chats/$chatId/messages", json(
        "text" to text,
        "media_ids" to ids,
        "share" to share?.let { json("type" to it.type, "id" to it.id) },
        "poll" to item.poll?.let { p -> json("question" to p.question, "options" to p.options.map { it.text }, "multiple" to p.multiple) },
        "fwd_user_id" to item.fromUserId,
    ))
}

/** Forwards into a private chat: every file is decrypted/downloaded and uploaded again, encrypted for that chat. */
suspend fun forwardToUser(app: AloApp, userId: Long, items: List<FwdItem>): String {
    val conv: alochat.core.Conversation = app.api.post("/dm/with/$userId")
    val k = Dm.key(app, conv) ?: throw ApiException(0, "Messages can't be encrypted on this device")
    return forwardAll(items) { sendToDm(app, conv.id, k, it) }
}

private suspend fun sendToDm(app: AloApp, convId: Long, k: ByteArray, item: FwdItem) {
    // private chats have no polls: the question and options go as text
    val text = item.poll?.let { p -> (listOf(p.question) + p.options.map { "• ${it.text}" }).joinToString("\n") }
        ?.let { if (item.text.isBlank()) it else item.text + "\n\n" + it } ?: item.text
    if (item.nothingLeft(text)) throw item.emptyError()
    val refs = item.media.map { f ->
        val file = f.fetch()
        uploadEncrypted(app, app, listOf(LocalMedia(file, f.mime, f.kind, f.w, f.h, if (f.kind == "file") (f.name ?: file.name) else null))).first()
            .let { if (f.kind == "voice") it.copy(d = item.voiceMs ?: 0L, wv = item.wave) else it }
    }
    // a private message holds up to 4 attachments: more go as extra messages
    val chunks = if (refs.isEmpty()) listOf(emptyList()) else refs.chunked(MAX_ATTACHMENTS)
    chunks.forEachIndexed { i, chunk ->
        val payload = DmPayload(t = if (i == 0) text else "", m = chunk, s = if (i == 0) item.share else null, f = item.from, fu = item.fromUserId)
        val body = withContext(Dispatchers.Default) { Dm.encode(k, payload) }
        app.api.post<Message>("/dm/$convId/messages", json("body" to body, "media_ids" to chunk.map { it.id }))
    }
}

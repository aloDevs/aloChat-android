package alochat.app

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import alochat.core.AppNotification
import alochat.core.Conversation
import alochat.core.JsonX
import alochat.core.Message
import alochat.core.UserBrief
import alochat.core.name
import alochat.core.type

/** Keeps the WebSocket alive in the background and turns events into system notifications. */
class RealtimeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val app get() = applicationContext as AloApp
    private val nm get() = getSystemService(NotificationManager::class.java)
    private val convCache = HashMap<Long, Conversation>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ServiceCompat.startForeground(
            this, ONGOING_ID, ongoing(false),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0,
        )
        app.realtime.start()
        scope.launch { app.realtime.connected.collect { nm.notify(ONGOING_ID, ongoing(it)) } }
        scope.launch { app.allEvents.collect { (acc, ev) -> handle(acc, ev) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun foreground() = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    /** Short label of an account, shown when several accounts are signed in. */
    private fun accountTag(acc: Long): String? {
        val list = app.store.accounts.value
        if (list.size < 2) return null
        return list.firstOrNull { it.id == acc }?.me?.handle?.let { "@$it" }
    }

    private fun handle(acc: Long, ev: JsonObject) {
        val active = acc == app.store.me.value?.id
        when (ev.type) {
            "dm.message" -> {
                val m = JsonX.decodeFromJsonElement(Message.serializer(), ev["message"]!!)
                val sender = ev["sender"]?.let { JsonX.decodeFromJsonElement(UserBrief.serializer(), it) }
                if (m.senderId == acc) return
                if (ev["muted_for"].toString().contains(acc.toString())) return
                if (active && app.openChatId == m.conversationId && foreground()) return
                if (active) scope.launch { showMessage(m, sender) }
                else post(
                    Notifs.dmOtherAccount(m.conversationId), AloApp.CH_MESSAGES,
                    listOfNotNull(sender?.name() ?: "New message", accountTag(acc)).joinToString(" · "),
                    "New message", "acct:$acc;chat:${m.conversationId}",
                )
            }
            "dm.read" -> if (ev.long("user_id") == acc) Notifs.clearDm(this, ev.long("conversation_id"))
            "chat.read" -> Notifs.clearRoom(this, ev.long("chat_id"))
            "notifications.read" -> Notifs.clearActivity(this)
            "chat.message" -> {
                if (ev["muted"]?.toString() == "true") return
                val chat = JsonX.decodeFromJsonElement(alochat.core.ChatBrief.serializer(), ev["chat"]!!)
                val m = JsonX.decodeFromJsonElement(alochat.core.ChatMsg.serializer(), ev["message"]!!)
                if (m.mine) return
                if (active && app.openRoomId == chat.id && foreground()) return
                val sender = ev["sender"]?.takeIf { it.toString() != "null" }?.let { JsonX.decodeFromJsonElement(UserBrief.serializer(), it) }
                val text = (if (sender != null) "${sender.name()}: " else "") + m.preview()
                post(
                    Notifs.room(chat.id), AloApp.CH_MESSAGES,
                    listOfNotNull(chat.title, accountTag(acc).takeIf { !active }).joinToString(" · "),
                    text,
                    if (active) "room:${chat.id}" else "acct:$acc;room:${chat.id}",
                )
            }
            "service.message" -> {
                // aloChat service chat: login codes and important notices
                val text = ev["message"]?.let { (it as? kotlinx.serialization.json.JsonObject)?.get("text") }?.let { (it as kotlinx.serialization.json.JsonPrimitive).content } ?: return
                post(Notifs.activity(900_000), AloApp.CH_ACTIVITY, "aloChat" + (accountTag(acc)?.let { " · $it" } ?: "").takeIf { !active }.orEmpty(),
                    text.lineSequence().first(), if (active) "service:" else "acct:$acc;service:")
            }
            "notification" -> {
                if (active && foreground()) return
                val n = JsonX.decodeFromJsonElement(AppNotification.serializer(), ev["notification"]!!)
                val title = listOfNotNull(n.actor?.name() ?: if (n.type == "system") "aloChat · System" else "aloChat", accountTag(acc).takeIf { !active }).joinToString(" · ")
                val nav = when {
                    // System notices (removals, strikes, appeal results, account) open their detail page
                    n.type == "system" -> "notice:${n.id}"
                    n.ticketId != null -> "ticket:${n.ticketId}"
                    n.chatId != null -> "room:${n.chatId}"
                    n.clipId != null -> "clip:${n.clipId}"
                    n.postId != null -> "post:${n.postId}"
                    n.actor != null -> "user:${n.actor!!.id}"
                    else -> null
                }
                post(
                    Notifs.activity(n.id),
                    AloApp.CH_ACTIVITY,
                    title,
                    notificationText(n).replaceFirstChar { it.uppercase() },
                    if (active) nav else nav?.let { "acct:$acc;$it" },
                )
            }
        }
    }

    private suspend fun showMessage(m: Message, sender: UserBrief?) {
        val conv = convCache[m.conversationId] ?: runCatching { app.api.get<Conversation>("/dm/${m.conversationId}") }
            .getOrNull()?.also { convCache[m.conversationId] = it }
        val text = conv?.let { Dm.preview(Dm.decode(Dm.key(app, it), m.body)) } ?: "New message"
        post(
            Notifs.dm(m.conversationId),
            AloApp.CH_MESSAGES,
            (sender ?: conv?.peer)?.name() ?: "New message",
            text,
            "chat:${m.conversationId}",
        )
    }

    private fun post(id: Int, channel: String, title: String, text: String, nav: String?) {
        val n = NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openIntent(nav, id))
            .setPriority(if (channel == AloApp.CH_MESSAGES) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { nm.notify(id, n) }
    }

    private fun openIntent(nav: String?, req: Int): PendingIntent {
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (nav != null) {
            i.putExtra("nav", nav)
            i.putExtra(MainActivity.EXTRA_INTERNAL_NAV_TOKEN, (application as AloApp).internalNavigationToken)
        }
        return PendingIntent.getActivity(this, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun ongoing(connected: Boolean): Notification =
        NotificationCompat.Builder(this, AloApp.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("aloChat is running")
            .setContentText(if (connected) "Connected" else "Connecting…")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent(null, 0))
            .build()

    companion object {
        const val ONGOING_ID = 1
    }
}

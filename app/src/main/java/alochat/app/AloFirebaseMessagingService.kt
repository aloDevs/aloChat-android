package alochat.app

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Receives background pushes. WebSocket remains responsible for foreground live state and calls. */
class AloFirebaseMessagingService : FirebaseMessagingService() {
    private val app get() = applicationContext as AloApp

    override fun onNewToken(token: String) {
        app.registerFcmTokenWhenReady(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val kind = data["kind"] ?: "activity"
        if (!app.prefs.pushEnabled(kind)) return
        if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return

        val nav = data["nav"]
        val title = data["title"] ?: "aloChat"
        val body = data["body"] ?: "You have a new notification"
        val id = data["id"]?.toIntOrNull() ?: (data.toString().hashCode() and 0x7fffffff)
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (!nav.isNullOrBlank()) intent.putExtra("nav", nav)
        val pending = PendingIntent.getActivity(
            this, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val channel = when (kind) {
            "messages" -> AloApp.CH_MESSAGES
            "calls" -> AloApp.CH_CALLS
            else -> AloApp.CH_ACTIVITY
        }
        val notification = NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setPriority(if (kind == "messages" || kind == "calls") NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(id, notification) }
    }
}

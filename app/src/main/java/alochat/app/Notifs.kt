package alochat.app

import android.app.NotificationManager
import android.content.Context

/** Notification ids in one place, so the app can remove what the user has already read. */
object Notifs {
    fun dm(cid: Long) = (cid % 100_000).toInt() + 200_000
    fun dmOtherAccount(cid: Long) = (cid % 100_000).toInt() + 300_000
    fun room(id: Long) = (id % 100_000).toInt() + 400_000
    fun activity(nid: Long) = (nid % 100_000).toInt() + 1000

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    fun clearDm(ctx: Context, cid: Long) {
        runCatching { nm(ctx).cancel(dm(cid)); nm(ctx).cancel(dmOtherAccount(cid)) }
    }

    fun clearRoom(ctx: Context, id: Long) {
        runCatching { nm(ctx).cancel(room(id)) }
    }

    /** Removes every Activity notification (likes, comments, follows, moderation...). */
    fun clearActivity(ctx: Context) {
        runCatching {
            val m = nm(ctx)
            m.activeNotifications.filter { it.notification.channelId == AloApp.CH_ACTIVITY }.forEach { m.cancel(it.id) }
        }
    }
}

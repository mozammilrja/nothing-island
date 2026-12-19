package dev.island

import android.app.Notification
import android.app.PendingIntent
import android.media.session.MediaSession
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.os.BundleCompat
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Forwards notifications to the providers. Content is processed in memory only and never stored or sent anywhere.
 */
@AndroidEntryPoint
class IslandNotificationListener : NotificationListenerService() {
    @Inject lateinit var runtime: IslandRuntime

    override fun onListenerConnected() {
        instance = this
        runtime.notifications.interruptionFilter = currentInterruptionFilter
        runtime.notifications.requestSnapshot = { instance?.snapshot() }
        runtime.media.connect()
        snapshot()
        runtime.checkHealth()
    }

    override fun onListenerDisconnected() {
        instance = null
        runtime.checkHealth()
    }

    /** A media notification can reopen the exact browser tab when the controller has no launch activity. */
    fun mediaIntent(pkg: String, token: MediaSession.Token): PendingIntent? = runCatching {
        activeNotifications?.firstNotNullOfOrNull { sbn ->
            if (sbn.packageName != pkg) return@firstNotNullOfOrNull null
            val n = sbn.notification
            val media = BundleCompat.getParcelable(n.extras, Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
            n.contentIntent?.takeIf { media == token && it.isActivity && it.creatorPackage == pkg }
        }
    }.getOrNull()

    /** Re-sends every active notification (on connect, and when the island restarts). */
    fun snapshot() {
        val all = runCatching { activeNotifications?.toList() }.getOrNull().orEmpty()
        val ranking = runCatching { currentRanking }.getOrNull()
        runtime.notifications.onSnapshot(all) { key ->
            val r = Ranking()
            if (ranking?.getRanking(key, r) == true) r else null
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        val r = Ranking()
        runtime.notifications.onPosted(sbn, if (rankingMap?.getRanking(sbn.key, r) == true) r else null)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap?, reason: Int) {
        runtime.notifications.onRemoved(sbn)
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        runtime.notifications.interruptionFilter = interruptionFilter
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: IslandNotificationListener? = null
            private set
    }
}

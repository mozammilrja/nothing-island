package dev.island

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private var sessions: MediaSessionManager? = null
    private val callbacks = mutableMapOf<MediaController, MediaController.Callback>()

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        watch(list ?: emptyList())
    }

    override fun onListenerConnected() {
        val msm = getSystemService(MediaSessionManager::class.java)
        sessions = msm
        val me = ComponentName(this, NotifListener::class.java)
        msm.addOnActiveSessionsChangedListener(sessionsListener, me, main)
        watch(msm.getActiveSessions(me))
    }

    override fun onListenerDisconnected() {
        sessions?.removeOnActiveSessionsChangedListener(sessionsListener)
        callbacks.forEach { (c, cb) -> c.unregisterCallback(cb) }
        callbacks.clear()
        IslandHub.postMedia(null)
    }

    private fun watch(list: List<MediaController>) {
        callbacks.forEach { (c, cb) -> c.unregisterCallback(cb) }
        callbacks.clear()
        for (c in list) {
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publishMedia()
                override fun onMetadataChanged(metadata: MediaMetadata?) = publishMedia()
                override fun onSessionDestroyed() = publishMedia()
            }
            c.registerCallback(cb, main)
            callbacks[c] = cb
        }
        publishMedia()
    }

    private fun publishMedia() {
        val live = callbacks.keys.filter { it.metadata != null }
        val c = live.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: live.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
        if (c == null) {
            IslandHub.postMedia(null)
            return
        }
        val md = c.metadata!!
        val art: Bitmap? = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        IslandHub.postMedia(
            MediaInfo(
                controller = c,
                appName = label(c.packageName),
                title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "",
                artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: "",
                art = art,
                appIcon = runCatching { packageManager.getApplicationIcon(c.packageName) }.getOrNull(),
                playing = c.playbackState?.state == PlaybackState.STATE_PLAYING,
            )
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        val n = sbn.notification
        if (sbn.packageName == packageName) return
        if (sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        val r = Ranking()
        if (rankingMap.getRanking(sbn.key, r) &&
            (r.importance < NotificationManager.IMPORTANCE_DEFAULT || r.isSuspended)
        ) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        val icon = try {
            packageManager.getApplicationIcon(sbn.packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            n.smallIcon?.loadDrawable(this)
        }
        IslandHub.sink?.onNotification(
            NotifInfo(sbn.key, label(sbn.packageName), icon, title, text, n.contentIntent)
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        IslandHub.sink?.onNotificationRemoved(sbn.key)
    }

    private fun label(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        pkg
    }
}

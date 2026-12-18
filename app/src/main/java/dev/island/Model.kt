package dev.island

import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock

data class NotifInfo(
    val key: String,
    val appName: String,
    val icon: Drawable?,
    val title: String,
    val text: String,
    val intent: PendingIntent?,
)

data class MediaInfo(
    val controller: MediaController,
    val appName: String,
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val appIcon: Drawable?,
    val playing: Boolean,
    val accent: Int,
) {
    val durationMs: Long get() = controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L

    fun positionMs(): Long {
        val s = controller.playbackState ?: return 0L
        var p = s.position
        if (s.state == PlaybackState.STATE_PLAYING && s.lastPositionUpdateTime > 0) {
            p += ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong()
        }
        val d = durationMs
        return if (d > 0) p.coerceIn(0, d) else p.coerceAtLeast(0)
    }
}

data class ActionBtn(val label: String, val intent: PendingIntent?)

enum class LiveKind { CALL_INCOMING, CALL_ONGOING, TIMER, LIVE }

/** A long-running activity: a call, a timer/stopwatch, or a Live Update (navigation, delivery, download...). */
data class LiveInfo(
    val key: String,
    val pkg: String,
    val kind: LiveKind,
    val appName: String,
    val icon: Drawable?,
    val title: String,
    val text: String,
    /** elapsedRealtime at which a chronometer reads zero (count-up start, or count-down end). */
    val chronoZero: Long?,
    val countDown: Boolean,
    /** Fixed time to show when the chronometer is paused. */
    val frozenMs: Long?,
    val progress: Float?,
    val shortText: String?,
    val actions: List<ActionBtn>,
    val intent: PendingIntent?,
    val answer: PendingIntent?,
    val decline: PendingIntent?,
    val hangUp: PendingIntent?,
) {
    fun timeMs(): Long? {
        frozenMs?.let { return it }
        val z = chronoZero ?: return null
        val now = SystemClock.elapsedRealtime()
        return if (countDown) (z - now).coerceAtLeast(0) else (now - z).coerceAtLeast(0)
    }
}

fun formatTime(ms: Long, roundUp: Boolean = false): String {
    var s = ms / 1000
    if (roundUp && ms % 1000 > 0) s++
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** In-process hub between the notification listener and the overlay service. */
object IslandHub {
    var sink: Sink? = null
        set(value) {
            field = value
            value?.onStateChanged()
        }
    var media: MediaInfo? = null
        private set
    val lives = LinkedHashMap<String, LiveInfo>()

    interface Sink {
        fun onNotification(n: NotifInfo)
        fun onNotificationRemoved(key: String)
        fun onStateChanged()
    }

    fun postMedia(m: MediaInfo?) {
        media = m
        sink?.onStateChanged()
    }

    fun putLive(l: LiveInfo) {
        lives[l.key] = l
        sink?.onStateChanged()
    }

    fun removeLive(key: String) {
        if (lives.remove(key) != null) sink?.onStateChanged()
    }
}

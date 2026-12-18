package dev.island

import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.media.session.MediaController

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
)

/** Simple in-process hub between the notification listener and the overlay service. */
object IslandHub {
    var sink: Sink? = null
        set(value) {
            field = value
            value?.onMedia(media)
        }
    var media: MediaInfo? = null
        private set

    interface Sink {
        fun onNotification(n: NotifInfo)
        fun onNotificationRemoved(key: String)
        fun onMedia(m: MediaInfo?)
    }

    fun postMedia(m: MediaInfo?) {
        media = m
        sink?.onMedia(m)
    }
}

package dev.island

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class NotifListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var sessions: MediaSessionManager? = null
    private val callbacks = mutableMapOf<MediaController, MediaController.Callback>()
    private val artCache = object : LinkedHashMap<String, Bitmap?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap?>?) = size > 12
    }
    private val artLoading = mutableSetOf<String>()

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        watch(list ?: emptyList())
    }

    override fun onListenerConnected() {
        val msm = getSystemService(MediaSessionManager::class.java)
        sessions = msm
        val me = ComponentName(this, NotifListener::class.java)
        msm.addOnActiveSessionsChangedListener(sessionsListener, me, main)
        watch(msm.getActiveSessions(me))
        runCatching { activeNotifications }.getOrNull()?.forEach { handle(it, null, initial = true) }
    }

    override fun onListenerDisconnected() {
        sessions?.removeOnActiveSessionsChangedListener(sessionsListener)
        callbacks.forEach { (c, cb) -> c.unregisterCallback(cb) }
        callbacks.clear()
        IslandHub.lives.clear()
        IslandHub.postMedia(null)
    }

    // ---------------- media ----------------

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
        var art: Bitmap? = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (art == null) {
            val uri = listOf(
                MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
                MediaMetadata.METADATA_KEY_ART_URI,
                MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
            ).firstNotNullOfOrNull { md.getString(it)?.takeIf { s -> s.isNotBlank() } }
            if (uri != null) art = loadArt(uri)
        }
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
                accent = accentOf(art),
            )
        )
    }

    /** Returns a cached bitmap, or starts loading it and republishes when ready. */
    private fun loadArt(uri: String): Bitmap? {
        if (artCache.containsKey(uri)) return artCache[uri]
        if (!artLoading.add(uri)) return null
        io.execute {
            val bmp = runCatching {
                val u = Uri.parse(uri)
                val stream = if (u.scheme == "http" || u.scheme == "https") {
                    (URL(uri).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000; readTimeout = 5000
                    }.inputStream
                } else contentResolver.openInputStream(u)
                stream?.use { BitmapFactory.decodeStream(it) }?.let { scaleDown(it) }
            }.getOrNull()
            main.post {
                artLoading.remove(uri)
                artCache[uri] = bmp
                if (bmp != null) publishMedia()
            }
        }
        return null
    }

    private fun scaleDown(b: Bitmap): Bitmap {
        val max = 320
        if (b.width <= max && b.height <= max) return b
        val s = max.toFloat() / maxOf(b.width, b.height)
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }

    private fun accentOf(art: Bitmap?): Int {
        art ?: return Color.WHITE
        val small = runCatching { Bitmap.createScaledBitmap(art.copy(Bitmap.Config.ARGB_8888, false), 12, 12, true) }.getOrNull()
            ?: return Color.WHITE
        val hsv = FloatArray(3)
        var best = Color.WHITE
        var bestScore = 0f
        for (x in 0 until small.width) for (y in 0 until small.height) {
            Color.colorToHSV(small.getPixel(x, y), hsv)
            val score = hsv[1] * (0.3f + hsv[2])
            if (score > bestScore) { bestScore = score; best = small.getPixel(x, y) }
        }
        if (bestScore < 0.15f) return Color.WHITE
        Color.colorToHSV(best, hsv)
        hsv[1] = (hsv[1] * 1.1f).coerceAtMost(0.9f)
        hsv[2] = hsv[2].coerceAtLeast(0.9f)
        return Color.HSVToColor(hsv)
    }

    // ---------------- notifications ----------------

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        handle(sbn, rankingMap, initial = false)
    }

    private fun handle(sbn: StatusBarNotification, rankingMap: RankingMap?, initial: Boolean) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        val ex = n.extras
        if (ex.containsKey(Notification.EXTRA_MEDIA_SESSION)) return

        live(sbn)?.let { IslandHub.putLive(it); return }
        IslandHub.removeLive(sbn.key)

        if (initial) return
        if (sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (rankingMap != null) {
            val r = Ranking()
            if (rankingMap.getRanking(sbn.key, r) &&
                (r.importance < NotificationManager.IMPORTANCE_DEFAULT || r.isSuspended)
            ) return
        }
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        IslandHub.sink?.onNotification(
            NotifInfo(sbn.key, label(sbn.packageName), appIcon(sbn), title, text, n.contentIntent)
        )
    }

    /** Classifies a notification as a call, timer or Live Update, or returns null. */
    private fun live(sbn: StatusBarNotification): LiveInfo? {
        val n = sbn.notification
        val ex = n.extras
        val template = ex.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        val callType = ex.getInt("android.callType", 0)
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val actions = n.actions.orEmpty().map { ActionBtn(it.title?.toString().orEmpty(), it.actionIntent) }

        val isCall = callType != 0 || template.endsWith("CallStyle") || n.category == Notification.CATEGORY_CALL
        if (isCall) {
            val incoming = callType == 1 || callType == 3 || (callType == 0 && n.fullScreenIntent != null && !sbn.isOngoing)
            if (!incoming && !sbn.isOngoing && callType == 0) return null
            fun byWord(vararg words: String) = n.actions.orEmpty().firstOrNull { a ->
                val t = a.title?.toString()?.lowercase().orEmpty(); words.any { t.contains(it) }
            }?.actionIntent
            val person = ex.getParcelable("android.callPerson", android.app.Person::class.java)
            val zero = if (!incoming && n.`when` > 0) {
                SystemClock.elapsedRealtime() - (System.currentTimeMillis() - n.`when`)
            } else null
            return LiveInfo(
                key = sbn.key, pkg = sbn.packageName,
                kind = if (incoming) LiveKind.CALL_INCOMING else LiveKind.CALL_ONGOING,
                appName = label(sbn.packageName), icon = largeIcon(n) ?: appIcon(sbn),
                title = person?.name?.toString() ?: title, text = text,
                chronoZero = zero, countDown = false, frozenMs = null, progress = null, shortText = null,
                actions = emptyList(), intent = n.contentIntent ?: n.fullScreenIntent,
                answer = ex.getParcelable("android.answerIntent", PendingIntent::class.java) ?: byWord("answer", "accept"),
                decline = ex.getParcelable("android.declineIntent", PendingIntent::class.java) ?: byWord("decline", "reject"),
                hangUp = ex.getParcelable("android.hangUpIntent", PendingIntent::class.java) ?: byWord("hang up", "end"),
            )
        }

        val promoted = n.flags and FLAG_PROMOTED_ONGOING != 0 ||
            ex.getBoolean("android.requestPromotedOngoing", false)
        val metrics = ex.getParcelableArrayList("android.metrics", Bundle::class.java)
        val progressMax = ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val navigation = n.category == Notification.CATEGORY_NAVIGATION
        val chrono = ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        if (!sbn.isOngoing || !(promoted || navigation || !metrics.isNullOrEmpty() || (chrono && n.category in TIMER_CATEGORIES))) {
            return null
        }

        var label = title
        var zero: Long? = null
        var countDown = false
        var frozen: Long? = null
        var isTimer = false
        metrics?.firstOrNull()?.let { m ->
            label = m.getString("label")?.takeIf { it.isNotBlank() } ?: label
            val v = m.getBundle("value")
            if (v != null && v.getInt("_type", -1) == 1) {
                isTimer = true
                countDown = v.getBoolean("countDown", false)
                if (v.containsKey("zeroElapsedRealtime")) zero = v.getLong("zeroElapsedRealtime")
                else frozen = PAUSED_KEYS.firstNotNullOfOrNull { k -> v.get(k) as? Long }
            }
        }
        if (!isTimer && chrono) {
            isTimer = true
            countDown = ex.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)
            zero = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - n.`when`)
        }
        val progress = if (progressMax > 0) ex.getInt(Notification.EXTRA_PROGRESS, 0).toFloat() / progressMax else null
        return LiveInfo(
            key = sbn.key, pkg = sbn.packageName,
            kind = if (isTimer) LiveKind.TIMER else LiveKind.LIVE,
            appName = label(sbn.packageName), icon = appIcon(sbn),
            title = label.ifBlank { label(sbn.packageName) }, text = text,
            chronoZero = zero, countDown = countDown, frozenMs = frozen, progress = progress,
            shortText = ex.getCharSequence("android.shortCriticalText")?.toString()?.takeIf { it.isNotBlank() },
            actions = actions.take(3), intent = n.contentIntent,
            answer = null, decline = null, hangUp = null,
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        IslandHub.removeLive(sbn.key)
        IslandHub.sink?.onNotificationRemoved(sbn.key)
    }

    private fun largeIcon(n: Notification) = runCatching { n.getLargeIcon()?.loadDrawable(this) }.getOrNull()

    private fun appIcon(sbn: StatusBarNotification) =
        runCatching { packageManager.getApplicationIcon(sbn.packageName) }.getOrNull()
            ?: sbn.notification.smallIcon?.loadDrawable(this)

    private fun label(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val FLAG_PROMOTED_ONGOING = 0x00040000
        private val TIMER_CATEGORIES = setOf(Notification.CATEGORY_ALARM, Notification.CATEGORY_STOPWATCH, Notification.CATEGORY_PROGRESS)
        private val PAUSED_KEYS = listOf("pausedElapsed", "pausedDuration", "elapsed", "duration", "remaining", "value")
    }
}

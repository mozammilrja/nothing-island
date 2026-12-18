package dev.island.integrations

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.SettingsRepository
import dev.island.model.ActivityType
import dev.island.model.IslandActivity
import dev.island.model.IslandSettings
import dev.island.model.MediaPayload
import dev.island.model.PriorityClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Publishes the active media session (Spotify, YouTube Music, VLC... anything with a MediaSession).
 * Needs notification access, which is what lets apps read other apps' media sessions.
 */
@Singleton
class MediaProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val images: ImageStore,
    private val settingsRepo: SettingsRepository,
) : ActivityProvider {
    override val id = "media"

    /** Set by the app once the notification listener is connected. */
    var listenerComponent: ComponentName? = null

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val apps = AppInfo(context, images)
    private var sink: ActivitySink? = null
    private var msm: MediaSessionManager? = null
    private val callbacks = HashMap<MediaController, MediaController.Callback>()
    private var lastPlayingAt = 0L
    private var settings = IslandSettings()
    private var scope: CoroutineScope? = null
    private val artLoading = HashSet<String>()
    private val accents = HashMap<String, Long>()
    private val republish = Runnable { publish() }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { watch(it ?: emptyList()) }

    override fun start(sink: ActivitySink) {
        this.sink = sink
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch { settingsRepo.settings.collectLatest { settings = it; publish() } }
        }
        connect()
    }

    /** Call again after notification access is granted. */
    fun connect() {
        val comp = listenerComponent ?: return
        val m = context.getSystemService(MediaSessionManager::class.java)
        runCatching {
            m.removeOnActiveSessionsChangedListener(sessionsListener)
            m.addOnActiveSessionsChangedListener(sessionsListener, comp, main)
            msm = m
            watch(m.getActiveSessions(comp))
        }
    }

    override fun stop() {
        msm?.removeOnActiveSessionsChangedListener(sessionsListener)
        callbacks.forEach { (c, cb) -> c.unregisterCallback(cb) }
        callbacks.clear()
        main.removeCallbacks(republish)
        scope?.cancel()
        sink?.setPersistent(id, emptyList())
        sink = null
    }

    private fun watch(list: List<MediaController>) {
        callbacks.forEach { (c, cb) -> c.unregisterCallback(cb) }
        callbacks.clear()
        for (c in list) {
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
                override fun onSessionDestroyed() = publish()
            }
            c.registerCallback(cb, main)
            callbacks[c] = cb
        }
        publish()
    }

    /** True while a media app has a playing or paused session, even after the island stopped showing it. */
    val hasSession: Boolean get() = active() != null

    /** The resting island can reopen a player even if it publishes no session activity. */
    val sessionPackage: String? get() = active()?.packageName

    /** A tap can arrive just after another player took over. Only use the displayed player's session. */
    fun sessionIntent(packageName: String? = null): PendingIntent? = runCatching {
        active(packageName)?.sessionActivity
    }.getOrNull()

    private fun active(packageName: String? = null): MediaController? {
        val live = callbacks.keys.filter { (packageName == null || it.packageName == packageName) && it.metadata != null }
        return live.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: live.firstOrNull { it.playbackState?.state in PAUSED_STATES }
    }

    private fun publish() {
        val s = sink ?: return
        val c = active()
        if (!settings.musicEnabled || c == null) { s.setPersistent(id, emptyList()); return }
        val st = c.playbackState
        val playing = st?.state == PlaybackState.STATE_PLAYING
        val now = SystemClock.elapsedRealtime()
        if (playing) lastPlayingAt = now
        main.removeCallbacks(republish)
        if (!playing) {
            val left = settings.keepPausedSeconds * 1000L - (now - lastPlayingAt)
            if (lastPlayingAt == 0L || left <= 0) { s.setPersistent(id, emptyList()); return }
            main.postDelayed(republish, left + 50)
        }
        val md = c.metadata!!
        val pkg = c.packageName
        val artKey = "media-art:${pkg}:${md.getString(MediaMetadata.METADATA_KEY_TITLE).hashCode()}"
        if (settings.showAlbumArt && images.image(artKey) == null) loadArt(md, artKey)
        val actions = st?.actions ?: 0L
        val activity = IslandActivity(
            id = "$id:$pkg",
            type = ActivityType.MEDIA,
            priority = PriorityClass.MUSIC,
            persistent = true,
            title = md.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            subtitle = (md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty(),
            appName = apps.label(pkg),
            packageName = pkg,
            iconKey = apps.iconKey(pkg),
            imageKey = artKey,
            accent = accents[artKey] ?: IslandActivity.WHITE,
            media = MediaPayload(
                playing = playing,
                positionMs = st?.position ?: 0,
                positionAtElapsed = st?.lastPositionUpdateTime?.takeIf { it > 0 } ?: now,
                speed = st?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
                durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
                canSeek = actions and PlaybackState.ACTION_SEEK_TO != 0L,
                canSkipPrev = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
                canSkipNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            ),
            origin = IslandActivity.Origin.NATIVE,
        )
        s.setPersistent(id, listOf(activity))
    }

    private fun loadArt(md: MediaMetadata, key: String) {
        val bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (bmp != null) { store(key, bmp); return }
        val uri = listOf(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
            .firstNotNullOfOrNull { md.getString(it)?.takeIf { s -> s.isNotBlank() } } ?: return
        if (!artLoading.add(key)) return
        io.execute {
            val loaded = runCatching {
                val u = Uri.parse(uri)
                // Only the art URL the player itself published, over HTTPS; nothing else is sent anywhere.
                val stream = if (u.scheme == "https") {
                    (URL(uri).openConnection() as HttpURLConnection).apply { connectTimeout = 5000; readTimeout = 5000 }.inputStream
                } else context.contentResolver.openInputStream(u)
                stream?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
            main.post {
                artLoading.remove(key)
                if (loaded != null) { store(key, loaded); publish() }
            }
        }
    }

    private fun store(key: String, b: Bitmap) {
        val max = 320
        val scaled = if (b.width > max || b.height > max) {
            val f = max.toFloat() / maxOf(b.width, b.height)
            Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true)
        } else b
        images.putImage(key, scaled)
        accents[key] = accentOf(scaled)
    }

    /** Picks the most vivid colour of the artwork, or white for grey artwork. */
    private fun accentOf(art: Bitmap): Long {
        val small = runCatching { Bitmap.createScaledBitmap(art.copy(Bitmap.Config.ARGB_8888, false), 12, 12, true) }.getOrNull()
            ?: return IslandActivity.WHITE
        val hsv = FloatArray(3)
        var best = Color.WHITE
        var bestScore = 0f
        for (x in 0 until small.width) for (y in 0 until small.height) {
            val px = small.getPixel(x, y)
            Color.colorToHSV(px, hsv)
            val score = hsv[1] * (0.3f + hsv[2])
            if (score > bestScore) { bestScore = score; best = px }
        }
        if (bestScore < 0.15f) return IslandActivity.WHITE
        Color.colorToHSV(best, hsv)
        hsv[1] = (hsv[1] * 1.1f).coerceAtMost(0.9f)
        hsv[2] = hsv[2].coerceAtLeast(0.9f)
        return Color.HSVToColor(hsv).toLong() and 0xFFFFFFFFL
    }

    override fun onAction(activityId: String, actionId: String, input: String?): ActionResult {
        val c = active() ?: return ActionResult.NotHandled
        val t = c.transportControls
        when {
            actionId == "media:prev" -> t.skipToPrevious()
            actionId == "media:next" -> t.skipToNext()
            actionId == "media:play" -> if (c.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
            actionId.startsWith("seek:") -> {
                val f = actionId.removePrefix("seek:").toFloatOrNull() ?: return ActionResult.NotHandled
                val d = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
                if (d > 0) t.seekTo((d * f).toLong())
            }
            else -> return ActionResult.NotHandled
        }
        return ActionResult.Done
    }

    override fun openIntent(activityId: String): PendingIntent? = sessionIntent(activityId.removePrefix("$id:"))

    companion object {
        private val PAUSED_STATES = setOf(PlaybackState.STATE_PAUSED, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING)
    }
}

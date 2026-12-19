package dev.island.integrations

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Publishes each media session so the browser and music player can be controlled independently.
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
    private val sessions = MediaSessions()
    private var watched = emptyList<Watched>()
    /** Some browsers put their tab launch intent only on the corresponding media notification. */
    var notificationIntent: ((String, MediaSession.Token) -> PendingIntent?)? = null
    private var settings = IslandSettings()
    private var scope: CoroutineScope? = null
    private val artLoading = HashSet<String>()
    private val accents = HashMap<String, Long>()
    private val musicPackages = ConcurrentHashMap<String, Boolean>()
    private val republish = Runnable { publish() }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { watch(it ?: emptyList()) }
    // Keep the API 33 listener out of the provider's fields on Android 12.
    private var keyListener: Any? = null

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
            if (Build.VERSION.SDK_INT >= 33 && keyListener == null) {
                val listener = MediaSessionManager.OnMediaKeyEventSessionChangedListener { _, _ -> publish() }
                m.addOnMediaKeyEventSessionChangedListener(context.mainExecutor, listener)
                keyListener = listener
            }
        }
    }

    override fun stop() {
        runCatching { msm?.removeOnActiveSessionsChangedListener(sessionsListener) }
        if (Build.VERSION.SDK_INT >= 33) {
            (keyListener as? MediaSessionManager.OnMediaKeyEventSessionChangedListener)?.let {
                runCatching { msm?.removeOnMediaKeyEventSessionChangedListener(it) }
            }
            keyListener = null
        }
        msm = null
        watched.forEach { it.unregister() }
        watched = emptyList()
        sessions.setVisiblePackages(emptySet())
        sessions.refresh(emptyList(), SystemClock.elapsedRealtime())
        main.removeCallbacks(republish)
        scope?.cancel()
        sink?.setPersistent(id, emptyList())
        sink = null
    }

    private inner class Watched(val controller: MediaController) : MediaController.Callback() {
        fun unregister() = controller.unregisterCallback(this)
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() {
            unregister()
            watched = watched - this
            publish()
        }
    }

    private fun watch(list: List<MediaController>) {
        val old = watched.associateBy { it.controller.sessionToken }
        val next = list.distinctBy { it.sessionToken }.map { c ->
            old[c.sessionToken] ?: Watched(c).also { c.registerCallback(it, main) }
        }
        watched.filterNot { it in next }.forEach { it.unregister() }
        watched = next
        publish()
    }

    /** Hide players visible on screen (foreground or PiP), ignoring launcher/system/test-only windows. */
    fun setVisiblePackages(pkgs: Set<String>) {
        val visible = pkgs.filterTo(mutableSetOf()) { context.packageManager.getLaunchIntentForPackage(it) != null }
        if (sessions.setVisiblePackages(visible)) publish()
    }

    /** True while a media app has a playing or paused session, even after the island stopped showing it. */
    val hasSession: Boolean get() = sessions.find() != null

    /** The resting island can reopen a player even if it publishes no session activity. */
    val sessionPackage: String? get() = sessions.find()?.controller?.packageName

    fun sessionIntent(): PendingIntent? = openIntent("$id:")

    override fun openIntent(activityId: String): PendingIntent? {
        val c = sessions.find(activityId)?.controller ?: return null
        return runCatching { c.sessionActivity }.getOrNull()?.takeIf { it.isActivity }
            ?: notificationIntent?.invoke(c.packageName, c.sessionToken)
    }

    private val _activeKey = MutableStateFlow<String?>(null)
    /** Changes whenever the top live session changes, even after it expires from the island pill. */
    val activeKey: StateFlow<String?> = _activeKey.asStateFlow()

    /** True only for dedicated audio/music apps so browsers and video players never take over the music widget. */
    fun isMusicPackage(pkg: String?): Boolean {
        if (pkg.isNullOrBlank() || pkg in VIDEO_PACKAGES) return false
        return musicPackages.getOrPut(pkg) {
            val pm = context.packageManager
            val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@getOrPut false
            if (info.category == ApplicationInfo.CATEGORY_AUDIO) return@getOrPut true
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC).setPackage(pkg)
            pm.queryIntentActivities(intent, 0).isNotEmpty()
        }
    }

    /** The highest-ranked live music session for the widget, even after expiring from the island pill. */
    fun activeActivity(): IslandActivity? =
        sessions.widgetPlayer(::isMusicPackage)?.let { activity(it, SystemClock.elapsedRealtime()) }

    private fun publish() {
        val s = sink ?: return
        val now = SystemClock.elapsedRealtime()
        val owner = if (Build.VERSION.SDK_INT >= 33) runCatching { msm?.mediaKeyEventSession }.getOrNull() else null
        sessions.refresh(watched.map { it.controller }, now, owner)
        main.removeCallbacks(republish)
        val topActivity = sessions.widgetPlayer(::isMusicPackage)?.let { activity(it, now) }
        _activeKey.value = topActivity?.let { a ->
            "${a.id}:${a.media?.playing}:${a.title}:${a.subtitle}:${images.image(a.imageKey.orEmpty()) != null}"
        }
        if (!settings.musicEnabled) { s.setPersistent(id, emptyList()); return }
        val keep = settings.keepPausedSeconds * 1000L
        val visible = sessions.visible(now, keep)
        // The companion in MX may already be past its normal expiry. Do not reschedule it in a loop.
        visible.mapNotNull { it.pausedAt }.map { it + keep }.filter { it > now }.minOrNull()?.let {
            main.postDelayed(republish, it - now)
        }
        s.setPersistent(id, visible.map { activity(it, now) })
    }

    private fun activity(player: MediaSessions.Player, now: Long): IslandActivity {
        val st = player.state
        val md = player.metadata
        val pkg = player.controller.packageName
        val app = apps.label(pkg)
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.takeIf { it.isNotBlank() }
            ?: "Playback controls"
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty()
        val artKey = "media-art:${player.id}:${title.hashCode()}:${artist.hashCode()}"
        if (settings.showAlbumArt && md != null && images.image(artKey) == null) loadArt(md, artKey)
        val actions = st?.actions ?: 0L
        return IslandActivity(
            id = player.id,
            type = ActivityType.MEDIA,
            priority = PriorityClass.MUSIC,
            persistent = true,
            title = title,
            subtitle = artist,
            appName = app,
            packageName = pkg,
            iconKey = apps.iconKey(pkg),
            imageKey = artKey,
            accent = accents[artKey] ?: IslandActivity.WHITE,
            media = MediaPayload(
                playing = player.playing,
                playbackKnown = st != null,
                positionMs = st?.position?.coerceAtLeast(0L) ?: 0,
                positionAtElapsed = st?.lastPositionUpdateTime?.takeIf { it > 0 } ?: now,
                speed = st?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
                durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0,
                canSeek = actions and PlaybackState.ACTION_SEEK_TO != 0L,
                canSkipPrev = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
                canSkipNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            ),
            origin = IslandActivity.Origin.NATIVE,
        )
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
        val player = sessions.find(activityId) ?: return ActionResult.NotHandled
        val c = player.controller
        if (player.state == null) {
            val key = when (actionId) {
                "media:play" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                "media:prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                "media:next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                else -> return ActionResult.NotHandled
            }
            // Send both halves to this controller even if audio focus changes in between.
            val accepted = runCatching {
                val sent = c.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
                c.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_UP, key))
                sent
            }.getOrDefault(false)
            return if (accepted) ActionResult.Done else ActionResult.NotHandled
        }
        val t = c.transportControls
        when {
            actionId == "media:prev" -> t.skipToPrevious()
            actionId == "media:next" -> t.skipToNext()
            actionId == "media:play" -> if (c.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
            actionId.startsWith("seek:") -> {
                val f = actionId.removePrefix("seek:").toFloatOrNull()?.takeIf { it in 0f..1f } ?: return ActionResult.NotHandled
                val d = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
                if (d > 0) t.seekTo((d * f).toLong())
            }
            else -> return ActionResult.NotHandled
        }
        return ActionResult.Done
    }

    companion object {
        val VIDEO_PACKAGES = setOf("com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro")
    }
}

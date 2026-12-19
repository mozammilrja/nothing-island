package dev.island.integrations

import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState

/** Session tokens survive Android reordering its controllers. A package alone need not identify a player. */
internal class MediaSessions {
    data class Player(
        val id: String,
        val controller: MediaController,
        val state: PlaybackState?,
        val metadata: MediaMetadata?,
        val pausedAt: Long?,
    ) {
        val playing get() = state?.state == PlaybackState.STATE_PLAYING
    }

    // A widget can outlive the process that created its controls.
    private var sequence = System.nanoTime()
    private val ids = mutableMapOf<MediaSession.Token, String>()
    @Volatile private var ordered = emptyList<Player>()
    @Volatile private var visiblePkgs: Set<String> = emptySet()
    private val isForegroundVideo get() = visiblePkgs.any { it in MediaProvider.VIDEO_PACKAGES }

    /** Like iPhone Dynamic Island, hide players currently visible on screen (foreground or PiP). */
    fun setVisiblePackages(pkgs: Set<String>): Boolean {
        if (pkgs == visiblePkgs) return false
        visiblePkgs = pkgs
        return true
    }

    /** An untargeted command may use the primary player. Stale targeted commands must never switch players. */
    fun find(id: String = "media:"): Player? = ordered.firstOrNull {
        it.controller.packageName !in visiblePkgs && (id == "media:" || it.id == id)
    }

    /** Highest-ranked music/audio player for the home widget, ignoring video players and browsers. */
    fun widgetPlayer(isMusic: (String) -> Boolean): Player? = ordered.firstOrNull {
        isMusic(it.controller.packageName)
    }

    fun refresh(controllers: List<MediaController>, now: Long, mediaKeyOwner: MediaSession.Token? = null) {
        val byToken = controllers.distinctBy { it.sessionToken }
        ids.keys.retainAll(byToken.map { it.sessionToken }.toSet())
        val previous = ordered.associateBy { it.id }
        ordered = byToken.mapNotNull { c ->
            // Video players like MX Player have their own on-screen/PiP controls and should not appear on the island.
            if (c.packageName in MediaProvider.VIDEO_PACKAGES) return@mapNotNull null
            val state = c.playbackState?.takeUnless { it.state == PlaybackState.STATE_NONE }
            val id = ids.getOrPut(c.sessionToken) { "media:${c.packageName}:${++sequence}" }
            val old = previous[id]
            val pausedAt = when (state?.state) {
                // MX Player's foreground video session accepts media buttons but supplies no state.
                // Only accept such a controller once Android routes media keys to it.
                null -> when {
                    c.sessionToken == mediaKeyOwner -> null
                    old != null -> old.pausedAt ?: now
                    else -> return@mapNotNull null
                }
                PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING -> null
                PlaybackState.STATE_PAUSED -> old?.pausedAt ?: if (old != null) now else
                    state.lastPositionUpdateTime.takeIf { it in 1..now } ?: now
                else -> return@mapNotNull null
            }
            Player(id, c, state, c.metadata, pausedAt)
        }.sortedWith(compareBy<Player> { !it.playing }.thenByDescending { it.pausedAt ?: Long.MAX_VALUE })
    }

    /** Hide players visible on screen; inside MX, also keep the most recent music controls within reach. */
    fun visible(now: Long, keepPausedMs: Long): List<Player> {
        val players = ordered.filterNot { it.controller.packageName in visiblePkgs }
        val visible = players.filter { it.pausedAt == null || now - it.pausedAt < keepPausedMs }
        return if (isForegroundVideo && keepPausedMs > 0 && visible.isEmpty()) players.take(1) else visible
    }
}

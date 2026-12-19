package dev.island.integrations

import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.media.session.PlaybackState.STATE_BUFFERING
import android.media.session.PlaybackState.STATE_PAUSED
import android.media.session.PlaybackState.STATE_PLAYING
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class MediaSessionsTest {
    private val sessions = MediaSessions()

    private fun controller(pkg: String, state: Int, token: MediaSession.Token = mockk(), updated: Long = 10L): MediaController {
        val playback = mockk<PlaybackState>()
        every { playback.state } returns state
        every { playback.lastPositionUpdateTime } returns updated
        return mockk {
            every { packageName } returns pkg
            every { sessionToken } returns token
            every { playbackState } returns playback
            every { metadata } returns null
        }
    }

    @Test fun `the tapped browser survives a music app taking over and new controller objects`() {
        val web = controller("com.android.chrome", STATE_PLAYING)
        val app = controller("com.metrolist.music", STATE_PAUSED)
        sessions.refresh(listOf(app, web), 20)
        val webId = sessions.find()!!.id
        val musicId = sessions.visible(20, 60).last().id
        val music = controller(app.packageName, STATE_PLAYING, app.sessionToken)
        val browser = controller(web.packageName, STATE_PAUSED, web.sessionToken)
        sessions.refresh(listOf(music, browser), 30)
        assertSame(music, sessions.find()!!.controller)
        assertSame(browser, sessions.find(webId)!!.controller)
        assertSame(music, sessions.find(musicId)!!.controller)
        assertEquals(listOf(musicId, webId), sessions.visible(30, 60).map { it.id })
    }

    @Test fun `different tokens in one browser have separate targets even without metadata`() {
        val a = controller("browser", STATE_PLAYING)
        val b = controller("browser", STATE_PLAYING)
        sessions.refresh(listOf(a, b, a), 100)
        val ids = sessions.visible(100, 60).map { it.id }
        assertEquals(2, ids.size)
        assertNotEquals(ids[0], ids[1])
        sessions.refresh(listOf(b, a), 120)
        assertSame(b, sessions.find()!!.controller)
        assertSame(a, sessions.find(ids.first())!!.controller)
        sessions.refresh(listOf(b), 130)
        assertNull(sessions.find(ids.first()))
        assertNull(sessions.find("media:browser"))
    }

    @Test fun `paused sessions expire independently and stale taps do not resume the other player`() {
        val web = controller("browser", STATE_PLAYING)
        val music = controller("music", STATE_PAUSED, updated = 90)
        sessions.refresh(listOf(music, web), 100)
        val id = sessions.visible(100, 30).last().id
        sessions.refresh(listOf(music, web), 120)
        assertEquals(listOf("browser"), sessions.visible(120, 30).map { it.controller.packageName })
        assertSame(music, sessions.find(id)!!.controller)
        val paused = controller("browser", STATE_PAUSED, web.sessionToken)
        sessions.refresh(listOf(music, paused), 130)
        assertEquals(listOf(paused), sessions.visible(159, 30).map { it.controller })
        assertEquals(emptyList<MediaSessions.Player>(), sessions.visible(160, 30))
        sessions.refresh(listOf(web), 170)
        assertNull(sessions.find(id))
    }

    @Test fun `buffering browser stays available when paused player retention is zero`() {
        val web = controller("browser", STATE_BUFFERING)
        sessions.refresh(listOf(controller("music", STATE_PAUSED), web), 100)
        assertSame(web, sessions.visible(100, 0).single().controller)
    }

    @Test fun `only an established media key owner can expose a button-only session`() {
        val player = controller("com.example.player", PlaybackState.STATE_NONE)
        every { player.playbackState } returns null
        val music = controller("music", STATE_PLAYING)
        sessions.refresh(listOf(player, music), 100, music.sessionToken)
        assertSame(music, sessions.visible(100, 30).single().controller)
        sessions.refresh(listOf(player, music), 110, player.sessionToken)
        val extra = sessions.visible(110, 30).last()
        assertSame(player, extra.controller)
        assertNull(extra.state)
        sessions.refresh(listOf(music, player), 120, music.sessionToken)
        assertSame(player, sessions.find(extra.id)!!.controller)
        assertSame(music, sessions.visible(150, 30).single().controller)
    }

    @Test fun `MX Player never shows on the island while music stays available inside MX`() {
        val video = controller("com.mxtech.videoplayer.ad", STATE_PLAYING)
        val music = controller("com.metrolist.music", STATE_PAUSED, updated = 90)
        val older = controller("other", STATE_PAUSED, updated = 50)
        sessions.refresh(listOf(video, older, music), 100, video.sessionToken)
        assertSame(music, sessions.find()!!.controller)
        sessions.setVisiblePackages(setOf(video.packageName))
        assertSame(music, sessions.visible(100, 30).single().controller)
        assertSame(music, sessions.visible(500, 30).single().controller)
        assertEquals(emptyList<MediaSessions.Player>(), sessions.visible(500, 0))
        sessions.setVisiblePackages(emptySet())
        assertSame(music, sessions.find()!!.controller)
        assertEquals(emptyList<MediaSessions.Player>(), sessions.visible(500, 30))
    }

    @Test fun `foreground and PiP players hide on the island and return when backgrounded`() {
        val music = controller("com.metrolist.music", STATE_PLAYING)
        sessions.setVisiblePackages(setOf(music.packageName))
        sessions.refresh(listOf(music), 100)
        assertNull(sessions.find())
        assertEquals(emptyList<MediaSessions.Player>(), sessions.visible(100, 30))
        assertSame(music, sessions.widgetPlayer { it == music.packageName }?.controller)
        sessions.setVisiblePackages(emptySet())
        assertSame(music, sessions.visible(101, 30).single().controller)

        val web = controller("com.android.chrome", STATE_PLAYING)
        sessions.setVisiblePackages(setOf(web.packageName))
        sessions.refresh(listOf(music, web), 102)
        assertSame(music, sessions.visible(102, 30).single().controller)
    }

    @Test fun `widgetPlayer returns only music apps and ignores browsers or video players`() {
        val web = controller("com.android.chrome", STATE_PLAYING)
        val music = controller("com.metrolist.music", STATE_PAUSED, updated = 90)
        sessions.refresh(listOf(web, music), 100)
        assertSame(music, sessions.widgetPlayer { it == "com.metrolist.music" }?.controller)
        sessions.refresh(listOf(web), 110)
        assertNull(sessions.widgetPlayer { it == "com.metrolist.music" })
    }
}

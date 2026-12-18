package dev.island

import android.app.PendingIntent
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class MusicLaunchTest {
    private val player = "com.example.player"

    @Test fun `missing session activity opens the displayed player package`() {
        assertEquals(HostEffect.LaunchApp(player), openPlayer(player, null))
    }

    @Test fun `broadcast or service session intent is not sent to open a player`() {
        val intent = mockk<PendingIntent> { every { isActivity } returns false }
        assertEquals(HostEffect.LaunchApp(player), openPlayer(player, intent))
    }

    @Test fun `session activity keeps the displayed package for cancellation fallback`() {
        val intent = mockk<PendingIntent> { every { isActivity } returns true }
        val launch = openPlayer(player, intent) as HostEffect.Launch
        assertSame(intent, launch.intent)
        assertEquals(player, launch.fallbackPackage)
    }
}

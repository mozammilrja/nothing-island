package dev.island.engine

import dev.island.model.ActivityAction
import dev.island.model.ActivityType
import dev.island.model.HideReason
import dev.island.model.IslandActivity
import dev.island.model.IslandMode
import dev.island.model.PriorityClass
import dev.island.model.PriorityOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrchestratorTest {

    private fun TestScope.engine() = Orchestrator(backgroundScope, maxQueue = 4)

    private fun live(id: String, type: ActivityType, p: PriorityClass, actions: List<ActivityAction> = emptyList()) =
        IslandActivity(id = id, type = type, priority = p, persistent = true, title = id, actions = actions)

    private fun transient(id: String, type: ActivityType = ActivityType.NOTIFICATION, p: PriorityClass = PriorityClass.NOTIFICATION, timeout: Long = 4_000) =
        IslandActivity(id = id, type = type, priority = p, persistent = false, title = id, timeoutMs = timeout)

    @Test fun `idle when nothing is happening`() = runTest {
        val o = engine()
        o.setPersistent("x", emptyList())
        assertEquals(IslandMode.IDLE, o.state.value.mode)
    }

    @Test fun `idle hidden when user turned idle pill off`() = runTest {
        val o = engine()
        o.setSettings(EngineSettings(idleVisible = false))
        assertEquals(IslandMode.HIDDEN, o.state.value.mode)
    }

    @Test fun `single activity is compact`() = runTest {
        val o = engine()
        o.setPersistent("media", listOf(live("song", ActivityType.MEDIA, PriorityClass.MUSIC)))
        assertEquals(IslandMode.COMPACT, o.state.value.mode)
        assertEquals("song", o.state.value.primary?.id)
    }

    @Test fun `two activities are dual with higher priority first`() = runTest {
        val o = engine()
        o.setPersistent("media", listOf(live("song", ActivityType.MEDIA, PriorityClass.MUSIC)))
        o.setPersistent("timer", listOf(live("t1", ActivityType.TIMER, PriorityClass.TIMER_COMPLETION)))
        val s = o.state.value
        assertEquals(IslandMode.DUAL, s.mode)
        assertEquals("t1", s.primary?.id)
        assertEquals("song", s.secondary?.id)
    }

    @Test fun `three activities are multiple and stack can be opened`() = runTest {
        val o = engine()
        o.setPersistent("a", listOf(
            live("nav", ActivityType.NAVIGATION, PriorityClass.NAVIGATION),
            live("song", ActivityType.MEDIA, PriorityClass.MUSIC),
            live("dl", ActivityType.LIVE, PriorityClass.BACKGROUND),
        ))
        assertEquals(IslandMode.MULTIPLE, o.state.value.mode)
        assertEquals(3, o.state.value.stack.size)
        o.intent(UserIntent.ShowStack)
        assertTrue(o.state.value.showingStack)
        assertEquals(IslandMode.EXPANDED, o.state.value.mode)
    }

    @Test fun `custom priority order changes primary`() = runTest {
        val o = engine()
        o.setPersistent("media", listOf(live("song", ActivityType.MEDIA, PriorityClass.MUSIC)))
        o.setPersistent("timer", listOf(live("t1", ActivityType.TIMER, PriorityClass.TIMER_COMPLETION)))
        val order = listOf(PriorityClass.MUSIC) + PriorityClass.entries.filter { it != PriorityClass.MUSIC }
        o.setSettings(EngineSettings(priorityOrder = PriorityOrder(order)))
        assertEquals("song", o.state.value.primary?.id)
    }

    @Test fun `transient shows then times out and restores persistent`() = runTest {
        val o = engine()
        o.setPersistent("media", listOf(live("song", ActivityType.MEDIA, PriorityClass.MUSIC)))
        o.post(transient("msg", timeout = 3_000))
        assertEquals(IslandMode.NOTIFICATION, o.state.value.mode)
        advanceTimeBy(3_001); runCurrent()
        assertEquals(IslandMode.COMPACT, o.state.value.mode)
        assertEquals("song", o.state.value.primary?.id)
    }

    @Test fun `earbuds expand over music and update battery in place before returning to music`() = runTest {
        val o = engine()
        val song = live("media:player", ActivityType.MEDIA, PriorityClass.MUSIC)
        o.setPersistent("media", listOf(song))
        val card = transient("bt:conn", ActivityType.BLUETOOTH, PriorityClass.BACKGROUND).copy(popup = true)
        o.post(card)
        assertTrue(o.state.value.expanded)
        assertEquals(card, o.state.value.primary)
        o.post(card.copy(progress = 0.8f))
        assertEquals(0, o.state.value.queued)
        assertEquals(0.8f, o.state.value.primary?.progress)
        advanceTimeBy(4_001); runCurrent()
        assertEquals(song, o.state.value.primary)
        assertFalse(o.state.value.expanded)
    }

    @Test fun `queued transients show one after another`() = runTest {
        val o = engine()
        o.post(transient("a", timeout = 1_000))
        o.post(transient("b", timeout = 1_000))
        assertEquals("a", o.state.value.primary?.id)
        assertEquals(1, o.state.value.queued)
        advanceTimeBy(1_001); runCurrent()
        assertEquals("b", o.state.value.primary?.id)
        advanceTimeBy(1_001); runCurrent()
        assertEquals(IslandMode.IDLE, o.state.value.mode)
    }

    @Test fun `higher priority transient interrupts and the interrupted one comes back`() = runTest {
        val o = engine()
        o.post(transient("msg", timeout = 5_000))
        o.post(transient("plug", ActivityType.CHARGING, PriorityClass.CHARGING, timeout = 1_000))
        assertEquals("plug", o.state.value.primary?.id)
        assertEquals(IslandMode.CHARGING, o.state.value.mode)
        advanceTimeBy(1_001); runCurrent()
        assertEquals("msg", o.state.value.primary?.id)
    }

    @Test fun `same id updates in place without duplicating`() = runTest {
        val o = engine()
        o.post(transient("a"))
        o.post(transient("a").copy(title = "updated"))
        assertEquals("updated", o.state.value.primary?.title)
        assertEquals(0, o.state.value.queued)
    }

    @Test fun `queue is bounded`() = runTest {
        val o = engine()
        repeat(10) { o.post(transient("n$it")) }
        assertEquals(4, o.state.value.queued)
        assertEquals(5L, o.droppedCount)
    }

    @Test fun `remove clears a queued or shown transient`() = runTest {
        val o = engine()
        o.post(transient("a")); o.post(transient("b"))
        o.remove("a")
        assertEquals("b", o.state.value.primary?.id)
        o.remove("b")
        assertEquals(IslandMode.IDLE, o.state.value.mode)
    }

    @Test fun `incoming call beats everything and is interactive`() = runTest {
        val o = engine()
        o.post(transient("msg"))
        o.setPersistent("call", listOf(live("ring", ActivityType.INCOMING_CALL, PriorityClass.INCOMING_CALL)))
        val s = o.state.value
        assertEquals(IslandMode.INTERACTIVE, s.mode)
        assertEquals("ring", s.primary?.id)
        assertTrue(s.expanded)
    }

    @Test fun `expand then auto collapse`() = runTest {
        val o = engine()
        o.setSettings(EngineSettings(expandedTimeoutMs = 2_000))
        o.setPersistent("media", listOf(live("song", ActivityType.MEDIA, PriorityClass.MUSIC, listOf(ActivityAction("play", "Play")))))
        o.intent(UserIntent.Expand())
        assertEquals(IslandMode.INTERACTIVE, o.state.value.mode)
        advanceTimeBy(1_500); runCurrent()
        o.intent(UserIntent.Touch)
        advanceTimeBy(1_500); runCurrent()
        assertTrue("touch postpones collapse", o.state.value.expanded)
        advanceTimeBy(600); runCurrent()
        assertFalse(o.state.value.expanded)
        assertEquals(IslandMode.COMPACT, o.state.value.mode)
    }

    @Test fun `next switches primary activity`() = runTest {
        val o = engine()
        o.setPersistent("a", listOf(
            live("t", ActivityType.TIMER, PriorityClass.TIMER_COMPLETION),
            live("song", ActivityType.MEDIA, PriorityClass.MUSIC),
        ))
        o.intent(UserIntent.Next)
        assertEquals("song", o.state.value.primary?.id)
        assertEquals("t", o.state.value.secondary?.id)
        o.intent(UserIntent.Previous)
        assertEquals("t", o.state.value.primary?.id)
    }

    @Test fun `minimize until a new activity appears`() = runTest {
        val o = engine()
        o.setPersistent("media", listOf(live("song", ActivityType.MEDIA, PriorityClass.MUSIC)))
        o.intent(UserIntent.Minimize)
        assertEquals(IslandMode.MINIMAL, o.state.value.mode)
        o.setPersistent("timer", listOf(live("t", ActivityType.TIMER, PriorityClass.TIMER_COMPLETION)))
        assertEquals(IslandMode.DUAL, o.state.value.mode)
    }

    @Test fun `hidden reasons`() = runTest {
        val o = engine()
        o.setPersistent("media", listOf(live("song", ActivityType.MEDIA, PriorityClass.MUSIC)))
        o.setEnvironment(Environment(screenOn = false))
        assertEquals(HideReason.SCREEN_OFF, o.state.value.hideReason)
        o.setEnvironment(Environment(shadeOpen = true))
        // By default the island stays above the shade, like Apple's.
        assertEquals(HideReason.NONE, o.state.value.hideReason)
        o.setSettings(EngineSettings(hideInShade = true))
        assertEquals(HideReason.SHADE_OPEN, o.state.value.hideReason)
        o.setSettings(EngineSettings())
        o.setEnvironment(Environment(landscape = true))
        assertEquals(IslandMode.COMPACT, o.state.value.mode)
        o.setEnvironment(Environment(statusBarVisible = false))
        assertEquals(HideReason.FULLSCREEN, o.state.value.hideReason)
        o.setEnvironment(Environment(secureScreen = true))
        assertEquals(IslandMode.SUSPENDED, o.state.value.mode)
    }

    @Test fun `landscape keeps browser and music controls and respects the fullscreen switch`() = runTest {
        val o = engine()
        val browser = live("media:browser:1", ActivityType.MEDIA, PriorityClass.MUSIC)
        val music = live("media:music:2", ActivityType.MEDIA, PriorityClass.MUSIC)
        o.setPersistent("media", listOf(browser, music))
        o.setEnvironment(Environment(landscape = true, statusBarVisible = false))
        assertEquals(IslandMode.DUAL, o.state.value.mode)
        assertEquals(music, o.state.value.secondary)
        o.intent(UserIntent.Expand(music.id))
        o.setPersistent("media", listOf(music, browser))
        assertEquals(music, o.state.value.primary)
        assertTrue(o.state.value.expanded)
        o.setSettings(EngineSettings(alertsOverFullscreen = false))
        assertEquals(HideReason.FULLSCREEN, o.state.value.hideReason)
        o.setEnvironment(Environment(landscape = true))
        assertEquals(music, o.state.value.primary)
        o.setEnvironment(Environment(landscape = true, secureScreen = true))
        assertEquals(IslandMode.SUSPENDED, o.state.value.mode)
    }

    @Test fun `alerts still show over fullscreen when allowed`() = runTest {
        val o = engine()
        o.setEnvironment(Environment(statusBarVisible = false))
        o.post(transient("msg"))
        assertEquals(IslandMode.NOTIFICATION, o.state.value.mode)
        o.setSettings(EngineSettings(alertsOverFullscreen = false))
        assertEquals(IslandMode.HIDDEN, o.state.value.mode)
    }

    @Test fun `redact on lock screen`() = runTest {
        val o = engine()
        o.setEnvironment(Environment(locked = true))
        assertTrue(o.state.value.redact)
        o.setSettings(EngineSettings(redactOnLockScreen = false))
        assertFalse(o.state.value.redact)
    }

    @Test fun `error state when idle and something is broken`() = runTest {
        val o = engine()
        o.setEnvironment(Environment(error = "Notification access off"))
        assertEquals(IslandMode.ERROR, o.state.value.mode)
    }

    @Test fun `disabled types are ignored`() = runTest {
        val o = engine()
        o.setSettings(EngineSettings(disabledTypes = setOf(ActivityType.MEDIA)))
        o.setPersistent("media", listOf(live("song", ActivityType.MEDIA, PriorityClass.MUSIC)))
        assertEquals(IslandMode.IDLE, o.state.value.mode)
        assertNull(o.state.value.primary)
    }

    @Test fun `screen off collapses expanded`() = runTest {
        val o = engine()
        o.setPersistent("media", listOf(live("song", ActivityType.MEDIA, PriorityClass.MUSIC)))
        o.intent(UserIntent.Expand("song"))
        o.setEnvironment(Environment(screenOn = false))
        o.setEnvironment(Environment(screenOn = true))
        assertFalse(o.state.value.expanded)
    }

    @Test fun `priority order parsing tolerates bad input`() {
        val p = PriorityOrder.parse("MUSIC,BOGUS,MUSIC")
        assertEquals(PriorityClass.MUSIC, p.order.first())
        assertEquals(PriorityClass.entries.size, p.order.size)
        assertEquals(PriorityOrder(), PriorityOrder.parse(null))
    }
}

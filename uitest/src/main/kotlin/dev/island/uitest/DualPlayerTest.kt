package dev.island.uitest

import android.app.Activity
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.UiAutomation
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** A private foreground target for both session intents. No player outside the test APK is launched. */
class TestPlayerActivity : Activity() {
    val opened = LinkedBlockingQueue<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(View(this).apply { setBackgroundColor(Color.BLACK) })
        // Keep the keyguard in place. These orientation requests end when this activity finishes.
        setShowWhenLocked(true)
        requestedOrientation = if (intent.getBooleanExtra("landscape", false)) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.action?.let { opened.offer(it) }
    }
}

/** Two silent controllers from one package must keep distinct artwork, controls and launch intents. */
@RunWith(AndroidJUnit4::class)
class DualPlayerTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.context
    private val device = run {
        Configurator.getInstance().uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        UiDevice.getInstance(inst)
    }
    private val commands = LinkedBlockingQueue<String>()
    private val players = mapOf("Fixture A" to Color.MAGENTA, "Fixture B" to Color.CYAN)

    @Test fun bubbleControlsAndOpensOnlyItsOwnSession() = checkPlayers(landscape = false)
    @Test fun landscapeBubbleControlsAndOpensOnlyItsOwnSession() = checkPlayers(landscape = true)

    private fun checkPlayers(landscape: Boolean) {
        assumeTrue("Enable the island first", Settings.Secure.getString(ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().contains("dev.island/"))
        val screen = inst.startActivitySync(Intent(ctx, TestPlayerActivity::class.java)
            .putExtra("landscape", landscape)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as TestPlayerActivity
        val sessions = mutableListOf<MediaSession>()
        try {
            val deadline = SystemClock.elapsedRealtime() + 5_000
            fun ready() = screen.hasWindowFocus() && (device.displayWidth > device.displayHeight) == landscape
            while (!ready() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(100)
            assertTrue("Test activity did not reach requested orientation (landscape=$landscape)", ready())
            for ((title, colour) in players) {
                val session = MediaSession(ctx, title)
                sessions += session
                val art = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }
                session.setMetadata(MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art).build())
                fun playback(playing: Boolean) {
                    session.setPlaybackState(PlaybackState.Builder()
                        .setActions(PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY)
                        .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                            0L, if (playing) 1f else 0f).build())
                }
                session.setCallback(object : MediaSession.Callback() {
                    override fun onPause() { playback(false); commands.offer("pause $title") }
                    override fun onPlay() { playback(true); commands.offer("play $title") }
                }, Handler(Looper.getMainLooper()))
                session.setSessionActivity(PendingIntent.getActivity(ctx, 0,
                    Intent(ctx, TestPlayerActivity::class.java).setAction(title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE))
                playback(true)
                session.isActive = true
            }

            // Either session can be first in Android's priority list. Identify the actual bubble.
            val locked = ctx.getSystemService(KeyguardManager::class.java).isKeyguardLocked
            val split = waitForArt(screen, "two separate players") { art, pixels ->
                val bubble = art.entries.firstOrNull { it.value.centerX() > device.displayWidth / 2 }
                    ?: return@waitForArt false
                val other = players.keys.single { it != bubble.key }
                // On the lock screen the primary cover can be redacted. Its waveform is still
                // tinted with that cover's hue, capped at 90% saturation by MediaProvider.
                val hue = if (players.getValue(other) == Color.MAGENTA) 300f else 180f
                art[other]?.centerX()?.let { it < device.displayWidth / 2 } == true ||
                    (locked && Color.HSVToColor(floatArrayOf(hue, 0.9f, 1f)) in pixels)
            }
            val (title, bubble) = split.maxBy { it.value.centerX() }
            assertTrue(device.click(bubble.centerX(), bubble.centerY()))
            fun expanded() = waitForArt(screen, "expanded $title") { art, _ ->
                val cover = art[title] ?: return@waitForArt false
                cover.centerX() < device.displayWidth / 2 && cover.width() > bubble.width() * 1.5
            }.getValue(title)

            // Some builds omit the virtual controls of accessibility overlays. This fixture has no
            // duration, so Pause is centred half a cover height below the artwork's bottom edge.
            for (action in listOf("Pause", "Play")) {
                val cover = expanded()
                val button = device.findObject(By.pkg("dev.island").desc(action))?.visibleCenter
                assertTrue(screen.hasWindowFocus())
                assertTrue(device.click(button?.x ?: device.displayWidth / 2, button?.y ?: cover.bottom + cover.height() / 2))
                assertEquals("Wrong player or action", "${action.lowercase()} $title", commands.poll(2, TimeUnit.SECONDS))
            }

            val target = expanded()
            assertTrue(device.click(target.centerX(), target.centerY()))
            assertEquals("Wrong session activity opened", title, screen.opened.poll(3, TimeUnit.SECONDS))
            assertTrue("An extra media command was delivered", commands.isEmpty())
            assertTrue("A second launch was delivered", screen.opened.isEmpty())
        } finally {
            sessions.forEach { it.release() }
            inst.runOnMainSync { screen.finishAndRemoveTask() }
            inst.waitForIdleSync()
        }
    }

    /** Require two matching frames of our own cover colours before any tap. No screenshots are saved. */
    private fun waitForArt(screen: Activity, expectation: String, matches: (Map<String, Rect>, IntArray) -> Boolean): Map<String, Rect> {
        val automation = inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val end = SystemClock.elapsedRealtime() + 7_000
        var previous = emptyMap<String, Rect>()
        while (SystemClock.elapsedRealtime() < end) {
            SystemClock.sleep(100)
            if (!screen.hasWindowFocus()) continue
            val frame = automation.takeScreenshot() ?: continue
            val width = frame.width
            val height = if (frame.width > frame.height) frame.height / 2 else frame.height / 4
            val pixels = IntArray(width * height)
            try {
                frame.getPixels(pixels, 0, width, 0, 0, width, height)
            } finally {
                frame.recycle()
            }
            val art = players.mapValues { (_, colour) ->
                val bounds = Rect()
                for (i in pixels.indices step 2) {
                    if (pixels[i] != colour) continue
                    val x = i % width
                    val y = i / width
                    bounds.union(x, y, x + 1, y + 1)
                }
                bounds
            }.filterValues { it.width() >= 12 && it.height() >= 12 }
            if (art == previous && matches(art, pixels)) return art
            previous = art
        }
        throw AssertionError("Expected $expectation, saw fixture covers $previous. Check album art and notification access.")
    }
}

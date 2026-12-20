package dev.island.uitest

import android.app.UiAutomation
import android.content.ComponentName
import android.content.Intent
import android.graphics.Rect
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * System-level tests on a real device, run from a separate process so the app keeps running.
 * The overlay tests need the accessibility service enabled:
 * adb shell settings put secure enabled_accessibility_services dev.island/dev.island.IslandAccessibilityService
 */
@RunWith(AndroidJUnit4::class)
class IslandDeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val device = run {
        // Keep the island's own accessibility service running while UI Automator is connected.
        Configurator.getInstance().uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        UiDevice.getInstance(inst)
    }
    private val ctx = inst.context

    private fun launch(route: String? = null) {
        val i = Intent().setComponent(ComponentName(PKG, "$PKG.MainActivity"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (route != null) i.putExtra("route", route)
        ctx.startActivity(i)
        device.wait(Until.hasObject(By.pkg(PKG).depth(0)), 5_000)
    }

    private fun serviceEnabled() =
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().contains("$PKG/")

    /** Frame of the island window from the window manager (an idle island is not touchable, so it is not in the a11y window list). */
    private fun islandFrame(): Rect? {
        val dump = device.executeShellCommand("dumpsys window windows")
        val block = dump.substringAfter("u0 Island}:", "").substringBefore("Window #")
        if (block.isEmpty() || !block.contains("ty=ACCESSIBILITY_OVERLAY") || !block.contains("mHasSurface=true")) return null
        val m = FRAME.find(block) ?: return null
        val (l, t, r, b) = m.destructured
        return Rect(l.toInt(), t.toInt(), r.toInt(), b.toInt())
    }

    private fun waitFor(ms: Long, f: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (f()) return true; Thread.sleep(200) }
        return f()
    }

    @Test fun appLaunchesToDashboardOrWelcome() {
        launch()
        val dash = device.wait(Until.findObject(By.text("ISLAND")), 5_000)
        val welcome = device.findObject(By.text("GET STARTED"))
        assertNotNull("Neither dashboard nor welcome screen appeared", dash ?: welcome)
    }

    @Test fun timerDeepLinkOpensTimerScreen() {
        launch("timer")
        assertNotNull(device.wait(Until.findObject(By.text("NEW TIMER")), 5_000))
        assertNotNull(device.findObject(By.text("TIMER")))
        assertNotNull(device.findObject(By.text("STOPWATCH")))
    }

    @Test fun troubleshootingShowsLiveChecks() {
        launch("troubleshooting")
        assertNotNull(device.wait(Until.findObject(By.text("Accessibility service")), 5_000))
        assertNotNull(device.findObject(By.text("Notification access")))
    }

    @Test fun workoutShortcutsSelectTheirOwnActivity() {
        for ((type, label) in listOf(
            "OUTDOOR_WALK" to "OUTDOOR WALK",
            "OUTDOOR_RUN" to "OUTDOOR RUN",
            "STRENGTH" to "STRENGTH TRAINING",
        )) {
            launch("fitness/workouts/$type")
            assertNotNull("Missing preset $type", device.wait(Until.findObject(By.text(label)), 5_000))
        }
    }

    @Test fun overlayWindowSitsAtTheTop() {
        assumeTrue("Accessibility service is not enabled", serviceEnabled())
        device.pressHome()
        assertTrue("Island overlay window not found", waitFor(10_000) { (islandFrame()?.width() ?: 0) > 40 })
        val f = islandFrame()!!
        assertTrue("Island should sit at the top of the screen: $f", f.top < 200)
        assertTrue("Island should be centred near the camera: $f", f.centerX() in 200..(device.displayWidth - 200))
    }

    /** Default setting: the island stays visible over the shade (Apple behaviour). */
    @Test fun islandStaysAboveShade() {
        assumeTrue("Accessibility service is not enabled", serviceEnabled())
        device.pressHome()
        assertTrue(waitFor(10_000) { (islandFrame()?.width() ?: 0) > 40 })
        device.openNotification()
        Thread.sleep(1_500)
        assertTrue("Island should stay visible over the shade: ${islandFrame()}", (islandFrame()?.width() ?: 0) > 40)
        device.pressBack()
        device.pressHome()
        assertTrue("Island did not come back: ${islandFrame()}", waitFor(5_000) { (islandFrame()?.width() ?: 0) > 40 })
    }

    companion object {
        const val PKG = "dev.island"
        private val FRAME = Regex("""frame=\[(-?\d+),(-?\d+)]\[(-?\d+),(-?\d+)]""")
    }
}

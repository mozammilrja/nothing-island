package dev.island

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.widget.ImageView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.island.data.SettingsRepository
import dev.island.model.ThemeMode
import dev.island.widgets.ClockWidget
import dev.island.widgets.MusicWidget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in emulator test. Inspect the bitmap delivered through AppWidgetManager, including delayed updates. */
@RunWith(AndroidJUnit4::class)
class WidgetThemeTest {
    @Test fun pinnedWidgetsTrackAppAndSystemTheme() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("widgetHost") == "true")
        assumeTrue(Build.FINGERPRINT.contains("emu") || Build.MODEL.startsWith("sdk_gphone"))
        val inst = InstrumentationRegistry.getInstrumentation()
        val context = inst.targetContext
        val settings = SettingsRepository(context)
        val manager = AppWidgetManager.getInstance(context)
        val host = AppWidgetHost(context, 12764)
        val initial = runBlocking { settings.settings.first().themeMode }
        val systemDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        fun setMode(mode: ThemeMode) = runBlocking { settings.update { it.copy(themeMode = mode) } }
        try {
            val views = listOf(ClockWidget::class.java, MusicWidget::class.java).map { provider ->
                val id = host.allocateAppWidgetId()
                assertTrue("Grant widget binding to the test host", manager.bindAppWidgetIdIfAllowed(
                    id, ComponentName(context, provider)))
                lateinit var view: AppWidgetHostView
                inst.runOnMainSync { view = host.createView(context, id, manager.getAppWidgetInfo(id)) }
                view
            }
            inst.runOnMainSync { host.startListening() }

            fun awaitTheme(dark: Boolean) {
                val start = SystemClock.elapsedRealtime()
                var matches = false
                do {
                    inst.runOnMainSync {
                        matches = views.all { hostView ->
                            val drawable = hostView.findViewById<ImageView>(R.id.canvas)?.drawable as? BitmapDrawable
                            val bitmap = drawable?.bitmap ?: return@all false
                            (Color.luminance(bitmap.getPixel(bitmap.width / 2, 6)) < 0.5f) == dark
                        }
                    }
                    if (!matches) SystemClock.sleep(25)
                } while (!matches && SystemClock.elapsedRealtime() - start < 2500)
                val elapsed = SystemClock.elapsedRealtime() - start
                android.util.Log.i("WidgetThemeTest", "dark=$dark received by both hosts in ${elapsed}ms")
                assertTrue("Both widgets must switch to dark=$dark without a manual refresh", matches)
            }

            setMode(ThemeMode.LIGHT)
            awaitTheme(false)
            setMode(ThemeMode.DARK)
            awaitTheme(true)
            setMode(ThemeMode.LIGHT)
            awaitTheme(false)
            setMode(ThemeMode.SYSTEM)
            awaitTheme(systemDark)
            fun night(enabled: Boolean) {
                val mode = if (enabled) "yes" else "no"
                val result = inst.uiAutomation.executeShellCommand("cmd uimode night $mode")
                ParcelFileDescriptor.AutoCloseInputStream(result).use { it.readBytes() }
            }
            try {
                night(!systemDark)
                awaitTheme(!systemDark)
            } finally {
                night(systemDark)
            }
            awaitTheme(systemDark)
        } finally {
            inst.runOnMainSync { host.stopListening() }
            host.deleteHost()
            setMode(initial)
        }
    }
}

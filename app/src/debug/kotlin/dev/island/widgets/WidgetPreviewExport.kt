package dev.island.widgets

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import java.io.File

/**
 * Debug builds only: writes the widget-picker preview images (dark theme, sample data) to files/widget-previews.
 * `adb shell am broadcast -n dev.island/.widgets.WidgetPreviewExport` then pull them into res/drawable-nodpi.
 */
class WidgetPreviewExport : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cfg = Configuration(context.resources.configuration).apply { uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES }
        val art = WidgetArt(context.createConfigurationContext(cfg))
        val dir = File(context.filesDir, "widget-previews").apply { mkdirs() }
        fun save(name: String, f: WidgetArt.Frame) = File(dir, "$name.png").outputStream().use { f.bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        save("widget_preview_music", art.music(320f, 150f, WidgetArt.Music("Music", "Song title", "Artist", null, true, 0.4f, true, true)))
        save("widget_preview_battery", art.battery(160f, 160f, WidgetArt.Battery(76, true, "Full in 48m")))
        save("widget_preview_timer", art.timer(160f, 160f, null).first)
        save("widget_preview_clock", art.clock(320f, 150f, WidgetArt.Clock("10:42", "Fri 18 Dec", null)))
        save("widget_preview_dial", art.dial(160f, 160f, WidgetArt.Dial(10, 10, "FRI 18")))
        save("widget_preview_calendar", art.month(320f, 160f, WidgetArt.Month("December", listOf("M","T","W","T","F","S","S"), 1, 31, 18, "Team lunch\nToday · 1:00 pm")))
        save("widget_preview_stopwatch", art.stopwatch(160f, 160f, WidgetArt.Stopwatch(83_000, true), drawTime = true).first)
        save("widget_preview_storage", art.storage(160f, 160f, WidgetArt.Storage(0.62f, "48 GB", "128 GB")))
        save("widget_preview_countdown", art.countdown(160f, 160f, WidgetArt.Countdown("Holiday", "12", "DAYS", "Dec 30")))
    }
}

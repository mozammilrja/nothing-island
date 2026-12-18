package dev.island.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.designsystem.SwitchRow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.PillButton
import dev.island.designsystem.RowCard
import dev.island.designsystem.section
import dev.island.widgets.BatteryWidget
import dev.island.widgets.CountdownWidget
import dev.island.widgets.MusicWidget
import dev.island.widgets.TimerWidget
import dev.island.widgets.WidgetArt

private class WidgetInfo(val title: String, val text: String, val cls: Class<*>, val w: Float, val h: Float, val draw: (WidgetArt) -> WidgetArt.Frame)

/** Shows each home-screen widget as it will look and adds it with the system's "Add to home screen" dialog. */
@Composable
fun WidgetsScreen(vm: dev.island.AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val dark = LocalConfiguration.current.uiMode // redraw when the theme changes
    val manager = remember { AppWidgetManager.getInstance(context) }
    val canPin = remember { manager.isRequestPinAppWidgetSupported }
    val widgets = remember(dark) {
        listOf(
            WidgetInfo("Music", "Artwork and controls for whatever is playing, in any music app", MusicWidget::class.java, 320f, 150f) {
                it.music(320f, 150f, WidgetArt.Music("Music app", "Song title", "Artist", null, true, 0.4f, true, true))
            },
            WidgetInfo("Battery", "Dot ring with your battery level and time to full", BatteryWidget::class.java, 160f, 160f) {
                it.battery(160f, 160f, WidgetArt.Battery(76, true, "Full in 48m"))
            },
            WidgetInfo("Timer", "Your running timer, from this app or your clock app. Quick 1, 5 and 10 minute timers when none runs", TimerWidget::class.java, 160f, 160f) {
                it.timer(160f, 160f, null).first
            },
            WidgetInfo("Countdown", "Days left to your next countdown", CountdownWidget::class.java, 160f, 160f) {
                it.countdown(160f, 160f, WidgetArt.Countdown("Holiday", "12", "DAYS", "Dec 30, 2026"))
            },
            WidgetInfo("Clock", "Time and date in big dot-matrix digits", dev.island.widgets.ClockWidget::class.java, 320f, 150f) {
                it.clock(320f, 150f, WidgetArt.Clock("10:42", "Fri 18 Dec", null))
            },
            WidgetInfo("Dot dial", "An analogue clock made of dots", dev.island.widgets.DialWidget::class.java, 160f, 160f) {
                it.dial(160f, 160f, WidgetArt.Dial(10, 10, "FRI 18"))
            },
            WidgetInfo("Calendar", "This month with today in red. Wide: your next event too", dev.island.widgets.CalendarWidget::class.java, 320f, 160f) {
                it.month(320f, 160f, WidgetArt.Month("December", listOf("M","T","W","T","F","S","S"), 1, 31, 18, "Team lunch\nToday · 1:00 pm"))
            },
            WidgetInfo("Stopwatch", "Start, pause, lap and reset from the home screen", dev.island.widgets.StopwatchWidget::class.java, 160f, 160f) {
                it.stopwatch(160f, 160f, WidgetArt.Stopwatch(83_000, true), drawTime = true).first
            },
            WidgetInfo("Storage", "Used space as 100 dots, with free space", dev.island.widgets.StorageWidget::class.java, 160f, 160f) {
                it.storage(160f, 160f, WidgetArt.Storage(0.62f, "48 GB", "128 GB"))
            },
        )
    }
    // Re-read which widgets are placed whenever the user comes back from the home screen.
    var placedTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { placedTick++; onPauseOrDispose { } }
    val placed = remember(placedTick) { widgets.associate { it.title to manager.getAppWidgetIds(ComponentName(context, it.cls)).size } }
    IslandScreen("Widgets", onBack = null) {
        item {
            Text(
                "Add these to your home screen. They follow your light or dark theme and use the same dot style as the island.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        section("Home screen")
        widgets.forEach { wi ->
            item(key = wi.title) {
                val art = remember(dark) { WidgetArt(context) }
                val frame = remember(dark) { wi.draw(art) }
                RowCard {
                    Column {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Image(frame.bitmap.asImageBitmap(), contentDescription = "${wi.title} widget preview",
                                modifier = Modifier.size(wi.w.dp * 0.8f, wi.h.dp * 0.8f))
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(wi.title, style = MaterialTheme.typography.titleMedium)
                                    val n = placed[wi.title] ?: 0
                                    if (n > 0) Text(if (n == 1) "  ·  On home screen" else "  ·  $n on home screen",
                                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(wi.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (canPin) PillButton("Add", { manager.requestPinAppWidget(ComponentName(context, wi.cls), null, null) }, primary = true)
                        }
                    }
                }
            }
        }
        section("Lock screen")
        item {
            RowCard {
                Column {
                    Text("Nothing OS doesn't allow widgets from other apps on the lock screen. The island shows there instead:",
                        style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    listOf(
                        "Island" to "Music, timers, calls and charging around the camera, also when locked",
                        "Music" to "Android's own media player with your song and controls",
                    ).forEach { (t, d) ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text("•  ", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                            Column {
                                Text(t, style = MaterialTheme.typography.titleSmall)
                                Text(d, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        item {
            SwitchRow("Timer card on lock screen", settings?.timerLockScreenCard == true,
                { on -> vm.update { it.copy(timerLockScreenCard = on) } },
                subtitle = "A countdown with Pause, +1 min and Cancel. Android also puts a small timer icon in the status bar while it runs")
        }
        if (!canPin) item {
            Text("Your launcher doesn't support adding from here: long-press the home screen, tap Widgets and find Nothing Island.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
        }
    }
}

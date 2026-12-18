package dev.island.ui.screens

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.AppViewModel
import dev.island.IslandNotificationListener
import dev.island.SystemStatus
import dev.island.designsystem.IslandColors
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.section
import dev.island.openSettings
import dev.island.ui.Routes

private data class Check(val title: String, val ok: Boolean, val okText: String, val badText: String, val critical: Boolean, val fix: (() -> Unit)?)

@Composable
fun TroubleshootingScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit) {
    val context = LocalContext.current
    val st by vm.status.collectAsStateWithLifecycle()
    val state by vm.runtime.state.collectAsStateWithLifecycle()
    PollWhileResumed(1500) { vm.refreshStatus() }
    val listenerOn = IslandNotificationListener.instance != null

    val checks = listOf(
        Check("Accessibility service", st.accessibility, "On", "Off: the island can't be drawn", true) { go(Routes.OVERLAY_SETUP) },
        Check("Island overlay", st.overlayRunning, "Running", "Not running: turn the service off and on", true) {
            context.openSettings(SystemStatus.accessibilitySettings())
        },
        Check("Notification access", st.notificationAccess, "Granted", "Off: no music, calls or alerts", true) { go(Routes.NOTIFICATION_ACCESS) },
        Check("Notification listener", listenerOn, "Connected", "Disconnected", true) {
            NotificationListenerService.requestRebind(ComponentName(context, IslandNotificationListener::class.java))
        },
        Check("Background running", st.batteryUnrestricted, "Unrestricted", "Restricted: Android may stop the island", false) { go(Routes.BATTERY_OPTIMIZATION) },
        Check("Exact alarms", st.exactAlarms, "Allowed", "Timers may ring late", false, null),
        Check("Timer notifications", st.postNotifications, "Allowed", "Timer alarms can't show", false) { go(Routes.PERMISSIONS) },
    )
    val problems = checks.count { !it.ok }
    val critical = checks.any { !it.ok && it.critical }

    IslandScreen("Troubleshooting", back) {
        item { HealthCard(problems, critical, state.mode.name.lowercase(), state.hideReason.name.takeIf { it != "NONE" }?.lowercase()?.replace('_', ' ')) }

        section("Checks")
        item {
            Panel {
                checks.forEachIndexed { i, c ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), modifier = Modifier.padding(start = 56.dp))
                    CheckRow(c)
                }
            }
        }

        section("Quick actions")
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ActionTile(Icons.Default.Refresh, "Reconnect", Modifier.weight(1f)) {
                    NotificationListenerService.requestRebind(ComponentName(context, IslandNotificationListener::class.java))
                    vm.refreshStatus()
                }
                ActionTile(Icons.Default.CenterFocusStrong, "Calibrate", Modifier.weight(1f)) { go(Routes.CALIBRATION) }
                ActionTile(Icons.Default.QueryStats, "Diagnostics", Modifier.weight(1f)) { go(Routes.DIAGNOSTICS) }
            }
        }

        section("Common problems")
        item {
            Panel {
                val faqs = listOf(
                    "The island isn't visible" to "It hides in landscape, fullscreen apps, with the shade open and over security screens. Check the state at the top, and that the island is switched on in the dashboard.",
                    "It isn't centred on the camera" to "Open Calibrate and nudge it with the offsets. Turn on the outline to see the edge.",
                    "No music, calls or timers" to "Notification access must be on. After an update Android sometimes needs it switched off and on; Reconnect above usually fixes it.",
                    "Taps don't respond" to "Make sure no other app draws over the status bar, and that the overlay is running. If it still fails, turn the accessibility service off and on.",
                    "The island disappears after a while" to "Allow unrestricted background use. Force-stopping the app also turns the service off until you switch it on again.",
                )
                faqs.forEachIndexed { i, (q, a) ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Faq(q, a)
                }
            }
        }
    }
}

@Composable
private fun HealthCard(problems: Int, critical: Boolean, mode: String, hidden: String?) {
    val color = when { problems == 0 -> IslandColors.Green; critical -> IslandColors.Red; else -> IslandColors.Orange }
    Box(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(24.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Icon(if (problems == 0) Icons.Default.Check else Icons.Default.PriorityHigh, null, tint = color, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    if (problems == 0) "ALL GOOD" else if (problems == 1) "1 ISSUE" else "$problems ISSUES",
                    style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                when { problems == 0 -> "Everything the island needs is working."; critical -> "The island can't work fully until the red items are fixed."; else -> "The island works, but some features may be unreliable." },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Chip("Island: $mode")
                if (hidden != null) Chip("Hidden: $hidden")
            }
        }
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) { content() }
}

@Composable
private fun CheckRow(c: Check) {
    val color = when { c.ok -> IslandColors.Green; c.critical -> IslandColors.Red; else -> IslandColors.Orange }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(if (c.ok) Icons.Default.Check else Icons.Default.PriorityHigh, null, tint = color, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(if (c.ok) c.okText else c.badText, style = MaterialTheme.typography.bodySmall,
                color = if (c.ok) MaterialTheme.colorScheme.onSurfaceVariant else color)
        }
        if (!c.ok && c.fix != null) {
            Text(
                "FIX", style = MaterialTheme.typography.labelLarge, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(color).clickable(role = Role.Button, onClick = c.fix)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick).padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Faq(question: String, answer: String) {
    var open by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.animateContentSize()
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(question, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Icon(Icons.Default.KeyboardArrowDown, if (open) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.rotate(if (open) 180f else 0f))
        }
        if (open) Text(answer, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
}

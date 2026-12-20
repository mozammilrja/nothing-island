package dev.island.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.RowCard
import dev.island.designsystem.section

private data class Library(val name: String, val by: String, val license: String)

private const val APACHE = "Apache 2.0"
private const val OFL = "OFL 1.1"

private val libraries = listOf(
    Library("Jetpack Compose & Material 3", "Google · AndroidX", APACHE),
    Library("AndroidX Core, Activity, Navigation, Lifecycle", "Google · AndroidX", APACHE),
    Library("Room, DataStore, WorkManager", "Google · AndroidX", APACHE),
    Library("Dagger & Hilt", "Google", APACHE),
    Library("Kotlin, Coroutines, Serialization", "JetBrains", APACHE),
    Library("Doto typeface", "Óliver Lalan", OFL),
    Library("DotGothic16 typeface", "Fontworks Inc.", OFL),
    Library("Inter typeface", "The Inter Project Authors", OFL),
    Library("JetBrains Mono typeface", "JetBrains", OFL),
)

/** One paragraph of a license file: plain text, or a heading (short ALL-CAPS line). */
private data class Para(val text: String, val heading: Boolean)

/** Undoes the hard line wraps of a plain-text license so it reads well on a phone, and drops "-----" rules. */
private fun reflow(raw: String): List<Para> = raw.replace("\r", "")
    .split(Regex("\n\\s*\n"))
    .flatMap { block ->
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.all { c -> c == '-' } }
        // A short ALL-CAPS first line ("DEFINITIONS") is a heading even without a blank line after it.
        val head = lines.firstOrNull()?.takeIf(::isHeading)
        val rest = (if (head != null) lines.drop(1) else lines).joinToString(" ")
        listOfNotNull(head?.let { Para(it, true) }, rest.takeIf { it.isNotBlank() }?.let { Para(it, isHeading(it)) })
    }

private fun isHeading(t: String) = t.length < 60 && t == t.uppercase() && t.any(Char::isLetter)

@Composable
fun LicensesScreen(back: () -> Unit) {
    val context = LocalContext.current
    val ofl = remember { runCatching { context.assets.open("OFL-Doto.txt").bufferedReader().readText() }.getOrDefault("") }
    val oflParas = remember(ofl) { reflow(ofl) }
    IslandScreen("Licenses", back) {
        item {
            Text(
                "Nothing Island is built with these open-source projects. Thank you to everyone who makes them.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        section("Libraries")
        libraries.forEach { lib -> item(key = lib.name) { LibraryRow(lib) } }
        section("License texts")
        item(key = "apache") {
            LicenseCard("Apache License, Version 2.0",
                "Free to use, change and share, including in apps you sell. Keep the copyright and license notices, and say what you changed.") {
                LinkRow("Read the full license on apache.org") {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.apache.org/licenses/LICENSE-2.0")))
                }
            }
        }
        item(key = "ofl") {
            LicenseCard("SIL Open Font License 1.1",
                "These fonts can be used, changed and shared freely, as long as it isn't sold on its own.") {
                oflParas.forEach { p ->
                    if (p.heading) Text(p.text.lowercase().replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    else Text(p.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(lib: Library) {
    RowCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(lib.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(lib.by, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            LicenseChip(lib.license)
        }
    }
}

@Composable
private fun LicenseChip(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun LicenseCard(title: String, summary: String, body: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    RowCard(onClick = { open = !open }) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ExpandMore, contentDescription = if (open) "Hide" else "Show", modifier = Modifier.rotate(turn))
            }
            Spacer(Modifier.height(6.dp))
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AnimatedVisibility(open) {
                Column(Modifier.padding(top = 10.dp)) { body() }
            }
        }
    }
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.height(18.dp).width(18.dp))
    }
}

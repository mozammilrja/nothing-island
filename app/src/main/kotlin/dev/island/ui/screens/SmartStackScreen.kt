package dev.island.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.RowCard
import dev.island.model.SmartStackConfig
import dev.island.model.WidgetKind
import dev.island.model.WidgetSizePreset
import dev.island.model.WidgetStudioState
import dev.island.model.WidgetStyleConfig
import dev.island.widgets.WidgetRendererHub
import dev.island.widgets.WidgetSnapshot
import kotlinx.coroutines.launch

/** Shared preview and card editor for Studio and the launcher configuration activity. */
@Composable
internal fun SmartStackScreen(
    style: WidgetStyleConfig,
    studio: WidgetStudioState,
    preview: WidgetSnapshot,
    dark: Boolean,
    onEdit: (WidgetStyleConfig) -> Unit,
    onBack: () -> Unit,
    action: String,
    onConfirm: () -> Unit,
    onReset: (() -> Unit)? = null,
) {
    val config = style.stackConfig()
    val snapshot = remember(preview, studio) {
        preview.copy(cardStyles = studio.configs, dailyConfig = studio.nothingDaily, smartConfig = studio.smartConfig)
    }
    IslandScreen("Smart Stack", onBack) {
        item {
            StackPreview(style, snapshot, dark)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onReset != null) StudioActionButton("Reset", onReset, Modifier.weight(1f), height = 44.dp)
                StudioActionButton(action, onConfirm, Modifier.weight(1.5f), primary = true, height = 44.dp)
            }
        }
        item {
            SmartStackEditor(config, { onEdit(style.copy(stack = it)) }, Modifier.padding(top = 4.dp))
        }
        item {
            RowCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Preview size", style = MaterialTheme.typography.titleSmall)
                    ChipRow(WidgetSizePreset.entries.map { it to it.label }, style.sizePreset) {
                        onEdit(style.copy(sizePreset = it))
                    }
                    Text("Resize on your home screen. Each card uses its saved Widget Studio design.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StackPreview(style: WidgetStyleConfig, snapshot: WidgetSnapshot, dark: Boolean) {
    val context = LocalContext.current
    val hub = remember(context) { WidgetRendererHub(context) }
    val size = style.sizePreset
    val cards = style.stackConfig().kinds()
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { cards.size }
    val index = pager.currentPage.coerceIn(cards.indices)
    fun step(by: Int) {
        scope.launch { pager.animateScrollToPage((index + by + cards.size) % cards.size) }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("${index + 1} / ${cards.size}", color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 6.dp))
            Text(cards[index].title, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton({ step(-1) }) { Icon(Icons.Default.KeyboardArrowUp, "Previous card") }
            IconButton({ step(1) }) { Icon(Icons.Default.KeyboardArrowDown, "Next card") }
        }
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val scale = minOf(1f, maxWidth.value / size.widthDp, 266f / size.heightDp)
            VerticalPager(
                state = pager,
                modifier = Modifier.size((size.widthDp * scale).dp, (size.heightDp * scale).dp)
                    .clip(RoundedCornerShape(20.dp)),
                pageSpacing = 8.dp,
            ) { page ->
                val frame = remember(style, page, snapshot, dark) {
                    hub.draw(WidgetKind.SMART_STACK, size.widthDp, size.heightDp, style, snapshot,
                        drawChronoTime = true, forceDark = dark, stackIndex = page).frame
                }
                Image(frame.bitmap.asImageBitmap(), "${cards[page].title} stack preview", Modifier.fillMaxSize())
            }
        }
        Text("Swipe up or down to switch cards", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp))
    }
}

/** Add the current design to the default stack or a specific home-screen stack. */
@Composable
internal fun AddToStackButton(kind: WidgetKind, studio: WidgetStudioState, vm: WidgetStudioViewModel) {
    val context = LocalContext.current
    val placed by vm.placed.collectAsState()
    var open by remember(kind) { mutableStateOf(false) }
    var replaceIn by remember(kind) { mutableStateOf<Pair<Int?, SmartStackConfig>?>(null) }
    val stack = WidgetKind.SMART_STACK
    fun add(id: Int?, replacing: WidgetKind? = null) {
        vm.updateStyle(stack, id) { style ->
            val config = style.stackConfig()
            val cards = if (replacing == null) config.cards + kind.name
                else config.cards.map { if (it == replacing.name) kind.name else it }
            style.copy(stack = config.copy(cards = cards).normalized())
        }
        open = false
        replaceIn = null
        Toast.makeText(context, "${kind.title} added to Smart Stack", Toast.LENGTH_SHORT).show()
    }
    StudioActionButton("Add to stack", { open = true; vm.refreshPlaced() }, Modifier.fillMaxWidth(), height = 40.dp)
    if (!open) return
    val target = replaceIn
    val ids = listOf<Int?>(null) + placed.filter { it.kind == stack }.map { it.appWidgetId }
    AlertDialog(
        onDismissRequest = { open = false; replaceIn = null },
        title = { Text(if (target == null) "Add to stack" else "Replace a card") },
        text = {
            LazyColumn(Modifier.fillMaxWidth()) {
                if (target == null) {
                    items(ids) { id ->
                        val config = studio.configFor(stack, id).stackConfig()
                        val added = kind.name in config.cards
                        val full = config.cards.size >= SmartStackConfig.MAX_CARDS
                        val note = when {
                            added -> "Already in this stack"
                            full -> "Full · Choose a card to replace"
                            else -> config.kinds().joinToString(" · ") { it.title }
                        }
                        Column(Modifier.fillMaxWidth().clickable(enabled = !added) {
                            if (full) replaceIn = id to config else add(id)
                        }.padding(vertical = 12.dp)) {
                            Text(if (id == null) "Default stack" else "Home stack #$id", style = MaterialTheme.typography.titleSmall)
                            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(target.second.kinds()) { card ->
                        Text(card.title, Modifier.fillMaxWidth().clickable { add(target.first, card) }.padding(vertical = 14.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton({ open = false; replaceIn = null }) { Text("Cancel") } },
    )
}

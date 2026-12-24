package dev.island.ui.screens

import androidx.compose.foundation.layout.aspectRatio
import android.appwidget.AppWidgetManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.AppViewModel
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.RowCard
import dev.island.designsystem.SwitchRow
import dev.island.designsystem.section
import dev.island.model.ThemeMode
import dev.island.model.ThemeResolver
import dev.island.model.WidgetCategory
import dev.island.model.WidgetCollection
import dev.island.model.WidgetKind
import dev.island.model.WidgetSizePreset
import dev.island.model.WidgetStyleConfig
import dev.island.widgets.WidgetPalette
import dev.island.widgets.WidgetPinHelper
import dev.island.widgets.WidgetRendererHub
import dev.island.widgets.WidgetSnapshot

/**
 * Widget Studio: built-in gallery, design collections, live configurator, installed widget manager,
 * and Smart Context configuration across all 40 Nothing Island widgets.
 */
@Composable
fun WidgetsScreen(
    vm: AppViewModel,
    onCustomize: (WidgetKind, Int?) -> Unit = { _, _ -> },
    studioVm: WidgetStudioViewModel = hiltViewModel(),
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val studio by studioVm.studio.collectAsStateWithLifecycle()
    val placed by studioVm.placed.collectAsStateWithLifecycle()
    val live by studioVm.liveSnapshot.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { studioVm.refreshLive() }
    LifecycleResumeEffect(Unit) {
        studioVm.refreshPlaced()
        onPauseOrDispose { }
    }

    WidgetStudioContent(
        studio = studio,
        live = live,
        themeMode = settings?.themeMode ?: ThemeMode.SYSTEM,
        placed = placed,
        timerLockScreenCard = settings?.timerLockScreenCard == true,
        onToggleLockScreenTimer = { on -> vm.update { it.copy(timerLockScreenCard = on) } },
        onApplyCollectionToAll = studioVm::applyCollectionToAll,
        onToggleFavorite = studioVm::toggleFavorite,
        onCustomize = onCustomize,
    )
}

@Composable
internal fun WidgetStudioContent(
    studio: dev.island.model.WidgetStudioState,
    placed: List<PlacedWidgetItem>,
    timerLockScreenCard: Boolean,
    onToggleLockScreenTimer: (Boolean) -> Unit,
    onApplyCollectionToAll: (WidgetCollection) -> Unit,
    onToggleFavorite: (WidgetKind) -> Unit,
    onCustomize: (WidgetKind, Int?) -> Unit,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    live: WidgetSnapshot? = null,
) {
    val context = LocalContext.current
    val dark = ThemeResolver.isDark(themeMode, isSystemInDarkTheme())
    val manager = remember { AppWidgetManager.getInstance(context) }
    val canPin = remember { manager.isRequestPinAppWidgetSupported }
    val hub = remember(context) { WidgetRendererHub(context) }
    // Live readings first; sample content only where the phone has nothing (no music playing, no earbuds...).
    val previewSnap = remember(studio.nothingDaily, studio.dailyStepGoal, live, studio.configs) {
        val base = WidgetSnapshot.preview(live)
        base.copy(
            cardStyles = studio.configs,
            dailyConfig = studio.nothingDaily.normalized(),
            fitness = base.fitness.copy(goal = studio.dailyStepGoal),
        )
    }

    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(WidgetCategory.ALL) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var appliedCollection by remember { mutableStateOf<WidgetCollection?>(null) }

    val filtered = remember(search, selectedCategory, favoritesOnly, studio.favorites) {
        val q = search.trim().lowercase()
        WidgetKind.entries.filter { kind ->
            val catOk = selectedCategory == WidgetCategory.ALL || kind.category == selectedCategory
            val favOk = !favoritesOnly || studio.isFavorite(kind)
            val textOk = q.isEmpty() || kind.title.lowercase().contains(q) ||
                kind.description.lowercase().contains(q) ||
                kind.category.label.lowercase().contains(q)
            catOk && favOk && textOk
        }
    }

    IslandScreen("Widget Studio", onBack = null) {
        item {
            Text(
                "${WidgetKind.entries.size} Nothing-grade widgets · ${WidgetCollection.entries.size} design collections",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        // Installed home screen widgets management
        if (placed.isNotEmpty()) {
            section("Installed on home screen (${placed.size})")
            item {
                RowCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        placed.forEach { pw ->
                            val style = studio.configFor(pw.kind, pw.appWidgetId)
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${pw.kind.title} #${pw.appWidgetId}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${style.collection.label} · ${pw.kind.variants[style.variantIndex]}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StudioActionButton(
                                    text = "Edit",
                                    onClick = { onCustomize(pw.kind, pw.appWidgetId) },
                                    primary = false,
                                    height = 34.dp,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Flagship Nothing Daily All-in-One Hero Card
        section("Flagship · Nothing Daily")
        item {
            val dailyKind = WidgetKind.NOTHING_DAILY
            val dailyStyle = studio.configFor(dailyKind)
            val dailyCfg = studio.nothingDaily.normalized()
            val heroBitmap = remember(dailyStyle, dailyCfg, previewSnap, dark, live) {
                hub.draw(dailyKind, HERO_W, HERO_H, dailyStyle, previewSnap.copy(dailyConfig = dailyCfg), drawChronoTime = true, forceDark = dark).frame.bitmap
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f), RoundedCornerShape(24.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Nothing Daily · 2×1 to 4×4", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Clock, date, weather, ${dailyCfg.aqiStandard.label}, daily steps · ${dailyCfg.theme.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (dailyCfg.theme == dev.island.model.NothingDailyTheme.TRANSPARENT) Color(0xFF28362E)
                            else MaterialTheme.colorScheme.background,
                        )
                        .padding(PREVIEW_PAD),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        heroBitmap.asImageBitmap(),
                        contentDescription = "Nothing Daily preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().aspectRatio(HERO_W / HERO_H),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioActionButton(
                        text = "Configure",
                        onClick = { onCustomize(dailyKind, null) },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        height = 40.dp,
                    )
                    if (canPin) {
                        StudioActionButton(
                            text = "Add to home",
                            onClick = { WidgetPinHelper.requestPin(context, dailyKind) },
                            modifier = Modifier.weight(1f),
                            primary = true,
                            height = 40.dp,
                        )
                    }
                }
            }
        }

        item {
            val stack = WidgetKind.SMART_STACK
            val count = studio.configFor(stack).stackConfig().cards.size
            RowCard(onClick = { onCustomize(stack, null) }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Smart Stack", style = MaterialTheme.typography.titleMedium)
                        Text("$count cards · Swipe up or down", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StudioActionButton("Edit stack", { onCustomize(stack, null) })
                }
            }
        }
        item {
            RowCard(onClick = { onCustomize(WidgetKind.SMART_CONTEXT, null) }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Smart Context", style = MaterialTheme.typography.titleMedium)
                        Text("Changes with music, charging, calendar and timers", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StudioActionButton("Configure", { onCustomize(WidgetKind.SMART_CONTEXT, null) })
                }
            }
        }

        // Featured collections showcase strip with live mini-widget previews
        section("Featured collections")
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WidgetCollection.entries.forEachIndexed { idx, col ->
                    val showcaseKind = showcaseKindFor(col)
                    val colStyle = WidgetStyleConfig(
                        collection = col,
                        sizePreset = WidgetSizePreset.WIDE_4X2,
                        transparency = if (col == WidgetCollection.TRANSPARENT) 0.35f else 0f,
                    )
                    val previewBitmap = remember(col, dark, previewSnap) {
                        hub.draw(showcaseKind, 344f, 168f, colStyle, previewSnap, drawChronoTime = true, forceDark = dark).frame.bitmap
                    }
                    val palette = remember(col, dark) { WidgetPalette.resolve(context, colStyle, dark) }
                    val isApplied = appliedCollection == col
                    val borderColor = if (isApplied) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)

                    Column(
                        Modifier
                            .width(214.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(if (isApplied) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(22.dp))
                            .clickable(role = Role.Button) {
                                appliedCollection = col
                                onApplyCollectionToAll(col)
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Index & color palette telemetry dots
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "%02d · %s".format(idx + 1, col.label.uppercase()),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isApplied) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(palette.bg)).border(0.75.dp, MaterialTheme.colorScheme.outline, CircleShape))
                                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(palette.fg)).border(0.75.dp, MaterialTheme.colorScheme.outline, CircleShape))
                                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(palette.accent)))
                            }
                        }

                        // Live miniature widget preview inside a recessed tray
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (col == WidgetCollection.TRANSPARENT) Color(0xFF28362E)
                                    else MaterialTheme.colorScheme.background,
                                )
                                .padding(6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                previewBitmap.asImageBitmap(),
                                contentDescription = "${col.label} preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().aspectRatio(344f / 168f),
                            )
                        }

                        Text(
                            col.tagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            minLines = 2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        StudioActionButton(
                            text = if (isApplied) "Applied ✓" else "Apply to all",
                            onClick = {
                                appliedCollection = col
                                onApplyCollectionToAll(col)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            primary = isApplied,
                            height = 34.dp,
                        )
                    }
                }
            }
        }

        // Gallery: search and filters sit directly above the cards they filter.
        section("Gallery (${filtered.size})", "Previews use your phone's live data; sample content appears only where nothing is playing or connected.")
        // Search & filters
        item {
            Column(
                modifier = Modifier.padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    placeholder = { Text("Search ${WidgetKind.entries.size} widgets...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                // One chip row: "Favorites" is a filter like the categories, not a separate button.
                val favKey: WidgetCategory? = null
                ChipRow(
                    items = listOf(favKey to "♥ Favorites") + WidgetCategory.entries.map { it to it.label },
                    selected = if (favoritesOnly) favKey else selectedCategory,
                    onSelect = { v ->
                        if (v == null) { favoritesOnly = true; selectedCategory = WidgetCategory.ALL }
                        else { favoritesOnly = false; selectedCategory = v }
                    },
                )
            }
        }


        if (filtered.isEmpty()) {
            item {
                RowCard {
                    Text("No widgets match your filter.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (selectedCategory == WidgetCategory.ALL && search.isBlank() && !favoritesOnly) {
            WidgetCategory.entries.filter { it != WidgetCategory.ALL }.forEach { cat ->
                val group = filtered.filter { it.category == cat }
                if (group.isNotEmpty()) {
                    item(key = "header_${cat.name}") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${cat.label.uppercase()} · ${group.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                "View all",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(role = Role.Button) { selectedCategory = cat }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                            )
                        }
                    }
                    group.forEach { kind ->
                        item(key = kind.name) {
                            WidgetGalleryCard(
                                kind = kind,
                                studio = studio,
                                placed = placed,
                                hub = hub,
                                previewSnap = previewSnap,
                                dark = dark,
                                canPin = canPin,
                                onToggleFavorite = onToggleFavorite,
                                onCustomize = onCustomize,
                                onPin = { WidgetPinHelper.requestPin(context, kind) },
                            )
                        }
                    }
                }
            }
        } else {
            filtered.forEach { kind ->
                item(key = kind.name) {
                    WidgetGalleryCard(
                        kind = kind,
                        studio = studio,
                        placed = placed,
                        hub = hub,
                        previewSnap = previewSnap,
                        dark = dark,
                        canPin = canPin,
                        onToggleFavorite = onToggleFavorite,
                        onCustomize = onCustomize,
                        onPin = { WidgetPinHelper.requestPin(context, kind) },
                    )
                }
            }
        }

        section("Lock screen")
        item {
            SwitchRow(
                "Timer card on lock screen",
                timerLockScreenCard,
                onToggleLockScreenTimer,
                subtitle = "A countdown with Pause, +1 min and Cancel when the phone is locked",
            )
        }
    }
}

private const val HERO_W = 344f
private const val HERO_H = 256f
/** Space between a widget preview and its tray edge, shared by every preview on this screen. */
private val PREVIEW_PAD = 12.dp

private fun showcaseKindFor(col: WidgetCollection): WidgetKind = when (col) {
    WidgetCollection.NOTHING_CLASSIC -> WidgetKind.CLOCK_DOT_MATRIX
    WidgetCollection.DOT_MATRIX -> WidgetKind.WEATHER_DOT_ICON
    WidgetCollection.PURE_MINIMAL -> WidgetKind.CALENDAR_DATE_TYPO
    WidgetCollection.INDUSTRIAL -> WidgetKind.SYSTEM_CPU
    WidgetCollection.RETRO_DIGITAL -> WidgetKind.CLOCK_RETRO_DIGITAL
    WidgetCollection.AMOLED_BLACK -> WidgetKind.ISLAND_DASHBOARD
    WidgetCollection.MONOCHROME -> WidgetKind.MUSIC_WAVEFORM
    WidgetCollection.RED_ACCENT -> WidgetKind.PROD_POMODORO
    WidgetCollection.TRANSPARENT -> WidgetKind.CLOCK_DOT_MATRIX
    WidgetCollection.FUTURISTIC -> WidgetKind.CLOCK_ORBITAL
    WidgetCollection.MATERIAL_YOU -> WidgetKind.BATTERY_RING
}

@Composable
private fun WidgetGalleryCard(
    kind: WidgetKind,
    studio: dev.island.model.WidgetStudioState,
    placed: List<PlacedWidgetItem>,
    hub: WidgetRendererHub,
    previewSnap: WidgetSnapshot,
    dark: Boolean,
    canPin: Boolean,
    onToggleFavorite: (WidgetKind) -> Unit,
    onCustomize: (WidgetKind, Int?) -> Unit,
    onPin: () -> Unit,
) {
    val style = studio.configFor(kind)
    val frame = remember(kind, style, dark, previewSnap) {
        hub.draw(kind, kind.defaultSize.widthDp, kind.defaultSize.heightDp, style, previewSnap, drawChronoTime = true, forceDark = dark).frame
    }
    val placedCount = placed.count { it.kind == kind }
    val isFav = studio.isFavorite(kind)
    RowCard {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .clickable(role = Role.Button) { onCustomize(kind, null) }
                    .padding(PREVIEW_PAD),
                contentAlignment = Alignment.Center,
            ) {
                // Same proportions as on the home screen: 4-column widgets span the tray, 2-column ones half of it.
                val size = kind.defaultSize
                Image(
                    frame.bitmap.asImageBitmap(),
                    contentDescription = "${kind.title} widget preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(if (size.cols <= 2) 0.5f else 1f).aspectRatio(size.widthDp / size.heightDp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(kind.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false))
                        if (placedCount > 0) {
                            Text(" · $placedCount active", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    Text(
                        "${style.collection.label} · ${kind.variants[style.variantIndex]} · ${kind.defaultSize.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(kind.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onToggleFavorite(kind) }) {
                    Icon(
                        if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite ${kind.title}",
                        tint = if (isFav) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StudioActionButton(
                    text = "Customize",
                    onClick = { onCustomize(kind, null) },
                    modifier = Modifier.weight(1f),
                    primary = false,
                    height = 40.dp,
                )
                if (canPin) {
                    StudioActionButton(
                        text = "Add to home",
                        onClick = onPin,
                        modifier = Modifier.weight(1f),
                        primary = true,
                        height = 40.dp,
                    )
                }
            }
        }
    }
}

@Composable
internal fun StudioActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    height: Dp = 38.dp,
    paddingValues: PaddingValues = PaddingValues(horizontal = 16.dp),
) {
    val shape = RoundedCornerShape(50)
    val bg = if (primary) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (primary) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground
    val borderColor = if (primary) Color.Transparent else MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)
    Box(
        modifier
            .height(height)
            .clip(shape)
            .background(bg)
            .then(if (!primary) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(paddingValues),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

package dev.island.ui.screens

import androidx.compose.foundation.selection.selectable
import android.Manifest
import android.appwidget.AppWidgetManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.AppViewModel
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.RowCard
import dev.island.designsystem.section
import dev.island.model.AirQualityStandard
import dev.island.model.DailyClockFormat
import dev.island.model.DailyDateFormat
import dev.island.model.DailyDotDensity
import dev.island.model.DailyTempUnit
import dev.island.model.NothingDailyConfig
import dev.island.model.NothingDailyTheme
import dev.island.model.WidgetBorderStyle
import dev.island.model.WidgetCategory
import dev.island.model.WidgetCollection
import dev.island.model.ThemeMode
import dev.island.model.ThemeResolver
import dev.island.model.WidgetKind
import dev.island.model.WidgetSizePreset
import dev.island.model.WidgetTypographyStyle
import dev.island.widgets.WidgetPalette
import dev.island.widgets.WidgetPinHelper
import dev.island.widgets.WidgetRendererHub
import dev.island.widgets.WidgetSnapshot
import kotlin.math.roundToInt

private val ACCENT_OPTIONS: List<Pair<String, Long?>> = listOf(
    "Auto" to null,
    "Red" to 0xFFD71921L,
    "Orange" to 0xFFFF5A1FL,
    "Cyan" to 0xFF38BDF8L,
    "Green" to 0xFF34C759L,
    "Amber" to 0xFFFFB020L,
)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun WidgetCustomizerScreen(
    vm: AppViewModel,
    kindName: String,
    appWidgetId: Int?,
    onBack: () -> Unit,
    studioVm: WidgetStudioViewModel = hiltViewModel(),
) {
    val baseKind = WidgetKind.byName(kindName) ?: WidgetKind.CLOCK_DOT_MATRIX
    val studio by studioVm.studio.collectAsStateWithLifecycle()
    val kind = remember(baseKind, studio, appWidgetId) {
        if (appWidgetId != null) studio.kindFor(baseKind, appWidgetId) else baseKind
    }
    val categoryKinds = remember(kind.category) { WidgetKind.entries.filter { it.category == kind.category } }
    val liveSnap by studioVm.liveSnapshot.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val reducedMotion = settings?.reducedMotion == true

    LaunchedEffect(kindName, appWidgetId) { studioVm.refreshLive() }

    val context = LocalContext.current
    val dark = ThemeResolver.isDark(settings?.themeMode ?: ThemeMode.SYSTEM, isSystemInDarkTheme())
    val manager = remember { AppWidgetManager.getInstance(context) }
    val canPin = remember { manager.isRequestPinAppWidgetSupported }
    val style = studio.configFor(kind, appWidgetId)
    val isFav = studio.isFavorite(kind)
    // Live by default: what you customise is what the widget will show. "Sample" fills every field for comparison.
    var useLive by remember(kind) { mutableStateOf(true) }

    val sampleSnap = remember { WidgetSnapshot.studioPreview() }
    if (kind == WidgetKind.SMART_STACK) {
        val pin = canPin && appWidgetId == null
        SmartStackScreen(
            style, studio, WidgetSnapshot.preview(liveSnap), dark,
            onEdit = { next -> studioVm.updateStyle(kind, appWidgetId) { next } },
            onBack = onBack,
            action = if (pin) "Add to home" else "Done",
            onConfirm = { if (pin) WidgetPinHelper.requestPin(context, kind) else onBack() },
            onReset = { studioVm.resetStyle(kind, appWidgetId) },
        )
        return
    }
    val rawSnapshot = if (useLive && liveSnap != null) WidgetSnapshot.preview(liveSnap) else sampleSnap
    val dailyCfg = studio.nothingDaily.normalized()
    val snapshot = remember(rawSnapshot, dailyCfg, studio.dailyStepGoal, useLive) {
        if (useLive) {
            rawSnapshot.copy(dailyConfig = dailyCfg)
        } else {
            rawSnapshot.copy(
                dailyConfig = dailyCfg,
                fitness = rawSnapshot.fitness.copy(goal = studio.dailyStepGoal),
            )
        }
    }
    val hub = remember(context) { WidgetRendererHub(context) }
    val rendered = remember(kind, style, snapshot, dark) {
        hub.draw(kind, style.sizePreset.widthDp, style.sizePreset.heightDp, style, snapshot, drawChronoTime = true, forceDark = dark)
    }

    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) studioVm.useDeviceLocation(true)
    }
    val fitLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        studioVm.refreshLive()
    }

    val previewScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = if (reducedMotion) tween(80) else spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "previewScale",
    )

    IslandScreen(
        title = kind.title,
        onBack = onBack,
        actions = {
            IconButton(onClick = { studioVm.toggleFavorite(kind) }) {
                Icon(
                    if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favorite ${kind.title}",
                    tint = if (isFav) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        // Preview stays pinned under the title while the options below scroll, so every change is visible.
        stickyHeader(key = "preview") {
            val palette = remember(style, dark) { WidgetPalette.resolve(context, style, dark) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(top = 6.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (appWidgetId != null) "HOME WIDGET #$appWidgetId"
                        else "${kind.category.label.uppercase()} · ${kind.variants.size} VARIANTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(50))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        listOf("Sample" to false, "Live" to true).forEach { (lbl, liveMode) ->
                            val sel = useLive == liveMode
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (sel) MaterialTheme.colorScheme.onBackground else Color.Transparent)
                                    .clickable(role = Role.Button) { useLive = liveMode }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    lbl.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (style.collection == WidgetCollection.TRANSPARENT ||
                                style.transparency > 0.05f ||
                                (kind == WidgetKind.NOTHING_DAILY && (dailyCfg.theme == NothingDailyTheme.TRANSPARENT || dailyCfg.backgroundOpacity < 0.99f))
                            ) Color(0xFF28362E)
                            else MaterialTheme.colorScheme.background,
                        )
                        .padding(vertical = 14.dp, horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Capped height so tall sizes (4x3, 4x4) still leave room for the options while pinned.
                    val displayScale = minOf(1f, 304f / style.sizePreset.widthDp, 196f / style.sizePreset.heightDp)
                    val targetW = (style.sizePreset.widthDp * displayScale).dp
                    val targetH = (style.sizePreset.heightDp * displayScale).dp
                    AnimatedContent(
                        targetState = rendered.frame.bitmap,
                        transitionSpec = {
                            val ms = if (reducedMotion) 60 else 180
                            fadeIn(tween(ms)) togetherWith fadeOut(tween(ms))
                        },
                        label = "widgetPreview",
                    ) { bmp ->
                        Image(
                            bmp.asImageBitmap(),
                            contentDescription = "${kind.title} preview",
                            modifier = Modifier.size(targetW, targetH).scale(previewScale),
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (kind == WidgetKind.NOTHING_DAILY) {
                            "${dailyCfg.theme.label} · ${dailyCfg.aqiStandard.label} · ${dailyCfg.tempUnit.symbol}"
                        } else {
                            "${style.collection.label} · ${kind.variants[style.variantIndex]}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(palette.bg)).border(0.75.dp, MaterialTheme.colorScheme.outline, CircleShape))
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(palette.accent)))
                        Spacer(Modifier.width(4.dp))
                        Text(style.sizePreset.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }

        // Actions: Add to Home Screen & Reset
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (canPin && appWidgetId == null) {
                    StudioActionButton(
                        text = "Add to home",
                        onClick = { WidgetPinHelper.requestPin(context, kind) },
                        modifier = Modifier.weight(1.1f),
                        primary = true,
                        height = 42.dp,
                    )
                }
                StudioActionButton(
                    text = if (kind == WidgetKind.NOTHING_DAILY) "Restore default" else "Reset",
                    onClick = {
                        if (kind == WidgetKind.NOTHING_DAILY) studioVm.restoreNothingDailyDefaults(appWidgetId)
                        else studioVm.resetStyle(kind, appWidgetId)
                    },
                    modifier = if (canPin && appWidgetId == null) Modifier.weight(1f) else Modifier.fillMaxWidth(),
                    primary = false,
                    height = 42.dp,
                )
            }
        }

        item { AddToStackButton(kind, studio, studioVm) }

        if (appWidgetId != null && categoryKinds.size > 1) {
            section("${kind.category.label} style")
            item {
                ChipRow(
                    items = categoryKinds.map { it to it.title },
                    selected = kind,
                    onSelect = { nextKind -> studioVm.switchInstanceKind(appWidgetId, nextKind) },
                )
            }
        }

        if (kind == WidgetKind.NOTHING_DAILY) {
            section("Size & theme")
            item {
                RowCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        CustomizerGroupLabel("WIDGET SIZE PREVIEW")
                        SegmentedRow(
                            items = WidgetSizePreset.entries.map { it to it.label.uppercase() },
                            selected = style.sizePreset,
                            onSelect = { sz -> studioVm.updateStyle(kind, appWidgetId) { it.copy(sizePreset = sz) } },
                        )
                        CustomizerGroupLabel("THEME")
                        ChipRow(
                            items = NothingDailyTheme.entries.map { it to it.label },
                            selected = dailyCfg.theme,
                            onSelect = { th -> studioVm.updateNothingDaily { it.copy(theme = th) } },
                        )
                        Text(
                            dailyCfg.theme.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            section("Clock, date & dot matrix")
            item {
                RowCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        CustomizerGroupLabel("CLOCK FORMAT")
                        SegmentedRow(
                            items = DailyClockFormat.entries.map { it to it.label },
                            selected = dailyCfg.clockFormat,
                            onSelect = { fmt -> studioVm.updateNothingDaily { it.copy(clockFormat = fmt) } },
                        )
                        CustomizerGroupLabel("DATE FORMAT")
                        ChipRow(
                            items = DailyDateFormat.entries.map { it to it.label },
                            selected = dailyCfg.dateFormat,
                            onSelect = { df -> studioVm.updateNothingDaily { it.copy(dateFormat = df) } },
                        )
                        CustomizerGroupLabel("CLOCK TYPOGRAPHY")
                        SegmentedRow(
                            items = listOf(
                                WidgetTypographyStyle.DOT_MATRIX to "Dot",
                                WidgetTypographyStyle.SANS_CLEAN to "Sans",
                                WidgetTypographyStyle.MONO_TECH to "Mono",
                            ),
                            selected = style.typography,
                            onSelect = { tp -> studioVm.updateStyle(kind, appWidgetId) { it.copy(typography = tp) } },
                        )
                        CustomizerGroupLabel("DOT-MATRIX DENSITY")
                        SegmentedRow(
                            items = DailyDotDensity.entries.map { it to it.label },
                            selected = dailyCfg.dotDensity,
                            onSelect = { dd -> studioVm.updateNothingDaily { it.copy(dotDensity = dd) } },
                        )
                    }
                }
            }

            section("Weather & air quality")
            item {
                RowCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        CustomizerGroupLabel("TEMPERATURE UNIT")
                        SegmentedRow(
                            items = DailyTempUnit.entries.map { it to "${it.label} (${it.symbol})" },
                            selected = dailyCfg.tempUnit,
                            onSelect = { unit -> studioVm.updateNothingDaily { it.copy(tempUnit = unit) } },
                        )
                        CustomizerGroupLabel("AQI STANDARD")
                        SegmentedRow(
                            items = AirQualityStandard.entries.map { it to it.label },
                            selected = dailyCfg.aqiStandard,
                            onSelect = { std -> studioVm.updateNothingDaily { it.copy(aqiStandard = std) } },
                        )
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("Show city name", style = MaterialTheme.typography.titleSmall)
                                Text("Displayed only inside Weather section", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = dailyCfg.showCityName,
                                onCheckedChange = { show -> studioVm.updateNothingDaily { it.copy(showCityName = show) } },
                            )
                        }
                    }
                }
            }

            section("Location")
            item {
                WeatherConfigCard(
                    studioVm = studioVm,
                    currentCity = studio.weatherCity,
                    useDevice = studio.useDeviceLocation,
                    onRequestLocation = { locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                )
            }

            item { WeatherSyncCard() }

            section("Daily steps & surface")
            item {
                RowCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Daily step goal", style = MaterialTheme.typography.titleSmall)
                            Text("${studio.dailyStepGoal} steps", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5000, 8000, 10000, 12000).forEach { goal ->
                                StudioActionButton(
                                    text = "${goal / 1000}k",
                                    onClick = { studioVm.setStepGoal(goal) },
                                    modifier = Modifier.weight(1f),
                                    primary = studio.dailyStepGoal == goal,
                                    height = 36.dp,
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioActionButton("-1,000", onClick = { studioVm.setStepGoal(studio.dailyStepGoal - 1000) }, modifier = Modifier.weight(1f), primary = false, height = 36.dp)
                            StudioActionButton("+1,000", onClick = { studioVm.setStepGoal(studio.dailyStepGoal + 1000) }, modifier = Modifier.weight(1f), primary = false, height = 36.dp)
                            StudioActionButton("Sensor", onClick = { fitLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }, modifier = Modifier.weight(1f), primary = false, height = 36.dp)
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            CustomizerGroupLabel("BACKGROUND OPACITY")
                            Text("${(dailyCfg.backgroundOpacity * 100f).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        }
                        val opState = remember(appWidgetId) { SliderState(dailyCfg.backgroundOpacity, 0, 0.15f..1.0f) }
                        LaunchedEffect(dailyCfg.backgroundOpacity) {
                            if (kotlin.math.abs(opState.value - dailyCfg.backgroundOpacity) > 0.01f) opState.value = dailyCfg.backgroundOpacity
                        }
                        Slider(
                            state = opState,
                            onValueChange = { op ->
                                opState.value = op
                                studioVm.updateNothingDaily { it.copy(backgroundOpacity = op) }
                            },
                        )

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            CustomizerGroupLabel("CORNER RADIUS")
                            Text("${dailyCfg.cornerRadiusDp.roundToInt()} dp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        }
                        val radState = remember(appWidgetId) { SliderState(dailyCfg.cornerRadiusDp, 0, 12f..32f) }
                        LaunchedEffect(dailyCfg.cornerRadiusDp) {
                            if (kotlin.math.abs(radState.value - dailyCfg.cornerRadiusDp) > 0.2f) radState.value = dailyCfg.cornerRadiusDp
                        }
                        Slider(
                            state = radState,
                            onValueChange = { cr ->
                                radState.value = cr
                                studioVm.updateNothingDaily { it.copy(cornerRadiusDp = cr) }
                            },
                        )

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StudioActionButton(
                                text = "Restore default",
                                onClick = { studioVm.restoreNothingDailyDefaults(appWidgetId) },
                                modifier = Modifier.weight(1f),
                                primary = false,
                                height = 40.dp,
                            )
                            StudioActionButton(
                                text = "Save configuration",
                                onClick = onBack,
                                modifier = Modifier.weight(1.2f),
                                primary = true,
                                height = 40.dp,
                            )
                        }
                    }
                }
            }
        } else {
        // Layout Variants
        section("Layout variant")
        item {
            ChipRow(
                items = kind.variants.mapIndexed { idx, name -> idx to name },
                selected = style.variantIndex,
                onSelect = { idx -> studioVm.updateStyle(kind, appWidgetId) { it.copy(variantIndex = idx) } },
            )
        }

        // Design Collection
        section("Design collection")
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ChipRow(
                    items = WidgetCollection.entries.map { it to it.label },
                    selected = style.collection,
                    onSelect = { col -> studioVm.updateStyle(kind, appWidgetId) { it.copy(collection = col) } },
                )
                Text(
                    style.collection.tagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        // Size, Typography & Border inside one balanced card (zero horizontal clipping)
        section("Size & framing")
        item {
            RowCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CustomizerGroupLabel("WIDGET SIZE")
                    SegmentedRow(
                        items = WidgetSizePreset.entries.map { it to it.label },
                        selected = style.sizePreset,
                        onSelect = { sz -> studioVm.updateStyle(kind, appWidgetId) { it.copy(sizePreset = sz) } },
                    )
                    CustomizerGroupLabel("TYPOGRAPHY")
                    SegmentedRow(
                        items = listOf(
                            WidgetTypographyStyle.DOT_MATRIX to "Dot",
                            WidgetTypographyStyle.SANS_CLEAN to "Sans",
                            WidgetTypographyStyle.MONO_TECH to "Mono",
                        ),
                        selected = style.typography,
                        onSelect = { tp -> studioVm.updateStyle(kind, appWidgetId) { it.copy(typography = tp) } },
                    )
                    CustomizerGroupLabel("BORDER")
                    SegmentedRow(
                        items = listOf(
                            WidgetBorderStyle.NONE to "None",
                            WidgetBorderStyle.HAIRLINE to "Line",
                            WidgetBorderStyle.DASHED_TECH to "Tech",
                            WidgetBorderStyle.DOUBLE_FRAME to "Frame",
                        ),
                        selected = style.border,
                        onSelect = { b -> studioVm.updateStyle(kind, appWidgetId) { it.copy(border = b) } },
                    )
                }
            }
        }

        // Accent & Transparency
        section("Accent & transparency")
        item {
            RowCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CustomizerGroupLabel("ACCENT COLOR")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val defaultCol = Color(WidgetPalette.resolve(context, style.copy(accentArgb = null), dark).accent)
                        ACCENT_OPTIONS.forEach { (label, argb) ->
                            val selected = style.accentArgb == argb
                            val swatch = argb?.let { Color(it) } ?: defaultCol
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Button) {
                                        studioVm.updateStyle(kind, appWidgetId) { it.copy(accentArgb = argb) }
                                    }
                                    .padding(vertical = 6.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            if (selected) 2.5.dp else 1.dp,
                                            if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
                                            CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CustomizerGroupLabel("BACKGROUND TRANSPARENCY")
                            Text(
                                "${(style.transparency * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        val sliderState = remember(kind, appWidgetId) {
                            SliderState(style.transparency, 0, 0f..0.85f)
                        }
                        LaunchedEffect(style.transparency) {
                            if (kotlin.math.abs(sliderState.value - style.transparency) > 0.01f) {
                                sliderState.value = style.transparency
                            }
                        }
                        val sliderColors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.secondary,
                            activeTrackColor = MaterialTheme.colorScheme.secondary,
                            inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                        )
                        Slider(
                            state = sliderState,
                            onValueChange = { t ->
                                sliderState.value = t
                                studioVm.updateStyle(kind, appWidgetId) { it.copy(transparency = t) }
                            },
                            colors = sliderColors,
                            thumb = {
                                Box(
                                    Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondary)
                                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                                )
                            },
                            track = { state ->
                                SliderDefaults.Track(
                                    sliderState = state,
                                    modifier = Modifier.height(4.dp),
                                    thumbTrackGapSize = 0.dp,
                                    drawStopIndicator = null,
                                    colors = sliderColors,
                                )
                            },
                        )
                    }
                }
            }
        }

        // Context-specific configuration sections
        if (kind == WidgetKind.SMART_CONTEXT) {
            section("Smart context priority & sources")
            item {
                val ordered = (studio.smartConfig.priorityOrder + dev.island.model.SmartSource.entries).distinct()
                RowCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ordered.forEachIndexed { idx, src ->
                            val enabled = src in studio.smartConfig.enabledSources
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${idx + 1}.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp))
                                Text(src.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = { studioVm.moveSmartSource(src, -1) }, enabled = idx > 0) {
                                    Icon(Icons.Default.ArrowUpward, "Move up", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { studioVm.moveSmartSource(src, 1) }, enabled = idx < ordered.lastIndex) {
                                    Icon(Icons.Default.ArrowDownward, "Move down", modifier = Modifier.size(18.dp))
                                }
                                Switch(checked = enabled, onCheckedChange = { studioVm.toggleSmartSource(src) })
                            }
                        }
                    }
                }
            }
        }

        if (kind.category == WidgetCategory.WEATHER || kind == WidgetKind.SMART_CONTEXT) {
            section("Weather location")
            item {
                WeatherConfigCard(
                    studioVm = studioVm,
                    currentCity = studio.weatherCity,
                    useDevice = studio.useDeviceLocation,
                    onRequestLocation = { locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                )
            }
            item { WeatherSyncCard() }
        }

        if (kind == WidgetKind.PROD_HABITS) {
            section("Daily habits")
            item { HabitsConfigCard(studioVm) }
        }

        if (kind != WidgetKind.NOTHING_DAILY && kind.category == WidgetCategory.FITNESS) {
            section("Fitness goal & sensor")
            item {
                RowCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Daily step goal: ${studio.dailyStepGoal} steps", style = MaterialTheme.typography.titleSmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5000, 8000, 10000, 12000).forEach { goal ->
                                StudioActionButton(
                                    text = "${goal / 1000}k",
                                    onClick = { studioVm.setStepGoal(goal) },
                                    modifier = Modifier.weight(1f),
                                    primary = studio.dailyStepGoal == goal,
                                    height = 38.dp,
                                )
                            }
                        }
                        StudioActionButton(
                            text = "Allow activity sensor",
                            onClick = { fitLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
                            modifier = Modifier.fillMaxWidth(),
                            primary = false,
                            height = 38.dp,
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun CustomizerGroupLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun <T> SegmentedRow(
    items: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        items.forEach { (value, label) ->
            val active = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (active) MaterialTheme.colorScheme.onBackground else Color.Transparent)
                    .clickable(role = Role.Button) { onSelect(value) }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun <T> ChipRow(
    items: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (value, label) ->
            val active = value == selected
            Box(
                Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .then(
                        if (!active) Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f), RoundedCornerShape(50))
                        else Modifier,
                    )
                    .selectable(selected = active, role = Role.RadioButton) { onSelect(value) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun WeatherConfigCard(
    studioVm: WidgetStudioViewModel,
    currentCity: String,
    useDevice: Boolean,
    onRequestLocation: () -> Unit,
) {
    val results by studioVm.cityResults.collectAsStateWithLifecycle()
    val busy by studioVm.weatherBusy.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    RowCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(if (useDevice) "Using device location" else currentCity.ifBlank { "No city selected" }, style = MaterialTheme.typography.titleSmall)
                    Text("Forecast and air quality from Open-Meteo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { studioVm.refreshWeatherNow() }, enabled = !busy) {
                    Icon(Icons.Default.Refresh, "Refresh weather")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioActionButton(
                    text = "Use GPS / Network",
                    onClick = { onRequestLocation() },
                    primary = useDevice,
                    height = 38.dp,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; studioVm.searchCities(it) },
                    label = { Text("Search city") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
            results.forEach { match ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { studioVm.selectCity(match); query = "" }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(match.displayName, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun HabitsConfigCard(studioVm: WidgetStudioViewModel) {
    val habits by studioVm.habits.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    RowCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("New habit") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    if (text.isNotBlank()) { studioVm.addHabit(text); text = "" }
                }) {
                    Icon(Icons.Default.Add, "Add habit")
                }
            }
            habits?.items.orEmpty().forEach { item ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = item.doneToday, onCheckedChange = { studioVm.toggleHabit(item.id) })
                    Spacer(Modifier.width(10.dp))
                    Text(item.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { studioVm.deleteHabit(item.id) }) {
                        Icon(Icons.Default.Delete, "Delete habit", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

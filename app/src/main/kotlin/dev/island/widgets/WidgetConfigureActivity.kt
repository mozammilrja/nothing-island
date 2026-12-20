package dev.island.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.EntryPointAccessors
import dev.island.designsystem.IslandTheme
import dev.island.designsystem.PillButton
import dev.island.ui.screens.ChipRow
import dev.island.ui.screens.SmartStackScreen
import dev.island.model.AirQualityStandard
import dev.island.model.DailyClockFormat
import dev.island.model.DailyTempUnit
import dev.island.model.NothingDailyConfig
import dev.island.model.NothingDailyTheme
import dev.island.model.ThemeMode
import dev.island.model.WidgetSizePreset
import dev.island.model.ThemeResolver
import dev.island.model.WidgetCategory
import dev.island.model.WidgetCollection
import dev.island.model.WidgetKind
import dev.island.model.WidgetStudioState
import dev.island.model.WidgetStyleConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Stages a specific [WidgetKind] when pinning from Widget Studio so the category provider applies it directly. */
object WidgetPinHelper {
    private const val PREFS = "widget_pin"
    private const val KEY_KIND = "pending_kind"
    private const val KEY_TS = "pending_ts"
    private const val TTL_MS = 25_000L

    fun requestPin(context: Context, kind: WidgetKind) {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_KIND, kind.name)
            .putLong(KEY_TS, System.currentTimeMillis())
            .apply()
        val callbackIntent = Intent(context, WidgetPinReceiver::class.java)
            .putExtra(WidgetPinReceiver.EXTRA_WIDGET_KIND, kind.name)
        val flags = if (Build.VERSION.SDK_INT >= 31) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val callback = PendingIntent.getBroadcast(context, kind.ordinal + 500, callbackIntent, flags)
        manager.requestPinAppWidget(ComponentName(context, WidgetProviderRegistry.providerClass(kind)), null, callback)
    }

    fun consumeRecentIfMatches(context: Context, category: WidgetCategory): WidgetKind? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val name = prefs.getString(KEY_KIND, null) ?: return null
        val ts = prefs.getLong(KEY_TS, 0L)
        if (System.currentTimeMillis() - ts > TTL_MS) return null
        val kind = WidgetKind.byName(name)?.takeIf { it.category == category } ?: return null
        prefs.edit().remove(KEY_KIND).remove(KEY_TS).apply()
        return kind
    }
}

class WidgetPinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val kind = WidgetKind.byName(intent.getStringExtra(EXTRA_WIDGET_KIND)) ?: return
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val d = EntryPointAccessors.fromApplication(context.applicationContext, WidgetDeps::class.java)
                val studio = d.widgetRepo().currentStudio()
                val existing = studio.instanceOverrides[appWidgetId.toString()]?.kindName
                if (existing == null) {
                    d.widgetRepo().setInstanceOverride(appWidgetId, kind, studio.configFor(kind).copy(stack = null))
                    WidgetUpdater.pushSingleWidget(context, kind.category, appWidgetId)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_WIDGET_KIND = "widget_kind"
    }
}

/**
 * Category widget configuration & style picker shown when placing or reconfiguring a category widget
 * from the system launcher picker (e.g. Music -> choose Album Artwork, Vinyl, Waveform, Compact, or Timeline).
 */
class WidgetConfigureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        enableEdgeToEdge()

        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val d = EntryPointAccessors.fromApplication(applicationContext, WidgetDeps::class.java)
        val manager = AppWidgetManager.getInstance(this)
        val category = WidgetProviderRegistry.categoryFor(manager.getAppWidgetInfo(appWidgetId)?.provider?.className)
            ?: WidgetCategory.CLOCK

        val staged = WidgetPinHelper.consumeRecentIfMatches(this, category)
        if (staged != null) {
            lifecycleScope.launch {
                val cfg = d.widgetRepo().currentStudio().configFor(staged)
                d.widgetRepo().setInstanceOverride(appWidgetId, staged, cfg.copy(stack = null))
                WidgetUpdater.pushSingleWidget(this@WidgetConfigureActivity, category, appWidgetId)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                finish()
            }
            return
        }

        setContent {
            val settings by d.settingsRepo().settings.collectAsStateWithLifecycle(initialValue = null)
            val saved by d.widgetRepo().studio.collectAsStateWithLifecycle(initialValue = null)
            val studio = saved ?: return@setContent
            val s = settings
            val dark = ThemeResolver.isDark(s?.themeMode ?: ThemeMode.SYSTEM, isSystemInDarkTheme())
            val view = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }

            IslandTheme(s?.themeMode ?: ThemeMode.SYSTEM, s?.customAccent ?: 0xFFD71921L) {
                val bg = MaterialTheme.colorScheme.background
                SideEffect { window.setBackgroundDrawable(ColorDrawable(bg.toArgb())) }
                Surface(color = bg, contentColor = MaterialTheme.colorScheme.onBackground) {
                    CategoryConfigureScreen(
                        category = category,
                        appWidgetId = appWidgetId,
                        studio = studio,
                        dark = dark,
                        onCancel = { finish() },
                        onConfirm = { chosenKind, chosenStyle, chosenDaily ->
                            lifecycleScope.launch {
                                if (chosenDaily != null) {
                                    d.widgetRepo().updateStudio { st ->
                                        st.copy(nothingDaily = chosenDaily.normalized())
                                    }
                                }
                                if (chosenKind == WidgetKind.SMART_STACK) {
                                    d.widgetRepo().updateStudio { state ->
                                        state.withInstanceConfig(chosenKind, appWidgetId) { chosenStyle }
                                    }
                                } else {
                                    d.widgetRepo().updateKindConfig(chosenKind) { chosenStyle }
                                    d.widgetRepo().setInstanceOverride(appWidgetId, chosenKind, chosenStyle)
                                }
                                WidgetUpdater.pushSingleWidget(this@WidgetConfigureActivity, category, appWidgetId)
                                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                                finish()
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryConfigureScreen(
    category: WidgetCategory,
    appWidgetId: Int,
    studio: WidgetStudioState,
    dark: Boolean,
    onCancel: () -> Unit,
    onConfirm: (WidgetKind, WidgetStyleConfig, NothingDailyConfig?) -> Unit,
) {
    val context = LocalContext.current
    val kinds = remember(category) { WidgetKind.entries.filter { it.category == category } }
    val defaultKind = remember(category) { WidgetProviderRegistry.defaultKind(category) }
    var selectedKind by remember(appWidgetId) { mutableStateOf(studio.kindFor(defaultKind, appWidgetId)) }
    var style by remember(appWidgetId) { mutableStateOf(studio.configFor(selectedKind, appWidgetId)) }
    var dailyCfg by remember(appWidgetId) { mutableStateOf(studio.nothingDaily.normalized()) }
    var syncedInitial by remember(appWidgetId) { mutableStateOf(false) }

    LaunchedEffect(studio, appWidgetId) {
        if (!syncedInitial) {
            val k = studio.kindFor(defaultKind, appWidgetId)
            selectedKind = k
            style = studio.configFor(k, appWidgetId)
            dailyCfg = studio.nothingDaily.normalized()
            syncedInitial = true
        }
    }

    val hub = remember(context) { WidgetRendererHub(context) }
    val rawPreviewSnap = remember { WidgetSnapshot.studioPreview() }
    val previewSnap = remember(rawPreviewSnap, dailyCfg) { rawPreviewSnap.copy(dailyConfig = dailyCfg) }
    val visibleVariantIds = remember(selectedKind, style.sizePreset) { selectedKind.layoutVariants(style.sizePreset) }

    if (selectedKind == WidgetKind.SMART_STACK) {
        SmartStackScreen(
            style, studio, previewSnap, dark, onEdit = { style = it }, onBack = onCancel,
            action = if (studio.instanceOverrides.containsKey(appWidgetId.toString())) "Save stack" else "Place stack",
            onConfirm = { onConfirm(selectedKind, style, null) },
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${category.label} Widgets", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (kinds.size == 1) "Configure style before placing on your home screen"
                    else "${kinds.size} styles in ${category.label} — choose one to place",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Cancel")
            }
        }

        // Large live preview of selected style
        val heroBitmap = remember(selectedKind, style, previewSnap, dark) {
            hub.draw(selectedKind, style.sizePreset.widthDp, style.sizePreset.heightDp, style, previewSnap, drawChronoTime = true, forceDark = dark).frame.bitmap
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    if (selectedKind == WidgetKind.NOTHING_DAILY && dailyCfg.theme == NothingDailyTheme.TRANSPARENT) {
                        androidx.compose.ui.graphics.Color(0xFF28362E)
                    } else MaterialTheme.colorScheme.surfaceContainer,
                )
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            val scale = minOf(0.88f, 290f / style.sizePreset.widthDp, 220f / style.sizePreset.heightDp)
            Image(
                heroBitmap.asImageBitmap(),
                contentDescription = "${selectedKind.title} preview",
                modifier = Modifier.size((style.sizePreset.widthDp * scale).dp, (style.sizePreset.heightDp * scale).dp),
            )
        }

        if (selectedKind == WidgetKind.NOTHING_DAILY) {
            ChipRow(
                items = WidgetSizePreset.entries.map { it to it.label.uppercase() },
                selected = style.sizePreset,
                onSelect = { sz -> style = style.copy(sizePreset = sz) },
            )
            ChipRow(
                items = NothingDailyTheme.entries.map { it to it.label },
                selected = dailyCfg.theme,
                onSelect = { th -> dailyCfg = dailyCfg.copy(theme = th) },
            )
            ChipRow(
                items = AirQualityStandard.entries.map { it to it.label },
                selected = dailyCfg.aqiStandard,
                onSelect = { std -> dailyCfg = dailyCfg.copy(aqiStandard = std) },
            )
            ChipRow(
                items = DailyTempUnit.entries.map { it to "${it.label} (${it.symbol})" },
                selected = dailyCfg.tempUnit,
                onSelect = { u -> dailyCfg = dailyCfg.copy(tempUnit = u) },
            )
            ChipRow(
                items = DailyClockFormat.entries.map { it to it.label },
                selected = dailyCfg.clockFormat,
                onSelect = { cf -> dailyCfg = dailyCfg.copy(clockFormat = cf) },
            )
        } else {
            // Collection & variant quick chips
            if (visibleVariantIds.size > 1) {
                ChipRow(
                    items = visibleVariantIds.map { it to selectedKind.variants[it] },
                    selected = style.variantIndex.takeIf { it in visibleVariantIds } ?: visibleVariantIds.first(),
                    onSelect = { idx -> style = style.copy(variantIndex = idx) },
                )
            }
            ChipRow(
                items = WidgetCollection.entries.map { it to it.label },
                selected = style.collection,
                onSelect = { col -> style = style.copy(collection = col) },
            )
        }

        // Category style cards list
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(kinds, key = { it.name }) { kind ->
                val isSelected = kind == selectedKind
                val itemStyle = if (isSelected) style else studio.configFor(kind)
                val bmp = remember(kind, itemStyle, dark) {
                    hub.draw(kind, kind.defaultSize.widthDp, kind.defaultSize.heightDp, itemStyle, previewSnap, drawChronoTime = true, forceDark = dark).frame.bitmap
                }
                val scale = minOf(0.45f, 132f / kind.defaultSize.widthDp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(
                            if (isSelected) 1.5.dp else 1.dp,
                            if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                            RoundedCornerShape(18.dp),
                        )
                        .clickable(role = Role.Button) {
                            selectedKind = kind
                            style = studio.configFor(kind)
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        bmp.asImageBitmap(),
                        contentDescription = kind.title,
                        modifier = Modifier.size((kind.defaultSize.widthDp * scale).dp, (kind.defaultSize.heightDp * scale).dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(kind.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            kind.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        PillButton(
            text = "Place ${selectedKind.title}",
            onClick = { onConfirm(selectedKind, style, if (selectedKind == WidgetKind.NOTHING_DAILY) dailyCfg else null) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

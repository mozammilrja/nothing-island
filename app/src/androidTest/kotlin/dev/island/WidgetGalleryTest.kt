package dev.island

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.island.integrations.FitnessProvider
import dev.island.integrations.WeatherProvider
import dev.island.model.AirQualityStandard
import dev.island.model.DailyClockFormat
import dev.island.model.DailyDotDensity
import dev.island.model.DailyTempUnit
import dev.island.model.IslandMode
import dev.island.model.IslandUiState
import dev.island.model.NothingDailyConfig
import dev.island.model.NothingDailyTheme
import dev.island.model.SmartSource
import dev.island.model.SmartWidgetConfig
import dev.island.model.WidgetCollection
import dev.island.model.WidgetKind
import dev.island.model.WidgetSizePreset
import dev.island.model.WidgetStyleConfig
import dev.island.widgets.WidgetRendererHub
import dev.island.widgets.NothingWeatherReading
import dev.island.widgets.WidgetPalette
import dev.island.widgets.WidgetSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Generates and verifies screenshots across all 40 widgets, variants, 11 collections,
 * light/dark/AMOLED/transparent themes, sizes, densities, font scales, and empty states.
 */
@RunWith(AndroidJUnit4::class)
class WidgetGalleryTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun everyCollectionFollowsLightAndDarkWithReadableText() {
        for (collection in WidgetCollection.entries) {
            val style = WidgetStyleConfig(collection = collection)
            val light = WidgetPalette.resolve(ctx, style, false)
            val dark = WidgetPalette.resolve(ctx, style, true)
            assertTrue(collection.name, !light.dark && dark.dark)
            assertTrue(collection.name, Color.luminance(light.bg) > Color.luminance(light.fg))
            assertTrue(collection.name, Color.luminance(dark.bg) < Color.luminance(dark.fg))
        }
    }

    @Test
    fun renderAndVerifyWidgetGallery() {
        val root = File(ctx.filesDir, "widget_gallery").apply { deleteRecursively(); mkdirs() }
        val manifest = StringBuilder("group\tname\tdescription\tissues\n")
        val failures = mutableListOf<String>()
        val sample = WidgetSnapshot.studioPreview()

        fun renderAndCheck(
            group: String,
            name: String,
            desc: String,
            kind: WidgetKind,
            style: WidgetStyleConfig,
            snap: WidgetSnapshot = sample,
            dark: Boolean = true,
            dpi: Int = 420,
            fontScale: Float = 1.0f,
            wallpaperBg: Boolean = false,
        ) {
            val cfg = Configuration(ctx.resources.configuration).apply {
                densityDpi = dpi
                this.fontScale = fontScale
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            val pctx = ctx.createConfigurationContext(cfg)
            val hub = WidgetRendererHub(pctx)
            val w = style.sizePreset.widthDp
            val h = style.sizePreset.heightDp
            val res = hub.draw(kind, w, h, style, snap, drawChronoTime = true, forceDark = dark)
            val bmp = res.frame.bitmap
            val outBmp = if (wallpaperBg) {
                Bitmap.createBitmap(bmp.width + 24, bmp.height + 24, Bitmap.Config.ARGB_8888).also { bg ->
                    val c = Canvas(bg)
                    c.drawColor(0xFF3E5246.toInt())
                    c.drawBitmap(bmp, 12f, 12f, null)
                }
            } else bmp

            val issues = mutableListOf<String>()
            if (bmp.width < 40 || bmp.height < 40) issues += "bitmap too small (${bmp.width}x${bmp.height})"
            // Verify hit targets stay inside bounds and do not overlap one another.
            val hits = res.frame.hits
            for (hit in hits) {
                if (hit.rect.left < -0.5f || hit.rect.top < -0.5f || hit.rect.right > w + 0.5f || hit.rect.bottom > h + 0.5f) {
                    issues += "hit ${hit.id} out of bounds ${hit.rect}"
                }
                if (hit.rect.width() <= 0f || hit.rect.height() <= 0f) {
                    issues += "empty hit ${hit.id}"
                }
            }
            val buttons = hits.filter { it.id != "open" }
            for (i in buttons.indices) {
                for (j in i + 1 until buttons.size) {
                    val a = buttons[i].rect
                    val b = buttons[j].rect
                    val inter = RectF()
                    if (inter.setIntersect(a, b) && inter.width() > 2f && inter.height() > 2f) {
                        issues += "overlapping buttons ${buttons[i].id} & ${buttons[j].id}"
                    }
                }
            }

            val dir = File(root, group).apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { outBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (outBmp !== bmp) outBmp.recycle()
            bmp.recycle()
            manifest.append("$group\t$name\t$desc\t${issues.joinToString("; ")}\n")
            if (issues.isNotEmpty()) failures += "$group/$name: ${issues.joinToString("; ")}"
        }

        // 1. All 40 widgets in Dark & Light
        for (kind in WidgetKind.entries) {
            val baseStyle = WidgetStyleConfig(collection = kind.defaultCollection, sizePreset = kind.defaultSize)
            renderAndCheck("all_dark", kind.name.lowercase(), "${kind.title} (dark)", kind, baseStyle, dark = true)
            renderAndCheck("all_light", kind.name.lowercase(), "${kind.title} (light)", kind, baseStyle, dark = false)
        }

        // 2. All 4 variants for key representative widgets from each category
        val variantKinds = listOf(
            WidgetKind.CLOCK_DOT_MATRIX,
            WidgetKind.CLOCK_ANALOG_DIAL,
            WidgetKind.CLOCK_RETRO_DIGITAL,
            WidgetKind.WEATHER_DOT_ICON,
            WidgetKind.WEATHER_HOURLY_GRAPH,
            WidgetKind.BATTERY_RING,
            WidgetKind.BATTERY_LED_METER,
            WidgetKind.MUSIC_ARTWORK,
            WidgetKind.CALENDAR_MONTH,
            WidgetKind.SYSTEM_CPU,
            WidgetKind.SYSTEM_RAM,
            WidgetKind.PROD_POMODORO,
            WidgetKind.FITNESS_RINGS,
            WidgetKind.SMART_CONTEXT,
        )
        for (kind in variantKinds) {
            kind.variants.forEachIndexed { idx, vName ->
                val st = WidgetStyleConfig(collection = kind.defaultCollection, variantIndex = idx, sizePreset = kind.defaultSize)
                renderAndCheck("variants", "${kind.name.lowercase()}_v$idx", "${kind.title}: $vName", kind, st, dark = true)
            }
        }

        // 3. All 11 design collections
        for (col in WidgetCollection.entries) {
            val st = WidgetStyleConfig(
                collection = col,
                sizePreset = WidgetSizePreset.WIDE_4X2,
                transparency = if (col == WidgetCollection.TRANSPARENT) 0.35f else 0f,
            )
            renderAndCheck(
                "collections",
                col.name.lowercase(),
                col.label,
                WidgetKind.CLOCK_DOT_MATRIX,
                st,
                dark = true,
                wallpaperBg = col == WidgetCollection.TRANSPARENT,
            )
        }

        // 4. All 5 widget sizes (resizing & launcher grids) + multi-size coverage for music, prod, island
        for (sz in WidgetSizePreset.entries) {
            val st = WidgetStyleConfig(collection = WidgetCollection.NOTHING_CLASSIC, sizePreset = sz)
            renderAndCheck("sizes", "music_${sz.name.lowercase()}", "Music ${sz.label}", WidgetKind.MUSIC_ARTWORK, st)
            renderAndCheck("sizes", "clock_${sz.name.lowercase()}", "Clock ${sz.label}", WidgetKind.CLOCK_DOT_MATRIX, st)
        }
        renderAndCheck(
            "sizes",
            "clock_date_badge_compact_2x1",
            "Clock Date Badge 2x1",
            WidgetKind.CLOCK_DOT_MATRIX,
            WidgetStyleConfig(collection = WidgetCollection.NOTHING_CLASSIC, variantIndex = 3, sizePreset = WidgetSizePreset.COMPACT_2X1),
        )
        val extraSizes = listOf(
            WidgetSizePreset.SQUARE_2X2,
            WidgetSizePreset.WIDE_4X1,
            WidgetSizePreset.WIDE_4X2,
            WidgetSizePreset.LARGE_4X3,
        )
        for (sz in extraSizes) {
            val st = WidgetStyleConfig(collection = WidgetCollection.NOTHING_CLASSIC, sizePreset = sz)
            renderAndCheck("sizes", "music_vinyl_${sz.name.lowercase()}", "Music Vinyl ${sz.label}", WidgetKind.MUSIC_VINYL, st)
            renderAndCheck("sizes", "music_timeline_${sz.name.lowercase()}", "Music Timeline ${sz.label}", WidgetKind.MUSIC_TIMELINE, st)
            renderAndCheck("sizes", "prod_focus_${sz.name.lowercase()}", "Focus ${sz.label}", WidgetKind.PROD_FOCUS, st)
            renderAndCheck("sizes", "island_presets_${sz.name.lowercase()}", "Island Presets ${sz.label}", WidgetKind.ISLAND_PRESETS, st)
        }
        // Full compact audit: every single one of the 40 widgets at 2x1 and 4x1
        for (kind in WidgetKind.entries) {
            renderAndCheck(
                "audit_2x1",
                kind.name.lowercase(),
                "${kind.title} 2x1",
                kind,
                WidgetStyleConfig(collection = kind.defaultCollection, sizePreset = WidgetSizePreset.COMPACT_2X1),
            )
            renderAndCheck(
                "audit_4x1",
                kind.name.lowercase(),
                "${kind.title} 4x1",
                kind,
                WidgetStyleConfig(collection = kind.defaultCollection, sizePreset = WidgetSizePreset.WIDE_4X1),
            )
        }

        // 5. Densities & font scaling
        for (dpi in listOf(320, 420, 560)) {
            renderAndCheck("density", "battery_${dpi}dpi", "Battery $dpi dpi", WidgetKind.BATTERY_DASHBOARD,
                WidgetStyleConfig(sizePreset = WidgetSizePreset.WIDE_4X2), dpi = dpi)
        }
        renderAndCheck("font_scale", "calendar_1_3x", "Calendar 1.3x font", WidgetKind.CALENDAR_AGENDA,
            WidgetStyleConfig(sizePreset = WidgetSizePreset.WIDE_4X2), fontScale = 1.3f)
        renderAndCheck("font_scale", "music_1_3x", "Music 1.3x font", WidgetKind.MUSIC_COMPACT_CONTROLS,
            WidgetStyleConfig(sizePreset = WidgetSizePreset.WIDE_4X1), fontScale = 1.3f)

        // 6. Empty, unavailable, and permission-denied states
        val emptySnap = sample.copy(
            weather = WeatherProvider.Status.NeedsLocation,
            music = null,
            calendarPermitted = false,
            calendarEvents = emptyList(),
            fitness = FitnessProvider.Snapshot(FitnessProvider.Availability.PERMISSION_DENIED, 0, 8000, emptyList()),
            countdown = null,
            habits = sample.habits.copy(items = emptyList(), todayDone = 0, total = 0),
        )
        renderAndCheck("states", "weather_needs_location", "Weather unconfigured", WidgetKind.WEATHER_DOT_ICON,
            WidgetStyleConfig(sizePreset = WidgetSizePreset.SQUARE_2X2), snap = emptySnap)
        renderAndCheck("states", "music_empty", "Nothing playing", WidgetKind.MUSIC_ARTWORK,
            WidgetStyleConfig(sizePreset = WidgetSizePreset.WIDE_4X2), snap = emptySnap)
        renderAndCheck("states", "calendar_denied", "Calendar permission denied", WidgetKind.CALENDAR_AGENDA,
            WidgetStyleConfig(sizePreset = WidgetSizePreset.WIDE_4X2), snap = emptySnap)
        renderAndCheck("states", "fitness_denied", "Fitness permission denied", WidgetKind.FITNESS_STEPS,
            WidgetStyleConfig(sizePreset = WidgetSizePreset.SQUARE_2X2), snap = emptySnap)
        renderAndCheck("states", "habits_empty", "No habits yet", WidgetKind.PROD_HABITS,
            WidgetStyleConfig(sizePreset = WidgetSizePreset.WIDE_4X2), snap = emptySnap)

        // 7. Stitch composite sheet of all 20 native Fitness launcher widgets
        run {
            val hub = WidgetRendererHub(ctx)
            val kinds = WidgetKind.entries.filter { it.category == dev.island.model.WidgetCategory.FITNESS }
            val sheetW = 920
            val cardW = 430
            val cardH = 210
            val gap = 20
            val rows = (kinds.size + 1) / 2
            val sheet = Bitmap.createBitmap(sheetW, rows * (cardH + gap) + gap, Bitmap.Config.ARGB_8888)
            val sc = Canvas(sheet).apply { drawColor(0xFF080808.toInt()) }
            kinds.forEachIndexed { idx, kind ->
                val st = WidgetStyleConfig(collection = kind.defaultCollection, sizePreset = WidgetSizePreset.WIDE_4X2)
                val frame = hub.draw(kind, 344f, 168f, st, sample, drawChronoTime = true, forceDark = true).frame
                val col = idx % 2
                val row = idx / 2
                val left = gap + col * (cardW + gap)
                val top = gap + row * (cardH + gap)
                val dst = RectF(left.toFloat(), top.toFloat(), (left + cardW).toFloat(), (top + cardH).toFloat())
                sc.drawBitmap(frame.bitmap, null, dst, null)
                frame.bitmap.recycle()
            }
            val stitchDir = File(ctx.filesDir, "stitch_screens").apply { mkdirs() }
            java.io.FileOutputStream(File(stitchDir, "nothing_launcher_fitness_widgets.png")).use { out ->
                sheet.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            sheet.recycle()
        }

        // 8. Nothing Daily Flagship Widget: all 6 sizes (2x1, 2x2, 4x1, 4x2, 4x3, 4x4), 5 themes, all 20 states + composite verification sheets
        run {
            val hub = WidgetRendererHub(ctx)
            val dailySizes = WidgetSizePreset.entries
            for (sz in dailySizes) {
                val st = WidgetStyleConfig(sizePreset = sz)
                renderAndCheck("nothing_daily_sizes", "daily_${sz.label}", "Nothing Daily ${sz.label}", WidgetKind.NOTHING_DAILY, st)
                // Also verify hit bounds cleanly at 2x1/2x2/4x1/4x2/4x3/4x4
                val f = hub.draw(WidgetKind.NOTHING_DAILY, sz.widthDp, sz.heightDp, st, sample, drawChronoTime = true).frame
                val ids = f.hits.map { it.id }.toSet()
                f.bitmap.recycle()
                assertTrue("Missing hits at ${sz.label}: $ids", ids.containsAll(setOf("daily:clock", "daily:date", "daily:weather", "daily:aqi", "daily:steps")))
            }
            for (th in NothingDailyTheme.entries) {
                val st = WidgetStyleConfig(sizePreset = WidgetSizePreset.LARGE_4X3)
                val snapTheme = sample.copy(dailyConfig = NothingDailyConfig(theme = th, dotDensity = DailyDotDensity.DENSE))
                renderAndCheck(
                    "nothing_daily_themes",
                    "daily_${th.name.lowercase()}",
                    "Nothing Daily ${th.label}",
                    WidgetKind.NOTHING_DAILY,
                    st,
                    snap = snapTheme,
                    dark = th != NothingDailyTheme.PURE_WHITE,
                    wallpaperBg = th == NothingDailyTheme.TRANSPARENT,
                )
            }

            // Export crisp 4x3 widget picker preview bitmap
            val pickerFrame = hub.draw(WidgetKind.NOTHING_DAILY, 344f, 256f, WidgetStyleConfig(sizePreset = WidgetSizePreset.LARGE_4X3), sample, drawChronoTime = true, forceDark = true).frame
            val stitchDir = File(ctx.filesDir, "stitch_screens").apply { mkdirs() }
            java.io.FileOutputStream(File(stitchDir, "nothing_daily_picker_preview.png")).use { out ->
                pickerFrame.bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            pickerFrame.bitmap.recycle()

            // Verify 5 distinct independent hit zones on Nothing Daily
            val hitIds = hub.draw(WidgetKind.NOTHING_DAILY, 344f, 256f, WidgetStyleConfig(sizePreset = WidgetSizePreset.LARGE_4X3), sample, drawChronoTime = true).frame.also {
                it.bitmap.recycle()
            }.hits.map { it.id }.toSet()
            assertTrue("Missing Nothing Daily hits: $hitIds", hitIds.containsAll(setOf("daily:clock", "daily:date", "daily:weather", "daily:aqi", "daily:steps")))

            // All 20+ required states
            val readyW = (sample.weather as WeatherProvider.Status.Ready).snapshot
            val dailyStates: List<Pair<String, WidgetSnapshot>> = listOf(
                "01_daytime_clear" to sample.copy(weather = WeatherProvider.Status.Ready(readyW.copy(weatherCode = 0, isDay = true), false)),
                "02_night_clear" to sample.copy(weather = WeatherProvider.Status.Ready(readyW.copy(weatherCode = 0, isDay = false), false)),
                "03_cloudy" to sample.copy(weather = WeatherProvider.Status.Ready(readyW.copy(weatherCode = 3), false)),
                "04_rainy" to sample.copy(weather = WeatherProvider.Status.Ready(readyW.copy(weatherCode = 63), false)),
                "05_fog_haze" to sample.copy(weather = WeatherProvider.Status.Ready(readyW.copy(weatherCode = 45), false)),
                "06_aqi_good" to sample.copy(weather = WeatherProvider.Status.Ready(readyW.copy(usAqi = 28, pm25 = 12.0, pm10 = 24.0), false)),
                "07_aqi_moderate" to sample.copy(weather = WeatherProvider.Status.Ready(readyW.copy(usAqi = 88, pm25 = 68.0, pm10 = 120.0), false)),
                "08_aqi_poor" to sample.copy(weather = WeatherProvider.Status.Ready(readyW.copy(usAqi = 176, pm25 = 104.2, pm10 = 178.0), false)),
                "09_aqi_severe" to sample.copy(weather = WeatherProvider.Status.Ready(readyW.copy(usAqi = 340, pm25 = 290.0, pm10 = 445.0), false)),
                "10_steps_goal_hit" to sample.copy(fitness = sample.fitness.copy(todaySteps = 10420, goal = 8000)),
                "11_steps_no_data" to sample.copy(fitness = FitnessProvider.Snapshot(FitnessProvider.Availability.SENSOR_UNAVAILABLE, 0, 8000, emptyList())),
                "12_fitness_denied" to sample.copy(fitness = FitnessProvider.Snapshot(FitnessProvider.Availability.PERMISSION_DENIED, 0, 8000, emptyList())),
                "13_location_denied" to sample.copy(weather = WeatherProvider.Status.PermissionDenied),
                "14_offline" to sample.copy(weather = WeatherProvider.Status.Offline),
                "15_aqi_unavailable" to sample.copy(weather = WeatherProvider.Status.Ready(readyW.copy(usAqi = null, pm25 = null, pm10 = null, no2 = null, o3 = null, aqiFetchedAtWallMs = 0L), false)),
                "16_cached_stale" to sample.copy(weather = WeatherProvider.Status.Ready(readyW, stale = true)),
                "17_loading" to sample.copy(weatherLoading = true),
                "18_12h_fahrenheit_us_aqi" to sample.copy(dailyConfig = NothingDailyConfig(clockFormat = DailyClockFormat.H12, tempUnit = DailyTempUnit.FAHRENHEIT, aqiStandard = AirQualityStandard.US_EPA, showCityName = false)),
                "19_nothing_weather" to sample.copy(nothingWeather = NothingWeatherReading(
                    readyW.city, 15.0, 10.0, 21.0, "Hazy sunshine", sample.nowWallMs, sample.nowElapsedMs,
                )),
            )
            dailyStates.forEach { (sname, ssnap) ->
                renderAndCheck("nothing_daily_states", sname, "Nothing Daily $sname", WidgetKind.NOTHING_DAILY, WidgetStyleConfig(sizePreset = WidgetSizePreset.LARGE_4X3), snap = ssnap)
            }

            // Composite sheet 1: Compact sizes (2x1, 2x2, 4x1), Wide sizes (4x2, 4x3, 4x4), + 5 Themes
            val sW = 1120
            val sBitmap = Bitmap.createBitmap(sW, 1480, Bitmap.Config.ARGB_8888)
            val c1 = Canvas(sBitmap).apply { drawColor(0xFF0A0A0C.toInt()) }
            val topSizes = listOf(WidgetSizePreset.COMPACT_2X1, WidgetSizePreset.SQUARE_2X2, WidgetSizePreset.WIDE_4X1)
            var tx = 24f
            topSizes.forEach { sz ->
                val bmp = hub.draw(WidgetKind.NOTHING_DAILY, sz.widthDp, sz.heightDp, WidgetStyleConfig(sizePreset = sz), sample, drawChronoTime = true, forceDark = true).frame.bitmap
                val dstW = sz.widthDp
                val dstH = sz.heightDp
                c1.drawBitmap(bmp, null, RectF(tx, 24f, tx + dstW, 24f + dstH), null)
                bmp.recycle()
                tx += dstW + 24f
            }
            val midSizes = listOf(WidgetSizePreset.WIDE_4X2, WidgetSizePreset.LARGE_4X3, WidgetSizePreset.EXPANDED_4X4)
            var curX = 24f
            midSizes.forEach { sz ->
                val bmp = hub.draw(WidgetKind.NOTHING_DAILY, sz.widthDp, sz.heightDp, WidgetStyleConfig(sizePreset = sz), sample, drawChronoTime = true, forceDark = true).frame.bitmap
                val aspect = bmp.height.toFloat() / bmp.width.toFloat()
                val dstW = 340f
                val dstH = dstW * aspect
                c1.drawBitmap(bmp, null, RectF(curX, 220f, curX + dstW, 220f + dstH), null)
                bmp.recycle()
                curX += dstW + 24f
            }
            NothingDailyTheme.entries.forEachIndexed { idx, th ->
                val col = idx % 3
                val row = idx / 3
                val left = 24f + col * 364f
                val top = 600f + row * 290f
                if (th == NothingDailyTheme.TRANSPARENT) {
                    val wpPaint = android.graphics.Paint().apply { color = 0xFF283D32.toInt() }
                    c1.drawRoundRect(RectF(left - 8f, top - 8f, left + 348f, top + 264f), 20f, 20f, wpPaint)
                }
                val f = hub.draw(
                    WidgetKind.NOTHING_DAILY,
                    344f,
                    256f,
                    WidgetStyleConfig(sizePreset = WidgetSizePreset.LARGE_4X3),
                    sample.copy(dailyConfig = NothingDailyConfig(theme = th)),
                    drawChronoTime = true,
                    forceDark = th != NothingDailyTheme.PURE_WHITE,
                ).frame.bitmap
                c1.drawBitmap(f, null, RectF(left, top, left + 340f, top + 254f), null)
                f.recycle()
            }
            java.io.FileOutputStream(File(stitchDir, "nothing_daily_sizes_themes.png")).use { out ->
                sBitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            sBitmap.recycle()

            // Composite sheet 2: States matrix (first 12 critical states in 3x4 grid)
            val mCols = 3
            val mRows = (dailyStates.size + mCols - 1) / mCols
            val mBitmap = Bitmap.createBitmap(1120, mRows * 270 + 24, Bitmap.Config.ARGB_8888)
            val c2 = Canvas(mBitmap).apply { drawColor(0xFF0A0A0C.toInt()) }
            dailyStates.forEachIndexed { idx, (_, ssnap) ->
                val col = idx % mCols
                val row = idx / mCols
                val left = 24f + col * 364f
                val top = 20f + row * 270f
                val f = hub.draw(WidgetKind.NOTHING_DAILY, 344f, 256f, WidgetStyleConfig(sizePreset = WidgetSizePreset.LARGE_4X3), ssnap, drawChronoTime = true, forceDark = true).frame.bitmap
                c2.drawBitmap(f, null, RectF(left, top, left + 340f, top + 254f), null)
                f.recycle()
            }
            java.io.FileOutputStream(File(stitchDir, "nothing_daily_states_matrix.png")).use { out ->
                mBitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            mBitmap.recycle()
        }

        File(root, "manifest.tsv").writeText(manifest.toString())
        assertTrue("Widget gallery defects:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun smartContextSwitchesByPriorityAndFallback() {
        val hub = WidgetRendererHub(ctx)
        val style = WidgetStyleConfig(
            collection = WidgetCollection.NOTHING_CLASSIC,
            sizePreset = WidgetSizePreset.WIDE_4X2,
        )
        val base = WidgetSnapshot.studioPreview()

        val musicFirst = base.copy(
            smartConfig = SmartWidgetConfig(
                enabledSources = setOf(SmartSource.MUSIC, SmartSource.WEATHER),
                priorityOrder = listOf(SmartSource.MUSIC, SmartSource.WEATHER),
            ),
        )
        val musicFrame = hub.draw(WidgetKind.SMART_CONTEXT, 344f, 168f, style, musicFirst, drawChronoTime = true).frame
        assertTrue(musicFrame.hits.any { it.id == "media:play" })
        musicFrame.bitmap.recycle()

        val timerFirst = base.copy(
            smartConfig = SmartWidgetConfig(
                enabledSources = setOf(SmartSource.TIMER, SmartSource.MUSIC),
                priorityOrder = listOf(SmartSource.TIMER, SmartSource.MUSIC),
            ),
        )
        val timerFrame = hub.draw(WidgetKind.SMART_CONTEXT, 344f, 168f, style, timerFirst, drawChronoTime = true).frame
        assertFalse(timerFrame.hits.any { it.id == "media:play" })
        assertTrue(timerFrame.hits.isNotEmpty())
        timerFrame.bitmap.recycle()

        val emptySnap = base.copy(
            music = null,
            timer = null,
            calendarPermitted = false,
            calendarEvents = emptyList(),
            weather = WeatherProvider.Status.NeedsLocation,
            battery = base.battery.copy(charging = false, level = 84),
            bluetooth = base.bluetooth.copy(connected = false),
            fitness = FitnessProvider.Snapshot(FitnessProvider.Availability.PERMISSION_DENIED, 0, 8000, emptyList()),
            islandState = IslandUiState(IslandMode.IDLE),
        )
        val fallbackFrame = hub.draw(WidgetKind.SMART_CONTEXT, 344f, 168f, style, emptySnap, drawChronoTime = true).frame
        assertTrue(fallbackFrame.hits.any { it.id == "action:smart_config" })
        fallbackFrame.bitmap.recycle()
    }
}

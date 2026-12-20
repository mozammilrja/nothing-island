package dev.island

import dev.island.model.SmartSource
import dev.island.model.SmartWidgetConfig
import dev.island.model.WidgetCollection
import dev.island.model.WidgetKind
import dev.island.model.WidgetStudioState
import dev.island.model.WidgetStyleConfig
import dev.island.model.WidgetTypographyStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for Smart Widget priority resolution and Widget Studio config persistence. */
class SmartWidgetTest {
    @Test
    fun orderedEnabledHonorsCustomPriorityAndFiltersDisabled() {
        val cfg = SmartWidgetConfig(
            enabledSources = setOf(SmartSource.WEATHER, SmartSource.TIMER, SmartSource.MUSIC),
            priorityOrder = listOf(SmartSource.TIMER, SmartSource.BLUETOOTH, SmartSource.MUSIC),
        )
        // BLUETOOTH is disabled so skipped; WEATHER is enabled even if omitted from custom order.
        assertEquals(
            listOf(SmartSource.TIMER, SmartSource.MUSIC, SmartSource.WEATHER),
            cfg.orderedEnabled(),
        )
    }

    @Test
    fun styleConfigNormalizesOutOfRangeValues() {
        val kind = WidgetKind.MUSIC_ARTWORK
        val dirty = WidgetStyleConfig(variantIndex = 99, transparency = 2.0f)
        val norm = dirty.normalized(kind)
        assertEquals(kind.variants.size - 1, norm.variantIndex)
        assertEquals(0.85f, norm.transparency, 0.001f)
    }

    @Test
    fun studioStateRoundTripsJsonAndRespectsInstanceOverrides() {
        val base = WidgetStyleConfig(collection = WidgetCollection.INDUSTRIAL, variantIndex = 2)
        val instance = WidgetStyleConfig(collection = WidgetCollection.AMOLED_BLACK, variantIndex = 1, transparency = 0.4f)
        val initial = WidgetStudioState(
            configs = mapOf(WidgetKind.CLOCK_DOT_MATRIX.name to base),
            instanceOverrides = mapOf("42" to instance),
            favorites = setOf(WidgetKind.CLOCK_DOT_MATRIX.name),
            smartConfig = SmartWidgetConfig(
                enabledSources = setOf(SmartSource.MUSIC, SmartSource.WEATHER),
                priorityOrder = listOf(SmartSource.WEATHER, SmartSource.MUSIC),
            ),
            dailyStepGoal = 10_000,
        )
        val decoded = WidgetStudioState.decode(WidgetStudioState.encode(initial))
        assertTrue(decoded.isFavorite(WidgetKind.CLOCK_DOT_MATRIX))
        assertFalse(decoded.isFavorite(WidgetKind.BATTERY_RING))
        assertEquals(WidgetCollection.INDUSTRIAL, decoded.configFor(WidgetKind.CLOCK_DOT_MATRIX).collection)
        assertEquals(WidgetCollection.AMOLED_BLACK, decoded.configFor(WidgetKind.CLOCK_DOT_MATRIX, appWidgetId = 42).collection)
        assertEquals(listOf(SmartSource.WEATHER, SmartSource.MUSIC), decoded.smartConfig.orderedEnabled())
        assertEquals(10_000, decoded.dailyStepGoal)
    }

    @Test
    fun kindConfigUpdatesAndResetsPinnedInstancesOfSameKind() {
        val dailyPinned = WidgetStyleConfig(
            collection = WidgetCollection.AMOLED_BLACK,
            typography = WidgetTypographyStyle.DOT_MATRIX,
            kindName = WidgetKind.NOTHING_DAILY.name,
        )
        val clockPinned = WidgetStyleConfig(
            collection = WidgetCollection.DOT_MATRIX,
            typography = WidgetTypographyStyle.DOT_MATRIX,
            kindName = WidgetKind.CLOCK_ORBITAL.name,
        )
        val initial = WidgetStudioState(
            instanceOverrides = mapOf("29" to dailyPinned, "27" to clockPinned),
        )

        val updated = initial.withKindConfig(WidgetKind.NOTHING_DAILY) {
            it.copy(typography = WidgetTypographyStyle.SANS_CLEAN)
        }
        assertEquals(
            WidgetTypographyStyle.SANS_CLEAN,
            updated.configFor(WidgetKind.NOTHING_DAILY, appWidgetId = 29).typography,
        )
        assertEquals(
            WidgetTypographyStyle.DOT_MATRIX,
            updated.configFor(WidgetKind.CLOCK_ORBITAL, appWidgetId = 27).typography,
        )

        val reset = updated.withoutKindConfig(WidgetKind.NOTHING_DAILY)
        assertEquals(
            WidgetTypographyStyle.DOT_MATRIX,
            reset.configFor(WidgetKind.NOTHING_DAILY, appWidgetId = 29).typography,
        )
    }
}

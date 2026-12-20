package dev.island.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetsModelTest {
    @Test fun `applying a collection updates placed widgets while keeping their layout and accent`() {
        val kind = WidgetKind.MUSIC_ARTWORK
        val pinned = WidgetStyleConfig(variantIndex = 2, accentArgb = 0xFF804000, transparency = 0.2f)
        val studio = WidgetStudioState(instanceOverrides = mapOf("42" to pinned))
        val updated = studio.withCollection(WidgetCollection.DOT_MATRIX)
        assertEquals(WidgetCollection.DOT_MATRIX, updated.configFor(kind).collection)
        assertEquals(pinned.copy(collection = WidgetCollection.DOT_MATRIX), updated.configFor(kind, 42))
    }

    @Test fun `catalog provides distinct layout choices and a single configurable stack`() {
        assertTrue("Expected >= 40 widgets, got ${WidgetKind.entries.size}", WidgetKind.entries.size >= 40)
        for (kind in WidgetKind.entries) {
            if (kind == WidgetKind.SMART_STACK) assertEquals(1, kind.variants.size)
            else assertTrue("${kind.name} must have >= 2 variants", kind.variants.size >= 2)
            assertEquals("${kind.name} variants must be unique", kind.variants.size, kind.variants.distinct().size)
        }
        assertEquals(11, WidgetCollection.entries.size)
    }

    @Test fun `studio state encodes, decodes, and resolves per-instance overrides`() {
        val initial = WidgetStudioState(
            configs = mapOf(
                WidgetKind.CLOCK_DOT_MATRIX.name to WidgetStyleConfig(
                    collection = WidgetCollection.RED_ACCENT,
                    variantIndex = 99,
                    transparency = 1.5f,
                )
            ),
            instanceOverrides = mapOf(
                "42" to WidgetStyleConfig(collection = WidgetCollection.AMOLED_BLACK, variantIndex = 2)
            ),
            favorites = setOf(WidgetKind.SMART_CONTEXT.name),
            smartConfig = SmartWidgetConfig(
                enabledSources = setOf(SmartSource.MUSIC, SmartSource.TIMER),
                priorityOrder = listOf(SmartSource.TIMER, SmartSource.MUSIC),
            ),
            weatherCity = "London",
            weatherLat = 51.5072,
            weatherLon = -0.1276,
        )
        val roundTrip = WidgetStudioState.decode(WidgetStudioState.encode(initial))
        assertEquals(initial, roundTrip)

        val defaultResolved = roundTrip.configFor(WidgetKind.CLOCK_DOT_MATRIX)
        assertEquals(WidgetCollection.RED_ACCENT, defaultResolved.collection)
        assertEquals(WidgetKind.CLOCK_DOT_MATRIX.variants.lastIndex, defaultResolved.variantIndex)
        assertEquals(0.85f, defaultResolved.transparency, 0.001f)

        val instanceResolved = roundTrip.configFor(WidgetKind.CLOCK_DOT_MATRIX, appWidgetId = 42)
        assertEquals(WidgetCollection.AMOLED_BLACK, instanceResolved.collection)
        assertEquals(2, instanceResolved.variantIndex)

        assertTrue(roundTrip.isFavorite(WidgetKind.SMART_CONTEXT))
        assertFalse(roundTrip.isFavorite(WidgetKind.BATTERY_RING))
        assertEquals(listOf(SmartSource.TIMER, SmartSource.MUSIC), roundTrip.smartConfig.orderedEnabled())

        val categorySwitched = WidgetStudioState(
            instanceOverrides = mapOf(
                "99" to WidgetStyleConfig(
                    collection = WidgetCollection.DOT_MATRIX,
                    variantIndex = 1,
                    kindName = WidgetKind.MUSIC_VINYL.name,
                ),
            ),
        )
        assertEquals(WidgetKind.MUSIC_VINYL, categorySwitched.kindFor(WidgetKind.MUSIC_ARTWORK, 99))
        assertEquals(WidgetKind.MUSIC_ARTWORK, categorySwitched.kindFor(WidgetKind.MUSIC_ARTWORK, 100))
        assertEquals(WidgetCollection.DOT_MATRIX, categorySwitched.configFor(WidgetKind.MUSIC_ARTWORK, 99).collection)
    }
}

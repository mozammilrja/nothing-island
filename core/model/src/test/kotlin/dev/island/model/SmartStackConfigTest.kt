package dev.island.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartStackConfigTest {
    private val stack = WidgetKind.SMART_STACK
    private val daily = WidgetKind.NOTHING_DAILY
    private val music = WidgetKind.MUSIC_ARTWORK
    private val personal = SmartStackConfig(listOf(WidgetKind.BATTERY_RING.name, music.name), smartRotate = false)

    @Test fun `existing installs get the default five cards without losing settings`() {
        val studio = WidgetStudioState.decode("""{"dailyStepGoal":9300,"configs":{"SMART_CONTEXT":{"transparency":0.3}}}""")
        assertEquals(9300, studio.dailyStepGoal)
        assertEquals(0.3f, studio.configFor(WidgetKind.SMART_CONTEXT).transparency, 0.001f)
        val style = studio.configFor(stack)
        assertEquals(WidgetCategory.STACK, stack.category)
        assertEquals(WidgetSizePreset.WIDE_4X2, style.sizePreset)
        assertEquals(
            listOf(daily, music, WidgetKind.BATTERY_DASHBOARD, WidgetKind.CALENDAR_AGENDA, WidgetKind.PROD_POMODORO),
            style.stackConfig().kinds(),
        )
        assertTrue(style.stackConfig().smartRotate)
    }

    @Test fun `normalization rejects unknown recursive and duplicate cards and preserves order`() {
        val config = SmartStackConfig(
            listOf(stack.name, "OLD_CARD", music.name, music.name, WidgetKind.SMART_CONTEXT.name, daily.name),
            smartRotate = false,
        )
        val normalized = config.normalized()
        assertEquals(listOf(music.name, WidgetKind.SMART_CONTEXT.name, daily.name), normalized.cards)
        assertFalse(normalized.smartRotate)
        assertEquals(normalized, normalized.normalized())
        val style = WidgetStyleConfig(stack = config, variantIndex = 42)
        assertEquals(normalized, style.normalized(stack).stack)
        assertEquals(0, style.normalized(stack).variantIndex)
        assertNull(style.normalized(music).stack)
    }

    @Test fun `short lists fill from defaults and long lists keep the first six distinct cards`() {
        assertEquals(listOf(daily, music), SmartStackConfig(emptyList()).kinds())
        assertEquals(listOf(daily, music), SmartStackConfig(listOf(daily.name, daily.name)).kinds())
        assertEquals(listOf(music, daily), SmartStackConfig(listOf(music.name, stack.name)).kinds())
        val all = WidgetKind.entries.filterNot { it == stack }
        val long = SmartStackConfig(all.flatMap { listOf(it.name, it.name) })
        assertEquals(all.take(6), long.kinds())
        all.forEach { kind -> assertEquals(kind, SmartStackConfig(listOf(kind.name)).kinds().first()) }
    }

    @Test fun `pins inherit the global stack until their cards or rotation are edited`() {
        val global = SmartStackConfig(listOf(music.name, daily.name))
        val studio = WidgetStudioState()
            .withKindConfig(stack) { it.copy(stack = global) }
            .withInstanceConfig(stack, 11) { it.copy(stack = personal) }
            .withInstanceConfig(stack, 12) { it.copy(transparency = 0.4f) }
            .withInstanceConfig(stack, 13) { it.copy(stack = it.stackConfig().copy(smartRotate = false)) }
        val restored = WidgetStudioState.decode(WidgetStudioState.encode(studio))
        assertEquals(studio, restored)
        assertNull(restored.instanceOverrides.getValue("12").stack)
        assertEquals(global, restored.configFor(stack, 12).stack)
        val next = restored.withKindConfig(stack) { it.copy(stack = SmartStackConfig(), border = WidgetBorderStyle.NONE) }
            .withCollection(WidgetCollection.MONOCHROME)
        assertEquals(personal, next.configFor(stack, 11).stack)
        assertEquals(WidgetBorderStyle.NONE, next.configFor(stack, 11).border)
        assertEquals(SmartStackConfig(), next.configFor(stack, 12).stackConfig())
        assertEquals(0.4f, next.configFor(stack, 12).transparency, 0.001f)
        assertEquals(global.copy(smartRotate = false), next.configFor(stack, 13).stack)
        assertEquals(personal, next.withoutKindConfig(stack).configFor(stack, 11).stack)
        val inherited = next.withInstanceConfig(stack, 11) { it.copy(stack = null) }
        assertEquals(SmartStackConfig(), inherited.configFor(stack, 11).stackConfig())
    }
}

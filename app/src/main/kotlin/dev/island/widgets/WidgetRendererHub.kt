package dev.island.widgets

import android.content.Context
import android.graphics.RectF
import dev.island.model.WidgetKind
import dev.island.model.WidgetStyleConfig

/**
 * Unified widget rendering hub shared by AppWidget hosts, Widget Studio previews, and visual verification tests.
 */
class WidgetRendererHub(context: Context) {
    private val primitives = WidgetPrimitives(context)

    data class RenderResult(
        val frame: WidgetArt.Frame,
        val chronoSlot: RectF? = null,
    )

    fun draw(
        kind: WidgetKind,
        widthDp: Float,
        heightDp: Float,
        style: WidgetStyleConfig,
        snapshot: WidgetSnapshot,
        drawChronoTime: Boolean = false,
        forceDark: Boolean? = null,
        stackIndex: Int = 0,
        pixelBudget: Int = Int.MAX_VALUE,
    ): RenderResult {
        val cards = if (kind == WidgetKind.SMART_STACK) style.stackConfig().kinds() else emptyList()
        val index = stackIndex.coerceIn(0, cards.lastIndex.coerceAtLeast(0))
        val card = cards.getOrNull(index) ?: kind
        val cardStyle = if (cards.isEmpty()) style else snapshot.cardStyles[card.name]
            ?: WidgetStyleConfig(collection = card.defaultCollection)
        val normalized = cardStyle.normalized(card)
        var slot: RectF? = null
        val isDaily = card == WidgetKind.NOTHING_DAILY
        val palOverride = if (isDaily) WidgetPalette.resolveDaily(primitives.context, snapshot.dailyConfig, normalized, forceDark) else null
        val cornerOverride = if (isDaily) snapshot.dailyConfig.normalized().cornerRadiusDp else null
        val frame = primitives.renderFrame(widthDp, heightDp, normalized, forceDark, palOverride, cornerOverride,
            index, cards.size, pixelBudget) {
            slot = when (card) {
                WidgetKind.NOTHING_DAILY -> {
                    RenderersNothingDaily.draw(this, snapshot); null
                }
                WidgetKind.CLOCK_DOT_MATRIX, WidgetKind.CLOCK_ANALOG_DIAL, WidgetKind.CLOCK_RETRO_DIGITAL,
                WidgetKind.CLOCK_WORLD, WidgetKind.CLOCK_ORBITAL,
                WidgetKind.WEATHER_DOT_ICON, WidgetKind.WEATHER_HOURLY_GRAPH,
                WidgetKind.WEATHER_FORECAST, WidgetKind.WEATHER_SUN_ARC -> {
                    RenderersTimeWeather.draw(this, card, snapshot); null
                }

                WidgetKind.BATTERY_RING, WidgetKind.BATTERY_LED_METER, WidgetKind.BATTERY_DASHBOARD,
                WidgetKind.BATTERY_EARBUDS,
                WidgetKind.MUSIC_VINYL, WidgetKind.MUSIC_ARTWORK, WidgetKind.MUSIC_WAVEFORM,
                WidgetKind.MUSIC_COMPACT_CONTROLS, WidgetKind.MUSIC_TIMELINE -> {
                    RenderersBatteryMusic.draw(this, card, snapshot); null
                }

                WidgetKind.CALENDAR_MONTH, WidgetKind.CALENDAR_DOT_GRID,
                WidgetKind.CALENDAR_DATE_TYPO, WidgetKind.CALENDAR_AGENDA,
                WidgetKind.SYSTEM_CPU, WidgetKind.SYSTEM_RAM, WidgetKind.SYSTEM_STORAGE,
                WidgetKind.SYSTEM_NETWORK, WidgetKind.SYSTEM_THROUGHPUT -> {
                    RenderersCalSystem.draw(this, card, snapshot); null
                }

                else -> RenderersProdFitIsland.draw(this, card, snapshot, drawChronoTime)
            }
        }
        return RenderResult(frame, slot)
    }
}

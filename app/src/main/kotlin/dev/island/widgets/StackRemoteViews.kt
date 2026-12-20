package dev.island.widgets

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import dev.island.R
import dev.island.model.SmartStackConfig
import dev.island.model.WidgetKind

/**
 * Smart Stack renders cards inside a swipeable `<StackView>` with single-size `RemoteViews`,
 * stable item IDs, and persisted active index so vertical up/down swiping and periodic
 * widget updates work cleanly across launchers without clipping or blanking.
 */
internal class StackRemoteViews {
    private data class Selection(val config: SmartStackConfig, val first: WidgetKind)
    // Accessed under WidgetUpdater's render lock during publish().
    private val published = mutableMapOf<Int, Selection>()
    private val displayed = mutableMapOf<Int, Int>()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("smart_stack_state", Context.MODE_PRIVATE)

    fun forget(widgetIds: IntArray) = widgetIds.forEach {
        published.remove(it)
        displayed.remove(it)
    }

    fun publish(
        context: Context,
        widgetId: Int,
        sizes: List<SizeF>,
        config: SmartStackConfig,
        snapshot: WidgetSnapshot,
        render: (size: SizeF, index: Int, card: WidgetKind, pixels: Int, targets: Bundle) -> RemoteViews,
        update: (RemoteViews) -> Unit,
    ) {
        val p = prefs(context)
        val cards = config.kinds()
        val first = if (config.smartRotate) StackRotation.preferred(cards, snapshot) else cards.first()
        val selection = Selection(config, first)
        val prevSel = published[widgetId]
        val changeCard = prevSel != null && prevSel != selection
        val start = cards.indexOf(first).coerceAtLeast(0)
        val savedIdx = displayed[widgetId] ?: p.getInt("idx_$widgetId", 0)
        val currentIdx = if (changeCard) 0 else savedIdx.coerceIn(0, cards.lastIndex.coerceAtLeast(0))
        displayed[widgetId] = currentIdx
        p.edit().putInt("idx_$widgetId", currentIdx).apply()

        val activeSize = chooseSize(context, sizes)
        val dm = context.resources.displayMetrics
        // Android budgets bitmaps across every card in the stack.
        val pixels = minOf(dm.widthPixels * dm.heightPixels, 2_200_000) / cards.size.coerceAtLeast(1)
        val targets = Bundle()
        val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
        for (offset in cards.indices) {
            val logicalPos = (currentIdx + offset) % cards.size
            val index = (start + logicalPos) % cards.size
            val card = cards[index]
            items.addItem(card.ordinal.toLong(), render(activeSize, index, card, pixels, targets))
        }
        val template = StackTapActivity.template(context, widgetId, targets)
        val result = RemoteViews(context.packageName, R.layout.widget_stack).apply {
            setRemoteAdapter(R.id.stack_cards, items.build())
            setPendingIntentTemplate(R.id.stack_cards, template)
        }
        update(result)
        published[widgetId] = selection
    }

    private fun chooseSize(context: Context, sizes: List<SizeF>): SizeF {
        if (sizes.size <= 1) return sizes.first()
        val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return if (isLandscape) {
            sizes.maxByOrNull { it.width / it.height.coerceAtLeast(1f) } ?: sizes.first()
        } else {
            sizes.minByOrNull { kotlin.math.abs(it.width - it.height * 2f) } ?: sizes.first()
        }
    }
}

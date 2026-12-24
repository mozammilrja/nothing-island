package dev.island.widgets

import android.util.TypedValue
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import dev.island.R
import dev.island.model.SmartStackConfig
import dev.island.model.WidgetKind

/**
 * Smart Stack: one full-size card at a time that changes with a vertical swipe, like the iPhone stack.
 *
 * The only swipeable collection a home-screen widget can use is `<StackView>`, which draws the cards behind the
 * current one peeking out along the top and right edges (each card is 90 % of the view, minus a 4 dp frame, and
 * the front card sits at the bottom left). To show a single flat card, the StackView is made larger than the
 * widget and shifted up and left so the front card exactly covers the widget; the peeking edges then fall outside
 * the widget and are clipped. Each card draws its own page dots, so the indicator follows the swipe.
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
            fitFrontCard(this, activeSize)
        }
        update(result)
        published[widgetId] = selection
    }

    /** Sizes the StackView so its front card is exactly [size] and the stacked edges fall outside the widget. */
    private fun fitFrontCard(v: RemoteViews, size: SizeF) {
        val dip = TypedValue.COMPLEX_UNIT_DIP
        // Room for a card of exactly [size] (cards set their own size, StackView only offers a maximum), with slack.
        val w = (size.width + 2 * FRAME_DP + SLACK_DP) / CARD_FRACTION
        val h = (size.height + 2 * FRAME_DP + SLACK_DP) / CARD_FRACTION
        v.setViewLayoutWidth(R.id.stack_cards, w, dip)
        v.setViewLayoutHeight(R.id.stack_cards, h, dip)
        v.setViewLayoutMargin(R.id.stack_cards, RemoteViews.MARGIN_LEFT, -FRAME_DP, dip)
        // The front card is pushed down by the perspective shift (10 % of the view height) and the frame, and sits at
        // the bottom of its slot, so it is also lower by the slack.
        v.setViewLayoutMargin(R.id.stack_cards, RemoteViews.MARGIN_TOP, -(h * (1 - CARD_FRACTION) + FRAME_DP + SLACK_DP), dip)
    }

    /** The launcher's size for the current orientation: the narrowest cell shape in portrait, the widest in landscape. */
    private fun chooseSize(context: Context, sizes: List<SizeF>): SizeF {
        if (sizes.size <= 1) return sizes.first()
        val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val ratio = { s: SizeF -> s.width / s.height.coerceAtLeast(1f) }
        return (if (isLandscape) sizes.maxByOrNull(ratio) else sizes.minByOrNull(ratio)) ?: sizes.first()
    }

    private companion object {
        /** android.widget.StackView: children are 90 % of the view (PERSPECTIVE_SHIFT_FACTOR 0.1)… */
        const val CARD_FRACTION = 0.9f
        /** …inset by its 4 dp click-feedback frame. */
        const val FRAME_DP = 4f
        /** Extra room so rounding never makes a card smaller than the widget; the card itself stays exact. */
        const val SLACK_DP = 12f
    }
}

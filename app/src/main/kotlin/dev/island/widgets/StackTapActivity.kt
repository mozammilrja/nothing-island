package dev.island.widgets

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.core.os.BundleCompat

/**
 * Collection rows share a single PendingIntent template. The launcher fills in a key only.
 * The base intent owns the complete list of actions rendered for this widget.
 */
class StackTapActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val key = intent.getStringExtra(EXTRA_KEY) ?: return
            val targets = intent.getBundleExtra(EXTRA_TARGETS) ?: return
            val target = BundleCompat.getParcelable(targets, key, PendingIntent::class.java) ?: return
            if (Build.VERSION.SDK_INT >= 34) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    .toBundle()
                target.send(this, 0, null, null, null, null, opts)
            } else {
                target.send()
            }
        } catch (_: PendingIntent.CanceledException) {
            // A media session may have ended between drawing the widget and the tap.
        } finally {
            finish()
        }
    }

    internal companion object {
        private const val EXTRA_TARGETS = "dev.island.stack.TARGETS"
        private const val EXTRA_KEY = "dev.island.stack.KEY"

        fun fillIn(key: String) = Intent().putExtra(EXTRA_KEY, key)

        fun template(context: Context, widgetId: Int, targets: Bundle): PendingIntent {
            val intent = Intent(context, StackTapActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_TARGETS, targets)
            // Android needs a mutable, explicitly targeted template for collection fill-in clicks.
            return PendingIntent.getActivity(context, widgetId, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        }
    }
}

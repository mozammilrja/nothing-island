package dev.island.widgets

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import dev.island.model.WidgetKind
import dev.island.model.WidgetStyleConfig
import java.io.File

/**
 * Debug builds only: exports preview renders for all 40 widgets to files/widget-previews.
 * `adb shell am broadcast -n dev.island/.widgets.WidgetPreviewExport`
 */
class WidgetPreviewExport : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cfg = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        val hub = WidgetRendererHub(context.createConfigurationContext(cfg))
        val snap = WidgetSnapshot.studioPreview()
        val dir = File(context.filesDir, "widget-previews").apply { mkdirs() }
        for (kind in WidgetKind.entries) {
            val style = WidgetStyleConfig(collection = kind.defaultCollection, sizePreset = kind.defaultSize)
            val f = hub.draw(kind, kind.defaultSize.widthDp, kind.defaultSize.heightDp, style, snap, drawChronoTime = true).frame
            File(dir, "${kind.name.lowercase()}.png").outputStream().use {
                f.bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
}

package dev.island.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.os.SystemClock
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.island.model.ActionStyle
import dev.island.model.ActivityAction
import dev.island.model.ActivityType
import dev.island.model.Chrono
import dev.island.model.Glyph
import dev.island.model.IslandActivity
import dev.island.model.IslandMode
import dev.island.model.IslandUiState
import dev.island.model.MediaPayload
import dev.island.model.PriorityClass
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Renders every island layout with sample content into PNGs (app-specific external storage) so the designs can be
 * reviewed without placing real calls or playing music. Review is visual; the test only checks that files were written.
 */
@RunWith(AndroidJUnit4::class)
class IslandGalleryTest {

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private val images = object : ImageSource {
        override fun icon(key: String): Drawable = ShapeDrawable(OvalShape()).apply { paint.color = 0xFF25D366.toInt() }
        override fun image(key: String): Bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            c.drawColor(if (key.startsWith("art")) 0xFF7B4DFF.toInt() else 0xFF5E5CE6.toInt())
            c.drawCircle(60f, 60f, 30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF })
        }
    }

    private fun act(type: ActivityType, title: String, vararg actions: ActivityAction, f: IslandActivity.() -> IslandActivity = { this }) =
        IslandActivity(id = type.name, type = type, priority = PriorityClass.NOTIFICATION, persistent = true, title = title, actions = actions.toList()).f()

    private val now get() = SystemClock.elapsedRealtime()

    private fun samples(): List<Pair<String, IslandUiState>> {
        val incoming = act(ActivityType.INCOMING_CALL, "Mom",
            ActivityAction("decline", "Decline", ActionStyle.DESTRUCTIVE, Glyph.PHONE_END),
            ActivityAction("answer", "Answer", ActionStyle.ACCEPT, Glyph.PHONE)) {
            copy(subtitle = "mobile", appName = "Phone", glyph = Glyph.PHONE, accent = IslandActivity.GREEN, imageKey = "avatar")
        }
        val ongoing = act(ActivityType.ONGOING_CALL, "Mom",
            ActivityAction("hangup", "End", ActionStyle.DESTRUCTIVE, Glyph.PHONE_END)) {
            copy(subtitle = "mobile", appName = "Phone", glyph = Glyph.PHONE, accent = IslandActivity.GREEN, chrono = Chrono(zeroAtElapsed = now - 83_000))
        }
        val note = act(ActivityType.NOTIFICATION, "Alex Johnson", ActivityAction("n0", "Reply", needsInput = true), ActivityAction("n1", "Mark as read")) {
            copy(subtitle = "Are we still on for dinner tonight? I booked the table for 8.", appName = "WhatsApp", iconKey = "wa")
        }
        val media = act(ActivityType.MEDIA, "Blinding Lights") {
            copy(subtitle = "The Weeknd", appName = "YouTube Music", iconKey = "yt", imageKey = "art",
                media = MediaPayload(true, 72_000, now, 1f, 200_000, true, true, true))
        }
        val timer = act(ActivityType.TIMER, "Pasta",
            ActivityAction("pause", "Pause", ActionStyle.PRIMARY), ActivityAction("cancel", "Cancel")) {
            copy(subtitle = "Ends at 7:42 PM", appName = "Timer", glyph = Glyph.TIMER, accent = IslandActivity.ORANGE,
                chrono = Chrono(zeroAtElapsed = now + 254_000, countDown = true, totalMs = 600_000))
        }
        val stopwatch = act(ActivityType.STOPWATCH, "Stopwatch",
            ActivityAction("sw-lap", "Lap"), ActivityAction("sw-pause", "Pause", ActionStyle.PRIMARY)) {
            copy(appName = "Stopwatch", glyph = Glyph.STOPWATCH, accent = IslandActivity.ORANGE, chrono = Chrono(zeroAtElapsed = now - 75_000))
        }
        val charging = act(ActivityType.CHARGING, "Charging") { copy(glyph = Glyph.BOLT, accent = IslandActivity.GREEN, progress = 0.64f, trailing = "64%", appName = "Battery") }
        val bt = act(ActivityType.BLUETOOTH, "Nothing Ear (2)") { copy(subtitle = "Connected", glyph = Glyph.HEADPHONES, trailing = "80%", appName = "Bluetooth") }
        val nav = act(ActivityType.NAVIGATION, "200 m", ActivityAction("n0", "Exit navigation")) {
            copy(subtitle = "Turn right onto MG Road", appName = "Maps", iconKey = "maps", trailing = "12 min")
        }
        val stack = listOf(timer, media, stopwatch)
        fun st(mode: IslandMode, p: IslandActivity?, expanded: Boolean = false) = IslandUiState(mode = mode, primary = p, expanded = expanded)
        return listOf(
            "01_idle" to st(IslandMode.IDLE, null),
            "02_incoming_compact" to st(IslandMode.COMPACT, incoming),
            "03_incoming_expanded" to st(IslandMode.INTERACTIVE, incoming, true),
            "04_call_compact" to st(IslandMode.COMPACT, ongoing),
            "05_call_expanded" to st(IslandMode.EXPANDED, ongoing, true),
            "06_notification" to st(IslandMode.NOTIFICATION, note, true),
            "07_media_compact" to st(IslandMode.COMPACT, media),
            "08_media_expanded" to st(IslandMode.EXPANDED, media, true),
            "09_timer_compact" to st(IslandMode.COMPACT, timer),
            "10_timer_expanded" to st(IslandMode.EXPANDED, timer, true),
            "11_stopwatch_expanded" to st(IslandMode.EXPANDED, stopwatch, true),
            "12_charging" to st(IslandMode.CHARGING, charging),
            "13_bluetooth" to st(IslandMode.COMPACT, bt),
            "14_nav_expanded" to st(IslandMode.EXPANDED, nav, true),
            "15_dual" to IslandUiState(mode = IslandMode.DUAL, primary = timer, secondary = media, stack = listOf(timer, media)),
            "16_stack" to IslandUiState(mode = IslandMode.EXPANDED, primary = timer, stack = stack, showingStack = true),
        )
    }

    @Test
    fun renderGallery() {
        val out = File(ctx.getExternalFilesDir(null), "gallery").apply { deleteRecursively(); mkdirs() }
        // Nothing Phone (2a): 1084 x 2412 px, camera at (540, 62), r = 29 px.
        val w = 1084; val h = 900
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            for ((name, state) in samples()) {
                val v = IslandRenderer(ctx, images)
                v.screenSpace = false
                v.geometry = CutoutGeometry(540.25f, 62.25f, 29.25f, w, 2412, true)
                v.maxHalfWidth = 226.7f
                v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                v.layout(0, 0, w, h)
                v.show(state)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                c.drawColor(0xFFE9E9EE.toInt())
                // Status bar reference: clock on the left, icons on the right.
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 40f }
                c.drawText("9:41", 60f, 78f, p)
                c.drawText("▂▄▆ 84%", 800f, 78f, p)
                v.draw(c)
                File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
            }
        }
        assertTrue(out.list()!!.isNotEmpty())
    }
}

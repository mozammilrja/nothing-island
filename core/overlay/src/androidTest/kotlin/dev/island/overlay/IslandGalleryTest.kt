package dev.island.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.os.SystemClock
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.island.model.AccessoryStyle
import dev.island.model.ActionStyle
import dev.island.model.ActivityAction
import dev.island.model.ActivityType
import dev.island.model.Chrono
import dev.island.model.EarbudBattery
import dev.island.model.Glyph
import dev.island.model.IslandActivity
import dev.island.model.IslandMode
import dev.island.model.IslandUiState
import dev.island.model.MediaPayload
import dev.island.model.PriorityClass
import dev.island.model.WaveformStyle
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Renders every island activity in each layout it can take (compact, minimal, expanded, split, stack) plus display
 * options, into PNGs grouped by category under the test app's files dir (`files/gallery/<category>/<name>.png`),
 * with `gallery/manifest.tsv` describing each image. `scripts/gallery.sh` pulls them and builds an HTML page.
 *
 * Sample content is illustrative test data; it is only used for these screenshots.
 *
 * Automatic checks per image (failures are listed in the manifest and fail the test):
 * - nothing visible touches the inside edge of the island, which would mean content is cut off by the shape;
 * - nothing is drawn under the camera hole in compact layouts, where it would be hidden by the lens.
 */
@RunWith(AndroidJUnit4::class)
class IslandGalleryTest {

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private val images = object : ImageSource {
        override fun icon(key: String): Drawable = ShapeDrawable(OvalShape()).apply {
            paint.color = when (key) { "wa" -> 0xFF25D366.toInt(); "tg" -> 0xFF2AABEE.toInt(); "maps" -> 0xFF4285F4.toInt(); else -> 0xFFFF0033.toInt() }
        }
        override fun image(key: String): Bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            c.drawColor(if (key.startsWith("art")) 0xFF7B4DFF.toInt() else 0xFF5E5CE6.toInt())
            c.drawCircle(60f, 60f, 30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF })
        }
    }

    private val now get() = SystemClock.elapsedRealtime()

    private fun act(type: ActivityType, title: String, vararg actions: ActivityAction, f: IslandActivity.() -> IslandActivity = { this }) =
        IslandActivity(id = "$type:$title", type = type, priority = PriorityClass.NOTIFICATION, persistent = true, title = title, actions = actions.toList()).f()

    // ---------- sample activities, shaped like the real providers build them ----------
    private val incoming get() = act(ActivityType.INCOMING_CALL, "Mom",
        ActivityAction("decline", "Decline", ActionStyle.DESTRUCTIVE, Glyph.PHONE_END),
        ActivityAction("answer", "Answer", ActionStyle.ACCEPT, Glyph.PHONE)) {
        copy(subtitle = "mobile", appName = "Phone", glyph = Glyph.PHONE, accent = IslandActivity.GREEN, imageKey = "avatar")
    }
    private val incomingVoip get() = act(ActivityType.INCOMING_CALL, "Priya Raman",
        ActivityAction("decline", "Decline", ActionStyle.DESTRUCTIVE, Glyph.PHONE_END),
        ActivityAction("answer", "Answer", ActionStyle.ACCEPT, Glyph.PHONE)) {
        copy(subtitle = "WhatsApp voice call", appName = "WhatsApp", iconKey = "wa", glyph = Glyph.PHONE, accent = IslandActivity.GREEN)
    }
    private val ongoing get() = act(ActivityType.ONGOING_CALL, "Mom",
        ActivityAction("mute", "Mute", glyph = Glyph.MIC), ActivityAction("hangup", "End", ActionStyle.DESTRUCTIVE, Glyph.PHONE_END)) {
        copy(subtitle = "mobile", appName = "Phone", glyph = Glyph.PHONE, accent = IslandActivity.GREEN, chrono = Chrono(zeroAtElapsed = now - 83_000))
    }
    private val missed get() = act(ActivityType.MISSED_CALL, "Missed call") {
        copy(trailing = "Missed", glyph = Glyph.PHONE_MISSED, accent = IslandActivity.RED)
    }
    private val note get() = act(ActivityType.NOTIFICATION, "Alex Johnson",
        ActivityAction("n0", "Reply", needsInput = true), ActivityAction("n1", "Mark as read")) {
        copy(subtitle = "Are we still on for dinner tonight? I booked the table for 8.", appName = "WhatsApp", iconKey = "wa", imageKey = "avatar", sensitive = true)
    }
    private val noteShort get() = act(ActivityType.NOTIFICATION, "Team standup") {
        copy(subtitle = "Moved to 10:30", appName = "Telegram", iconKey = "tg")
    }
    private val noteGrouped get() = note.copy(count = 4)
    private val noteLong get() = act(ActivityType.NOTIFICATION, "Maximilian Alexander Vandenberghe-Christiansen",
        ActivityAction("n0", "Reply", needsInput = true), ActivityAction("n1", "Mark as read"), ActivityAction("n2", "Archive conversation")) {
        copy(subtitle = "This is an intentionally very long message that keeps going well past two lines so the island has to " +
            "ellipsize it instead of growing forever or clipping the last line under the bottom edge.",
            appName = "Very Long Messaging Application Name", iconKey = "wa")
    }
    private val media get() = act(ActivityType.MEDIA, "Blinding Lights") {
        copy(subtitle = "The Weeknd", appName = "YouTube Music", iconKey = "yt", imageKey = "art",
            media = MediaPayload(true, 72_000, now, 1f, 200_000, true, true, true))
    }
    private val mediaPaused get() = media.copy(media = media.media!!.copy(playing = false))
    private val mediaLong get() = media.copy(title = "A Song With An Extremely Long Title (Extended Deluxe Remaster 2026)",
        subtitle = "An Artist Name That Is Also Quite Long feat. Several Guests")
    private val timer get() = act(ActivityType.TIMER, "Pasta",
        ActivityAction("pause", "Pause", ActionStyle.PRIMARY, Glyph.PAUSE), ActivityAction("cancel", "Cancel", glyph = Glyph.CLOSE)) {
        copy(subtitle = "Ends at 7:42 PM", appName = "Timer", glyph = Glyph.TIMER, accent = IslandActivity.ORANGE,
            chrono = Chrono(zeroAtElapsed = now + 254_000, countDown = true, totalMs = 600_000))
    }
    private val timerPaused get() = timer.copy(chrono = Chrono(frozenMs = 254_000, countDown = true, totalMs = 600_000))
    private val timerDone get() = act(ActivityType.TIMER_DONE, "Pasta", ActivityAction("stop", "Stop", ActionStyle.PRIMARY)) {
        copy(subtitle = "Timer done", appName = "Timer", glyph = Glyph.TIMER, accent = IslandActivity.ORANGE, chrono = Chrono(frozenMs = 0))
    }
    private val stopwatch get() = act(ActivityType.STOPWATCH, "Stopwatch",
        ActivityAction("sw-lap", "Lap"), ActivityAction("sw-pause", "Pause", ActionStyle.PRIMARY, Glyph.PAUSE)) {
        copy(appName = "Stopwatch", glyph = Glyph.STOPWATCH, accent = IslandActivity.ORANGE, chrono = Chrono(zeroAtElapsed = now - 3_675_000))
    }
    private val meeting get() = act(ActivityType.COUNTDOWN, "Design review") {
        copy(subtitle = "Starts soon", appName = "Calendar", glyph = Glyph.CALENDAR,
            chrono = Chrono(zeroAtElapsed = now + 420_000, countDown = true, totalMs = 900_000), sensitive = true)
    }
    private val charging get() = act(ActivityType.CHARGING, "Charging · 31°C") { copy(glyph = Glyph.BOLT, accent = IslandActivity.GREEN, progress = 0.64f, trailing = "64%", appName = "Battery") }
    private val full get() = act(ActivityType.CHARGING, "Fully charged") { copy(glyph = Glyph.CHECK, accent = IslandActivity.GREEN, progress = 1f, trailing = "100%") }
    private val lowBattery get() = act(ActivityType.BATTERY, "Low battery") { copy(glyph = Glyph.BATTERY, accent = IslandActivity.RED, progress = 0.12f, trailing = "12%") }
    private val unplugged get() = act(ActivityType.BATTERY, "Unplugged") { copy(glyph = Glyph.BATTERY, accent = IslandActivity.GRAY, progress = 0.64f, trailing = "64%") }
    private val saver get() = act(ActivityType.SYSTEM, "Battery saver on") { copy(glyph = Glyph.LEAF, accent = IslandActivity.YELLOW) }
    private val bt get() = act(ActivityType.BLUETOOTH, "Nothing Ear (2)") { copy(subtitle = "Connected", glyph = Glyph.HEADPHONES, trailing = "80%", appName = "Bluetooth") }
    private val btOff get() = act(ActivityType.BLUETOOTH, "Nothing Ear (2)") { copy(subtitle = "Disconnected", glyph = Glyph.BLUETOOTH, trailing = "Off", appName = "Bluetooth", accent = IslandActivity.GRAY) }
    private val audioOut get() = act(ActivityType.SYSTEM, "USB-C headphones") { copy(trailing = "Audio", glyph = Glyph.SPEAKER) }
    private val nav get() = act(ActivityType.NAVIGATION, "200 m", ActivityAction("n0", "Exit navigation", ActionStyle.DESTRUCTIVE)) {
        copy(subtitle = "Turn right onto MG Road", appName = "Maps", iconKey = "maps", trailing = "9:12 pm", glyph = Glyph.NAV_ARROW)
    }
    /** As Google Maps sends it: the arrival line repeats the trailing time, so only the turn is shown on the left. */
    private val navMaps get() = act(ActivityType.NAVIGATION, "Head west", ActivityAction("n0", "Exit navigation", ActionStyle.DESTRUCTIVE)) {
        copy(subtitle = "Arrive 9:12 pm", appName = "Maps", iconKey = "maps", trailing = "9:12 pm", glyph = Glyph.NAV_ARROW)
    }
    private val screenRec get() = act(ActivityType.RECORDING, "Screen recording") { copy(glyph = Glyph.SCREEN_RECORD, accent = IslandActivity.RED, chrono = Chrono(zeroAtElapsed = now - 42_000)) }
    private val mic get() = act(ActivityType.RECORDING, "Microphone in use") { copy(subtitle = "An app is recording audio", glyph = Glyph.MIC, accent = IslandActivity.ORANGE, chrono = Chrono(zeroAtElapsed = now - 9_000)) }
    private val download get() = act(ActivityType.LIVE, "report-final.pdf", ActivityAction("cancel", "Cancel")) {
        copy(subtitle = "2.4 MB of 6.1 MB", appName = "Chrome", iconKey = "chrome", glyph = Glyph.DOWNLOAD, progress = 0.39f, trailing = "39%")
    }
    private val upload get() = act(ActivityType.LIVE, "Uploading 3 photos") { copy(subtitle = "Google Photos", appName = "Photos", iconKey = "photos", progress = 0.8f, trailing = "80%") }
    private val delivery get() = act(ActivityType.LIVE, "Order on the way") { copy(subtitle = "Arriving in 12 minutes", appName = "Delivery app", iconKey = "food", trailing = "12 min") }
    private val torch get() = act(ActivityType.SYSTEM, "Flashlight", ActivityAction("torch-off", "Turn off", ActionStyle.PRIMARY)) { copy(trailing = "On", glyph = Glyph.FLASHLIGHT, accent = IslandActivity.YELLOW) }
    private val silent get() = act(ActivityType.SYSTEM, "Silent") { copy(trailing = "Silent", glyph = Glyph.BELL_OFF, accent = IslandActivity.ORANGE) }
    private val ring get() = act(ActivityType.SYSTEM, "Ring") { copy(trailing = "Ring", glyph = Glyph.BELL) }
    private val vibrate get() = act(ActivityType.SYSTEM, "Vibrate") { copy(trailing = "Vibrate", glyph = Glyph.VIBRATE) }
    private val dnd get() = act(ActivityType.SYSTEM, "Do Not Disturb") { copy(trailing = "On", glyph = Glyph.MOON, accent = 0xFF8E7CFF) }
    private val wifiOff get() = act(ActivityType.SYSTEM, "Offline") { copy(trailing = "No network", glyph = Glyph.WIFI_OFF, accent = IslandActivity.GRAY) }
    private val wifiOn get() = act(ActivityType.SYSTEM, "Wi-Fi") { copy(trailing = "Connected", glyph = Glyph.WIFI) }
    private val unlockAnim get() = act(ActivityType.AUTH, "") { copy(glyph = Glyph.UNLOCK, persistent = false) }
    private val unlocked get() = act(ActivityType.AUTH, "Unlocked") { copy(glyph = Glyph.UNLOCK, accent = IslandActivity.GREEN) }
    private val authFailed get() = act(ActivityType.AUTH, "Not recognised") { copy(glyph = Glyph.FINGERPRINT, accent = IslandActivity.RED, trailing = "Try again") }
    private val error get() = act(ActivityType.ERROR, "Notification access off") { copy(glyph = Glyph.ERROR, accent = IslandActivity.RED) }

    private class Shot(val category: String, val name: String, val description: String, val state: IslandUiState, val config: RenderConfig = RenderConfig())

    private fun shots(): List<Shot> {
        val out = ArrayList<Shot>()
        fun three(cat: String, label: String, a: IslandActivity, expandedMode: IslandMode = IslandMode.EXPANDED, compactMode: IslandMode = IslandMode.COMPACT) {
            out += Shot(cat, "${label}_compact", "$label, compact", IslandUiState(mode = compactMode, primary = a))
            out += Shot(cat, "${label}_minimal", "$label, minimal", IslandUiState(mode = IslandMode.MINIMAL, primary = a))
            out += Shot(cat, "${label}_expanded", "$label, expanded", IslandUiState(mode = expandedMode, primary = a, expanded = true))
        }
        out += Shot("core", "idle", "Idle pill", IslandUiState(mode = IslandMode.IDLE))
        out += Shot("core", "error", "Error state (a dependency is broken)", IslandUiState(mode = IslandMode.ERROR, primary = error))

        three("calls", "incoming", incoming, IslandMode.INTERACTIVE)
        three("calls", "incoming_voip", incomingVoip, IslandMode.INTERACTIVE)
        three("calls", "ongoing", ongoing)
        three("calls", "missed", missed, IslandMode.NOTIFICATION)

        three("music", "playing", media)
        three("music", "paused", mediaPaused)
        three("music", "long_text", mediaLong)
        out += Shot("music", "playing_dots_waveform", "Dots waveform style", IslandUiState(mode = IslandMode.COMPACT, primary = media), RenderConfig(waveform = WaveformStyle.DOTS))
        val video = mediaPaused.copy(id = "media:video:1", appName = "Video", title = "Playback controls",
            subtitle = "", imageKey = null, media = mediaPaused.media!!.copy(playbackKnown = false, durationMs = 0))
        out += Shot("music", "buttons_only", "Media buttons without a reported playback state",
            IslandUiState(mode = IslandMode.INTERACTIVE, primary = video, expanded = true))
        out += Shot("music", "landscape_dual", "Landscape media with a second player",
            IslandUiState(mode = IslandMode.DUAL, primary = media, secondary = video, landscape = true))
        out += Shot("music", "no_progress", "Expanded without progress bar", IslandUiState(mode = IslandMode.EXPANDED, primary = media, expanded = true), RenderConfig(showProgress = false))

        out += Shot("notifications", "message", "Message preview", IslandUiState(mode = IslandMode.NOTIFICATION, primary = note, expanded = true))
        out += Shot("notifications", "message_queued", "Preview with more queued", IslandUiState(mode = IslandMode.NOTIFICATION, primary = noteShort, expanded = true, queued = 2))
        out += Shot("notifications", "message_grouped", "Grouped (4 messages)", IslandUiState(mode = IslandMode.NOTIFICATION, primary = noteGrouped, expanded = true))
        out += Shot("notifications", "message_long", "Long sender, app and body text", IslandUiState(mode = IslandMode.NOTIFICATION, primary = noteLong, expanded = true))
        out += Shot("notifications", "message_redacted", "Lock screen: content redacted", IslandUiState(mode = IslandMode.NOTIFICATION, primary = note, expanded = true, redact = true, locked = true))
        for ((pn, pal) in listOf("light" to IslandPalette.Light, "dark" to IslandPalette.Dark, "contrast" to IslandPalette.HighContrast)) {
            val cfg = RenderConfig(expandedPalette = pal)
            out += Shot("themes", "${pn}_message", "Message, $pn card", IslandUiState(mode = IslandMode.NOTIFICATION, primary = note, expanded = true), cfg)
            out += Shot("themes", "${pn}_music", "Music, $pn card", IslandUiState(mode = IslandMode.EXPANDED, primary = media, expanded = true), cfg)
            out += Shot("themes", "${pn}_call", "Incoming call, $pn card", IslandUiState(mode = IslandMode.INTERACTIVE, primary = incoming, expanded = true), cfg)
            out += Shot("themes", "${pn}_timer", "Timer, $pn card", IslandUiState(mode = IslandMode.EXPANDED, primary = timer, expanded = true), cfg)
            out += Shot("themes", "${pn}_nav", "Navigation, $pn card", IslandUiState(mode = IslandMode.EXPANDED, primary = navMaps, expanded = true), cfg)
        }
        for ((an, acc) in listOf("nothing_red" to 0xFFD71921.toInt(), "custom_blue" to 0xFF0A84FF.toInt(), "material_you" to 0xFFB6C4FF.toInt())) {
            val cfg = RenderConfig(themeAccent = acc)
            out += Shot("accents", "${an}_message", "Message, $an accent", IslandUiState(mode = IslandMode.NOTIFICATION, primary = note, expanded = true), cfg)
            out += Shot("accents", "${an}_music", "Music, $an accent", IslandUiState(mode = IslandMode.EXPANDED, primary = media, expanded = true), cfg)
        }
        out += Shot("notifications", "message_no_actions", "Actions hidden in settings", IslandUiState(mode = IslandMode.NOTIFICATION, primary = note, expanded = true), RenderConfig(showActions = false))
        three("notifications", "short", noteShort, IslandMode.NOTIFICATION)

        three("timers", "timer", timer)
        three("timers", "timer_paused", timerPaused)
        three("timers", "timer_done", timerDone, IslandMode.INTERACTIVE)
        three("timers", "stopwatch_hours", stopwatch)
        three("timers", "meeting_countdown", meeting)
        out += Shot("timers", "timer_plain_digits", "Dot-matrix digits off", IslandUiState(mode = IslandMode.EXPANDED, primary = timer, expanded = true), RenderConfig(dotDigits = false))

        out += Shot("battery", "charging", "Charging animation", IslandUiState(mode = IslandMode.CHARGING, primary = charging))
        three("battery", "charging", charging)
        three("battery", "fully_charged", full)
        three("battery", "low", lowBattery, IslandMode.NOTIFICATION)
        three("battery", "unplugged", unplugged)
        three("battery", "saver", saver)

        for ((key, model) in mapOf(
            "air6_pro" to "realme Buds Air6 Pro", "nothing" to "Nothing Ear (a) Yellow",
            "stem" to "AirPods Pro", "buds" to "Galaxy Buds2 Pro Black",
            "headphones" to "WH-1000XM5", "speaker" to "JBL Flip 6 Blue",
        )) {
            val style = AccessoryStyle.resolve(model, null)
            val card = bt.copy(title = model, persistent = false, glyph = Glyph.BLUETOOTH, popup = true, accessory = style, progress = 1f, trailing = "100%")
            val state = IslandUiState(mode = IslandMode.NOTIFICATION, expanded = true, primary = card)
            out += Shot("bluetooth", key, model, state)
            if (key == "air6_pro") {
                out += Shot("bluetooth", "air6_parts", "Independent left, right and case readings",
                    state.copy(primary = card.copy(earbudBattery = EarbudBattery(left = 82, right = 19, case = 100))))
                out += Shot("bluetooth", "air6_open", "Long name with unknown case level",
                    state.copy(primary = card.copy(title = "My favourite realme Buds Air 6 Pro",
                        earbudBattery = EarbudBattery(left = 100, right = 98))), RenderConfig(expandedPalette = IslandPalette.Light))
                out += Shot("bluetooth", "air6_waiting", "Only the overall reading is available",
                    state.copy(primary = card.copy(earbudBattery = EarbudBattery())))
                out += Shot("bluetooth", "long_name", "Renamed earbuds", state.copy(primary = card.copy(
                    title = "My favourite realme Buds Air 6 Pro", progress = 0.15f, trailing = "15%")))
                val waiting = card.copy(progress = null, trailing = "Connected")
                out += Shot("bluetooth", "no_battery", "Waiting for battery level", state.copy(primary = waiting),
                    RenderConfig(expandedPalette = IslandPalette.Light))
                out += Shot("bluetooth", "empty", "Discharged earbuds", state.copy(primary = card.copy(progress = 0f, trailing = "0%")))
                out += Shot("bluetooth", "battery_off", "Battery display disabled", state.copy(primary = waiting.copy(showAccessoryBattery = false)))
                out += Shot("bluetooth", "air6_compact", "Compact earbuds", IslandUiState(mode = IslandMode.COMPACT, primary = card.copy(popup = false)))
            }
        }
        three("bluetooth", "connected", bt)
        three("bluetooth", "disconnected", btOff)
        three("bluetooth", "audio_output", audioOut)

        three("navigation", "turn", nav)
        three("navigation", "maps_style", navMaps)

        three("recording", "screen", screenRec)
        three("recording", "microphone", mic)

        three("live", "download", download)
        three("live", "upload", upload)
        three("live", "delivery", delivery)

        three("system", "flashlight", torch)
        three("system", "silent", silent)
        three("system", "ring", ring)
        three("system", "vibrate", vibrate)
        three("system", "dnd", dnd)
        three("system", "offline", wifiOff)
        three("system", "wifi", wifiOn)

        three("auth", "unlocked", unlocked)
        three("auth", "unlock_animation", unlockAnim)
        three("auth", "failed", authFailed)

        fun dual(name: String, a: IslandActivity, b: IslandActivity) {
            out += Shot("multiple", "split_$name", "Split: ${a.type} + ${b.type}", IslandUiState(mode = IslandMode.DUAL, primary = a, secondary = b, stack = listOf(a, b)))
        }
        dual("timer_music", timer, media)
        dual("call_music", ongoing, media)
        dual("nav_charging", nav, charging)
        dual("timer_stopwatch", timer, stopwatch)
        dual("recording_nav", screenRec, nav)
        out += Shot("multiple", "multiple_badge", "Three or more: bubble and count badge",
            IslandUiState(mode = IslandMode.MULTIPLE, primary = nav, secondary = media, stack = listOf(nav, media, timer, download)))
        out += Shot("multiple", "multiple_badge_no_red", "Badge with red accent off",
            IslandUiState(mode = IslandMode.MULTIPLE, primary = nav, secondary = media, stack = listOf(nav, media, timer, download)), RenderConfig(alertAccent = null))
        out += Shot("multiple", "stack_list", "Expanded activity stack",
            IslandUiState(mode = IslandMode.EXPANDED, primary = timer, stack = listOf(incoming, nav, timer, media, download), showingStack = true))
        out += Shot("multiple", "incoming_over_music", "Incoming call interrupting music",
            IslandUiState(mode = IslandMode.INTERACTIVE, primary = incoming, secondary = media, stack = listOf(incoming, media), expanded = true))

        out += Shot("options", "outline", "Outline on", IslandUiState(mode = IslandMode.COMPACT, primary = media), RenderConfig(outline = true))
        out += Shot("options", "scale_large", "Size scale 1.2", IslandUiState(mode = IslandMode.COMPACT, primary = timer), RenderConfig(scale = 1.2f))
        out += Shot("options", "scale_small", "Size scale 0.85", IslandUiState(mode = IslandMode.COMPACT, primary = timer), RenderConfig(scale = 0.85f))
        out += Shot("options", "red_accent_off_recording", "Red accent off: recording", IslandUiState(mode = IslandMode.EXPANDED, primary = screenRec, expanded = true), RenderConfig(alertAccent = null))
        out += Shot("options", "reduced_motion_charging", "Reduced motion: charging (static)", IslandUiState(mode = IslandMode.CHARGING, primary = charging), RenderConfig(reducedMotion = true))
        out += Shot("options", "reduced_motion_call", "Reduced motion: incoming call (static ring)", IslandUiState(mode = IslandMode.INTERACTIVE, primary = incoming, expanded = true), RenderConfig(reducedMotion = true))
        out += Shot("options", "wide_margin", "Expanded margin 24 dp", IslandUiState(mode = IslandMode.NOTIFICATION, primary = note, expanded = true), RenderConfig(expandedMarginDp = 24))
        out += Shot("options", "landscape", "Landscape notification", IslandUiState(mode = IslandMode.NOTIFICATION, primary = noteShort, expanded = true, landscape = true))
        return out
    }

    @Test
    fun renderGallery() {
        val root = File(ctx.filesDir, "gallery").apply { deleteRecursively(); mkdirs() }
        // Nothing Phone (2a): 1084 x 2412 px, camera at (540, 62), r = 29 px.
        val w = 1084; val h = 1000
        val geometry = CutoutGeometry(540.25f, 62.25f, 29.25f, w, 2412, true)
        val manifest = StringBuilder("category\tname\tdescription\tissues\n")
        val failures = ArrayList<String>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            for (shot in shots()) {
                val v = IslandRenderer(ctx, images)
                v.screenSpace = false
                v.config = shot.config
                v.geometry = if (shot.state.landscape) CutoutGeometry(1206f, 0f, 0f, 2412, w, false) else geometry
                v.maxHalfWidth = 226.7f
                // Measured on the phone: clock ends at x=147, icons start at x=781 (camera at 540).
                v.maxLeftWidth = 540.25f - 147f - 16f
                v.screenCornerRadius = 132f // Display.getRoundedCorner on the phone
                val vw = if (shot.state.landscape) 2412 else w
                v.measure(View.MeasureSpec.makeMeasureSpec(vw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                v.layout(0, 0, vw, h)
                v.show(shot.state)
                val bmp = Bitmap.createBitmap(vw, h, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                c.drawColor(BG)
                // Status bar reference drawn under the island (clock left, icons right), as on the phone:
                // an expanded card covers it instead of having the text printed on top of the card.
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 40f }
                if (!shot.state.landscape) { c.drawText("9:41", 60f, 78f, p); c.drawText("▂▄▆ 84%", 860f, 78f, p) }
                v.draw(c)
                val pal = if (shot.state.expanded || shot.state.showingStack) shot.config.expandedPalette else IslandPalette.Black
                val issues = check(bmp, v.shapeBounds(), geometry, shot.state, pal)
                val dir = File(root, shot.category).apply { mkdirs() }
                File(dir, "${shot.name}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
                manifest.append("${shot.category}\t${shot.name}\t${shot.description}\t${issues.joinToString("; ")}\n")
                if (issues.isNotEmpty()) failures += "${shot.category}/${shot.name}: ${issues.joinToString("; ")}"
            }
        }
        File(root, "manifest.tsv").writeText(manifest.toString())
        assertTrue("Layout problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    /**
     * A phone shape to try the island on: screen size, density, camera hole (centre + radius, as Android's
     * DisplayCutout would report it) and screen corner radius. Values are typical for each kind of phone.
     */
    private class Profile(val name: String, val w: Int, val h: Int, val dpi: Int, val cx: Float, val cy: Float, val r: Float,
                          val corner: Float, val detected: Boolean = true)

    private val profiles = listOf(
        Profile("nothing_2a", 1084, 2412, 420, 540.25f, 62.25f, 29.25f, 132f),
        Profile("pixel_centre_hole", 1080, 2400, 420, 540f, 58f, 26f, 120f),
        Profile("samsung_a_centre_hole", 1080, 2340, 450, 540f, 52f, 24f, 95f),
        Profile("small_720p", 720, 1600, 320, 360f, 40f, 18f, 70f),
        Profile("large_1440p", 1440, 3200, 560, 720f, 84f, 38f, 160f),
        Profile("wide_notch", 1080, 2280, 440, 540f, 40f, 40f, 90f),
        Profile("huge_notch_reported", 1084, 2412, 375, 542f, 43f, 189f, 132f),
        Profile("corner_hole_left", 1080, 2400, 420, 92f, 66f, 30f, 120f),
        Profile("no_cutout", 1080, 2400, 420, 540f, 0f, 0f, 0f, detected = false),
    )

    private val profileShots = listOf("core/idle", "timers/timer_compact", "music/playing_compact", "battery/charging_compact",
        "multiple/split_timer_music", "bluetooth/long_name", "bluetooth/air6_parts", "bluetooth/air6_open",
        "notifications/message", "notifications/message_long", "music/playing_expanded",
        "calls/incoming_expanded", "navigation/maps_style_expanded", "timers/timer_expanded", "multiple/stack_list")

    @Test
    fun renderDeviceProfiles() {
        val root = File(ctx.filesDir, "devices").apply { deleteRecursively(); mkdirs() }
        val manifest = StringBuilder("category\tname\tdescription\tissues\n")
        val failures = ArrayList<String>()
        val byName = shots().associateBy { "${it.category}/${it.name}" }
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            for (pf in profiles) {
                // The renderer reads density from its context, so each profile gets its own.
                val pctx = ctx.createConfigurationContext(android.content.res.Configuration(ctx.resources.configuration).apply { densityDpi = pf.dpi })
                val dens = pf.dpi / 160f
                // No cutout reported: the service falls back to a pill 14 dp from the top, 10 dp "radius".
                // Same rule as the app: centre camera -> around it; corner camera or none -> plain pill at the top centre.
                val g = CutoutGeometry.forCutout(if (pf.detected) pf.cx else null, pf.cy, pf.r, pf.w, pf.h, dens)
                // Status bar: clock on the left of a centre camera (~13.5% of the width), none left of a corner one.
                val clockEnd = if (g.cx > pf.w / 3f) pf.w * 0.136f else 0f
                for (key in profileShots) {
                    val shot = byName[key] ?: continue
                    val v = IslandRenderer(pctx, images)
                    v.screenSpace = false
                    v.config = shot.config
                    v.geometry = g
                    v.maxHalfWidth = 226.7f / 1084f * pf.w
                    v.maxLeftWidth = (g.cx - clockEnd - 16 * dens).coerceAtLeast(0f)
                    v.screenCornerRadius = pf.corner
                    val vh = (pf.w * 0.95f).toInt()
                    v.measure(View.MeasureSpec.makeMeasureSpec(pf.w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(vh, View.MeasureSpec.EXACTLY))
                    v.layout(0, 0, pf.w, vh)
                    v.show(shot.state)
                    val bmp = Bitmap.createBitmap(pf.w, vh, Bitmap.Config.ARGB_8888)
                    val c = Canvas(bmp)
                    c.drawColor(BG)
                    v.draw(c)
                    val pal = if (shot.state.expanded || shot.state.showingStack) shot.config.expandedPalette else IslandPalette.Black
                    val issues = ArrayList(check(bmp, v.shapeBounds(), g, shot.state, pal, dens))
                    // The island must stay on the screen, clear of the rounded corners' straight-edge inset.
                    v.shapeBounds().forEach { r -> if (r.left < 0f || r.right > pf.w) issues += "off screen (${r.left.toInt()}..${r.right.toInt()} of ${pf.w})" }
                    // Mark the camera so the images show where the lens is.
                    if (pf.detected) c.drawCircle(pf.cx, pf.cy, pf.r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF202020.toInt(); style = Paint.Style.STROKE; strokeWidth = 3f })
                    val dir = File(root, pf.name).apply { mkdirs() }
                    val name = key.replace('/', '_')
                    File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bmp.recycle()
                    manifest.append("${pf.name}\t$name\t${shot.description}\t${issues.joinToString("; ")}\n")
                    if (issues.isNotEmpty()) failures += "${pf.name}/$name: ${issues.joinToString("; ")}"
                }
            }
        }
        File(root, "manifest.tsv").writeText(manifest.toString())
        assertTrue("Layout problems on other phones:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    /** Pixel checks on the island drawn over a flat background, before any reference text is added. */
    private fun check(bmp: Bitmap, shapes: List<RectF>, g: CutoutGeometry, s: IslandUiState, pal: IslandPalette,
                      density: Float = ctx.resources.displayMetrics.density): List<String> {
        // "Content" = clearly different from what's behind it: the card colour at the edges, the lens ring under the camera.
        val edgeRef = pal.surface
        val lensRef = if (pal.light) Color.BLACK else pal.surface
        val issues = ArrayList<String>()
        val main = shapes.firstOrNull() ?: return issues
        // The battery body is above the percentage and must remain visible even before a reading.
        val card = s.primary
        if (card?.type == ActivityType.BLUETOOTH && card.popup && s.expanded && card.earbudBattery == null) {
            var outline = false
            var fill = false
            val level = card.progress
            val tint = pal.accent(if (level != null && level <= 0.2f) IslandRenderer.RED else IslandRenderer.GREEN)
            for (y in (main.bottom - 80 * density).toInt()..(main.bottom - 57 * density).toInt()) {
                for (x in (main.right - 65 * density).toInt()..(main.right - 26 * density).toInt()) {
                    val pixel = bmp.getPixel(x, y)
                    if (pixel == pal.secondary) outline = true
                    if (pixel == tint) fill = true
                }
            }
            if (outline != card.showAccessoryBattery) issues += "wrong accessory battery visibility"
            if (fill != (card.showAccessoryBattery && level != null && level > 0f)) issues += "wrong accessory battery fill"
        }
        // 1. Visible content touching the inside edge of the main shape (= cut off by the rounded clip).
        val band = 3
        // Only the straight top and bottom edges, between the rounded ends.
        // Same radius the renderer uses: capsule ends, or Apple's 44 pt corners on expanded cards (plus a margin).
        val pt = minOf(g.screenW, g.screenH) / 393f
        val corner = minOf(main.height() / 2f, IslandRenderer.EXPANDED_RADIUS * density) + 4f
        val x0 = (main.left + corner).toInt(); val x1 = (main.right - corner).toInt()
        var edgeHits = 0
        for (x in x0 until x1 step 2) {
            // The lens ring on light cards sits at the top edge by design (the camera is physically there).
            if (pal.light && !s.landscape && abs(x - g.cx) <= g.r + 4 * density) continue
            for (dy in 2..band) {
                if (differs(bmp, x, (main.top + dy).toInt(), edgeRef)) edgeHits++
                if (differs(bmp, x, (main.bottom - 1 - dy).toInt(), edgeRef)) edgeHits++
            }
        }
        if (edgeHits > 4) issues += "content touches top/bottom edge ($edgeHits px)"
        // 2. Content under the camera hole (it would be hidden by the lens). Portrait only.
        if (!s.landscape && g.detected && main.contains(g.cx, g.cy)) {
            var hidden = 0
            val rr = g.r - 2
            for (y in (g.cy - rr).toInt()..(g.cy + rr).toInt()) for (x in (g.cx - rr).toInt()..(g.cx + rr).toInt()) {
                if (hypot(x - g.cx, y - g.cy) <= rr && main.contains(x.toFloat(), y.toFloat()) && differs(bmp, x, y, lensRef)) hidden++
            }
            if (hidden > 6) issues += "content under the camera ($hidden px)"
        }
        return issues
    }

    private fun dp(v: Float) = v * ctx.resources.displayMetrics.density

    /** True for a pixel that is clearly not the black island surface. */
    private fun differs(b: Bitmap, x: Int, y: Int, ref: Int): Boolean {
        if (x !in 0 until b.width || y !in 0 until b.height) return false
        val p = b.getPixel(x, y)
        return abs(Color.red(p) - Color.red(ref)) + abs(Color.green(p) - Color.green(ref)) + abs(Color.blue(p) - Color.blue(ref)) > 3 * 70
    }

    private companion object { const val BG = 0xFFE9E9EE.toInt() }
}

package dev.island.widgets

import android.graphics.Paint
import dev.island.model.Glyph
import dev.island.model.WidgetKind
import dev.island.overlay.AccessoryPart
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.roundToInt

internal object RenderersBatteryMusic {
    fun draw(
        scope: WidgetPrimitives.CanvasScope,
        kind: WidgetKind,
        snap: WidgetSnapshot,
    ) = when (kind) {
        WidgetKind.BATTERY_RING -> batteryRing(scope, snap)
        WidgetKind.BATTERY_LED_METER -> batteryLed(scope, snap)
        WidgetKind.BATTERY_DASHBOARD -> batteryDashboard(scope, snap)
        WidgetKind.BATTERY_EARBUDS -> batteryEarbuds(scope, snap)
        WidgetKind.MUSIC_VINYL -> musicVinyl(scope, snap)
        WidgetKind.MUSIC_ARTWORK -> musicArtwork(scope, snap)
        WidgetKind.MUSIC_WAVEFORM -> musicWaveform(scope, snap)
        WidgetKind.MUSIC_COMPACT_CONTROLS -> musicCompact(scope, snap)
        WidgetKind.MUSIC_TIMELINE -> musicTimeline(scope, snap)
        else -> Unit
    }

    private fun batteryDetail(snap: WidgetSnapshot): String {
        val b = snap.battery
        return when {
            b.charging && b.level >= 100 -> "Fully charged"
            b.charging && b.timeToFullMs > 0 -> "Full in ${formatDuration(b.timeToFullMs)}"
            b.charging -> b.pluggedLabel
            b.powerSave -> "Battery saver"
            else -> "Battery"
        }
    }

    private fun formatDuration(ms: Long): String {
        val min = TimeUnit.MILLISECONDS.toMinutes(ms).coerceAtLeast(1)
        val h = min / 60
        val m = min % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    private fun batteryRing(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val b = snap.battery
        val tint = if (!b.charging && b.level <= 20) p.accent else p.fg
        val v = style.variantIndex
        if (h < 115f) {
            val r = (h - 22f) / 2f
            val cx = 14f + r
            if (v == 1) arcRing(cx, h / 2f, r, 3.8f, b.level / 100f, tint)
            else ring(cx, h / 2f, r, 24, b.level / 100f, tint, 2f)
            if (w >= 240f) {
                val tx = cx + r + 14f
                val lx = tx + min(86f, (w - tx) * 0.44f)
                val lw = w - lx - 16f
                dots("${b.level}%", tx, h / 2f + 9f, 27f, p.fg, lx - tx - 9f, align = Paint.Align.LEFT)
                label(batteryDetail(snap), lx, h / 2f - 4f, 12f, p.dim, medium, maxW = lw)
                ledStrip(lx, h / 2f + 5f, lw, 7f, 12, b.level / 100f, tint, gapDp = 2.5f)
            } else {
                val tx = cx + r + 12f
                val tw = (w - tx - 10f).coerceAtLeast(24f)
                dots("${b.level}%", tx, h * 0.55f, 20f, p.fg, tw, align = Paint.Align.LEFT)
                label(batteryDetail(snap), tx, h - 14f, 9.5f, p.dim, maxW = tw)
            }
        } else {
            val size = min(w, h)
            val cx = w / 2f
            val cy = h / 2f - 6f
            val r = size / 2f - 22f
            when (v) {
                1 -> arcRing(cx, cy, r, 4.5f, b.level / 100f, tint)
                2 -> {
                    ring(cx, cy, r, 36, b.level / 100f, tint, 2.4f)
                    val tf = ((b.tempC ?: 25f) / 50f).coerceIn(0.1f, 1f)
                    arcRing(cx, cy, r * 0.72f, 2.5f, tf, p.accent)
                }
                3 -> radialGauge(cx, cy + 4f, r, b.level / 100f, tint, 18)
                else -> ring(cx, cy, r, 36, b.level / 100f, tint, 2.5f)
            }
            dots("${b.level}", cx, cy + r * 0.28f, r * 0.85f, if (b.level <= 20 && !b.charging) p.accent else p.fg, r * 1.45f)
            if (b.charging) glyph(Glyph.BOLT, cx, cy - r * 0.48f, 13f, p.accent)
            else label("%", cx, cy - r * 0.36f, 11.5f, p.dim, medium, align = Paint.Align.CENTER)
            label(batteryDetail(snap), cx, h - 12f, 11.5f, p.dim, maxW = w - 16f, align = Paint.Align.CENTER)
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun batteryLed(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val b = snap.battery
        val pad = 16f
        val v = style.variantIndex
        val on = if (b.level <= 20 && !b.charging) p.accent else p.fg
        if (v == 1 && h >= 130f) { // Vertical Stack
            tag("POWER", pad, pad + 9f)
            dots("${b.level}%", pad, h * 0.56f, 34f, p.fg, w * 0.5f, align = Paint.Align.LEFT)
            label(batteryDetail(snap), pad, h - pad, 12f, p.dim, maxW = w * 0.55f)
            val cols = 10
            val bw = 24f
            val segH = ((h - 2 * pad - 24f) / cols).coerceAtLeast(3f)
            val bx = w - pad - bw
            val lit = (b.level / 10f).roundToInt()
            for (i in 0 until cols) {
                val idxFromBottom = cols - 1 - i
                val y = pad + i * (segH + 2.2f)
                fill.color = if (idxFromBottom < lit) on else p.off
                c.drawRoundRect(d(bx), d(y), d(bx + bw), d(y + segH - 1f), d(2f), d(2f), fill)
            }
        } else {
            tag("BATTERY · ${b.pluggedLabel.uppercase()}", pad, pad + 9f)
            val segments = if (v == 2) 10 else 16
            val barH = if (h < 115f) 14f else 22f
            val barY = if (h < 115f) h * 0.55f else h * 0.44f
            ledStrip(pad, barY, w - 2 * pad - 68f, barH, segments, b.level / 100f, on, gapDp = 3.5f)
            dots("${b.level}%", w - pad, barY + barH - 2f, 22f, p.fg, 64f, align = Paint.Align.RIGHT)
            if (h >= 120f) label(batteryDetail(snap), pad, h - pad, 12f, p.dim, maxW = w - 2 * pad)
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun batteryDashboard(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val b = snap.battery
        val pad = if (h < 115f) 11f else 16f
        val wideRow = h < 115f && w >= 240f
        if (wideRow) tag("POWER", pad, h / 2f - 9f, 72f)
        else tag("POWER TELEMETRY", pad, pad + 9f)
        if (h < 115f) {
            dots("${b.level}%", pad, if (wideRow) h / 2f + 18f else h * 0.72f, 26f, p.fg, if (wideRow) 74f else 65f, align = Paint.Align.LEFT)
            if (w >= 240f) {
                val cells = listOf(
                    "TEMP" to (b.tempC?.let { "%.1f°C".format(it) } ?: "--"),
                    "VOLT" to if (b.voltageMv > 0) "%.2fV".format(b.voltageMv / 1000f) else "--",
                    "RATE" to (b.watts?.let { "%.1fW".format(it) } ?: b.pluggedLabel),
                )
                val sx = pad + 78f
                val cw = (w - sx - pad - 12f) / 3f
                val ch = (h - 18f).coerceAtMost(52f)
                val top = (h - ch) / 2f
                cells.forEachIndexed { idx, (k, v) ->
                    val l = sx + idx * (cw + 6f)
                    fill.color = p.chip
                    c.drawRoundRect(d(l), d(top), d(l + cw), d(top + ch), d(8f), d(8f), fill)
                    label(k, l + cw / 2, h / 2f - 4f, 9f, p.dim, medium, maxW = cw - 6f, align = Paint.Align.CENTER)
                    label(v, l + cw / 2, h / 2f + 13f, 12f, p.fg, medium, maxW = cw - 6f, align = Paint.Align.CENTER)
                }
            } else {
                val info = listOfNotNull(
                    b.tempC?.let { "%.1f°C".format(it) },
                    if (b.voltageMv > 0) "%.2fV".format(b.voltageMv / 1000f) else null,
                ).joinToString(" · ").ifBlank { b.pluggedLabel }
                label(info, w - pad, h * 0.68f, 10f, p.dim, maxW = w - pad * 2 - 72f, align = Paint.Align.RIGHT)
            }
            hit("open", 0f, 0f, w, h)
            return
        }
        dots("${b.level}%", pad, pad + 48f, 32f, p.fg, w * 0.45f, align = Paint.Align.LEFT)
        val badgeText = if (b.charging) "CHARGING" else if (b.powerSave) "SAVER" else "ON BATTERY"
        statusBadge(badgeText, w - pad - 86f, pad + 18f, if (b.charging) p.accent else p.chip, if (b.charging) p.onAccent else p.fg)
        val cells = listOf(
            "TEMP" to (b.tempC?.let { "%.1f°C".format(it) } ?: "--"),
            "VOLT" to if (b.voltageMv > 0) "%.2fV".format(b.voltageMv / 1000f) else "--",
            "RATE" to (b.watts?.let { "%.1fW".format(it) } ?: b.pluggedLabel),
        )
        val cw = (w - 2 * pad - 12f) / 3f
        val top = h - pad - 44f
        cells.forEachIndexed { idx, (k, v) ->
            val l = pad + idx * (cw + 6f)
            fill.color = p.chip
            c.drawRoundRect(d(l), d(top), d(l + cw), d(top + 44f), d(10f), d(10f), fill)
            label(k, l + 8f, top + 14f, 9f, p.dim, medium, maxW = cw - 12f)
            label(v, l + 8f, top + 34f, 13f, p.fg, medium, maxW = cw - 12f)
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun batteryEarbuds(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val bt = snap.bluetooth
        val pad = 16f
        if (!bt.permissionGranted || !bt.connected) {
            val msg = if (!bt.permissionGranted) "Grant Bluetooth access" else "No Bluetooth audio connected"
            if (h < 115f) {
                glyph(Glyph.BLUETOOTH, 26f, h / 2, 21f, p.dim)
                tag("AUDIO BATTERY", 46f, h / 2 - 5f)
                val detail = if (w >= 240f) msg else if (bt.permissionGranted) "Disconnected" else "Grant access"
                label(detail, 46f, h / 2 + 14f, 12f, p.fg)
            } else {
                tag("AUDIO BATTERY", pad, pad + 9f)
                glyph(Glyph.BLUETOOTH, w / 2f, h * 0.48f, 26f, p.dim)
                label(msg, w / 2f, h - pad - 4f, 12f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
            }
            hit("action:bt_settings", 0f, 0f, w, h)
            return
        }
        val short = h < 115f
        val cp = if (short) 10f else pad
        tag(bt.name, cp, cp + 9f)
        val parts = bt.parts
        if (short) {
            if (parts != null && (parts.left != null || parts.right != null || parts.case != null)) {
                val cols = listOf(AccessoryPart.LEFT to parts.left, AccessoryPart.CASE to parts.case, AccessoryPart.RIGHT to parts.right)
                val cw = (w - 2 * cp) / 3f
                val cy = (h + 14f) / 2f
                cols.forEachIndexed { index, (part, pct) ->
                    val center = cp + (index + 0.5f) * cw
                    val color = if ((pct ?: 100) <= 20) p.accent else p.fg
                    val value = pct?.let { "$it%" } ?: "—"
                    if (cw >= 78f) {
                        earbudPart(bt.style, part, center - 22f, cy, min(h - 30f, 34f))
                        label(part.name, center, cy - 4f, 9f, p.dim, medium)
                        dots(value, center, cy + 13f, 15f, color, cw / 2f - 2f, align = Paint.Align.LEFT)
                    } else {
                        earbudPart(bt.style, part, center, cy - 6f, min(24f, h - 44f))
                        val key = if (part == AccessoryPart.CASE) "C" else part.name.take(1)
                        label("$key $value", center, h - 9f, 10.5f, color, medium, cw - 1f, Paint.Align.CENTER)
                    }
                }
            } else {
                val size = (h - 32f).coerceIn(24f, 44f)
                earbudsIllustration(bt.style, cp, (h + 14f - size) / 2, size)
                val x = cp + size + 10f
                val level = bt.overallBattery
                label(level?.let { "$it% battery" } ?: "Connected", x, h / 2f + 12f, 13f, p.fg, medium)
                if (level != null && w > 220f) ledStrip(x + 90f, h / 2f + 4f, w - x - 105f, 7f, 10, level / 100f, p.fg)
            }
            hit("action:bt_settings", 0f, 0f, w, h)
            return
        }
        val artSize = min(68f, h - pad * 2 - 22f).coerceAtLeast(36f)
        earbudsIllustration(bt.style, pad, pad + 20f, artSize)
        val rx = pad + artSize + 14f
        val rw = (w - rx - pad).coerceAtLeast(40f)
        if (parts != null && (parts.left != null || parts.right != null || parts.case != null)) {
            val cols = listOf("L" to parts.left, "CASE" to parts.case, "R" to parts.right)
            val cw = rw / 3f
            val cy = h * 0.56f
            cols.forEachIndexed { idx, (lbl, pct) ->
                val cx = rx + cw * (idx + 0.5f)
                val r = min(cw * 0.36f, 22f)
                ring(cx, cy, r, 16, (pct ?: 0) / 100f, if ((pct ?: 100) <= 20) p.accent else p.fg, 1.8f)
                dots(pct?.let { "$it%" } ?: "--", cx, cy + 5f, 11.5f, p.fg, r * 1.5f)
                label(lbl, cx, cy + r + 15f, 9.5f, p.dim, medium, maxW = cw, align = Paint.Align.CENTER)
            }
        } else {
            val level = bt.overallBattery
            dots(level?.let { "$it%" } ?: "CONNECTED", rx, h * 0.60f, 28f, p.fg, rw, align = Paint.Align.LEFT)
            if (level != null) ledStrip(rx, h - pad - 12f, rw, 8f, 12, level / 100f, p.fg)
        }
        hit("action:bt_settings", 0f, 0f, w, h)
    }

    // Keep each player's own layout even before a media session is available.
    private val idleMusic = WidgetArt.Music(
        app = "Music", title = "Nothing playing", artist = "", art = null, playing = false,
        progress = null, canPrev = false, canNext = false,
    )

    private fun musicVinyl(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val m = snap.music ?: idleMusic
        val pad = 14f
        val control = if (!m.playbackKnown) Glyph.PLAY_PAUSE else if (m.playing) Glyph.PAUSE else Glyph.PLAY
        if (h < 115f) {
            val narrow = w < 224f
            val r = min((h - 20f) / 2f, if (narrow) 18f else 32f)
            val cx = (if (narrow) 10f else pad) + r
            val cy = h / 2f
            vinylDisc(cx, cy, r, m.art, m.playing)
            val tx = cx + r + if (narrow) 7f else 12f
            val tw = w - tx - 54f
            val progress = m.progress?.takeIf { h >= 76f && tw >= 60f }
            compactTrack(m, tx, tw, cy - if (progress == null) 0f else 6f)
            progress?.let { dotRow(tx, tx + tw, h - 12f, it, p.accent, dotR = 1.8f) }
            hit("open", 0f, 0f, w - 52f, h)
            circleButton("media:play", control, w - 30f, cy, 18f, true)
        } else if (w < 230f) {
            val r = 22f
            val cx = pad + r
            val cy = pad + r
            vinylDisc(cx, cy, r, m.art, m.playing)
            val tx = pad + 2 * r + 12f
            val tw = (w - tx - pad).coerceAtLeast(20f)
            tag(m.app, tx, pad + 8f, tw)
            label(m.title.ifBlank { "Unknown" }, tx, pad + 27f, 14.5f, p.fg, medium, maxW = tw)
            label(m.artist, tx, pad + 44f, 12f, p.dim, maxW = tw)
            hit("open", 0f, 0f, w, pad + 2 * r + 8f)
            val by = h - pad - 20f
            m.progress?.let { dotRow(pad + 2f, w - pad - 2f, by - 30f, it, p.fg) }
            val mid = w / 2f
            val gap = min(46f, (w - 2 * pad) / 3f)
            circleButton("media:prev", Glyph.PREV, mid - gap, by, 16f, false)
            circleButton("media:play", control, mid, by, 19f, true)
            circleButton("media:next", Glyph.NEXT, mid + gap, by, 16f, false)
        } else {
            val r = ((h - 2 * pad) / 2f).coerceIn(22f, 62f)
            val cx = pad + r
            val cy = h / 2f
            vinylDisc(cx, cy, r, m.art, m.playing)
            hit("open", 0f, 0f, cx + r + 4f, h)
            val tx = cx + r + 14f
            val tw = (w - tx - pad).coerceAtLeast(20f)
            tag(m.app, tx, pad + 10f, tw)
            label(m.title.ifBlank { "Unknown" }, tx, pad + 34f, 16f, p.fg, medium, maxW = tw)
            label(m.artist, tx, pad + 52f, 12.5f, p.dim, maxW = tw)
            hit("open", tx, 0f, w, pad + 58f)
            val by = h - pad - 20f
            val mid = tx + tw / 2f
            val gap = min(46f, tw / 3f)
            circleButton("media:prev", Glyph.PREV, mid - gap, by, 16f, false)
            circleButton("media:play", control, mid, by, 19f, true)
            circleButton("media:next", Glyph.NEXT, mid + gap, by, 16f, false)
        }
    }

    private fun musicArtwork(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val m = snap.music ?: idleMusic
        val control = if (!m.playbackKnown) Glyph.PLAY_PAUSE else if (m.playing) Glyph.PAUSE else Glyph.PLAY
        val big = h >= 130f
        val wp = if (big) 16f else 14f
        if (!big) {
            compactPlayer(m, control)
            return@with
        }
        if (w < 230f) {
            val pad = 14f
            val artSize = 46f
            art(m.art, pad, pad, artSize, Glyph.HEADPHONES, radDp = 12f)
            val x = pad + artSize + 12f
            val tw = (w - x - pad).coerceAtLeast(20f)
            tag(m.app, x, pad + 8f, maxW = tw)
            label(m.title.ifBlank { "Unknown" }, x, pad + 27f, 14.5f, p.fg, medium, maxW = tw)
            label(m.artist, x, pad + 44f, 12f, p.dim, maxW = tw)
            hit("open", 0f, 0f, w, pad + artSize + 8f)
            val by = h - pad - 20f
            m.progress?.let { dotRow(pad + 2f, w - pad - 2f, by - 30f, it, p.fg) }
            val mid = w / 2f
            val gap = min(46f, (w - 2 * pad) / 3f)
            circleButton("media:prev", Glyph.PREV, mid - gap, by, 16f, false)
            circleButton("media:play", control, mid, by, 19f, true)
            circleButton("media:next", Glyph.NEXT, mid + gap, by, 16f, false)
            return@with
        }
        val artSize = min(h - 2 * wp, w * 0.42f)
        art(m.art, wp, wp, artSize, Glyph.HEADPHONES, radDp = 14f)
        hit("open", 0f, 0f, wp + artSize + 4f, h)
        val x = wp + artSize + 14f
        val tw = w - x - wp
        tag(m.app, x, wp + 10f, maxW = tw)
        label(m.title.ifBlank { "Unknown" }, x, wp + 34f, 16f, p.fg, medium, maxW = tw)
        label(m.artist, x, wp + 52f, 13f, p.dim, maxW = tw)
        hit("open", x, 0f, w, wp + 58f)
        val by = h - wp - 20f
        m.progress?.let { dotRow(x + 2f, w - wp - 2f, by - 30f, it, p.fg) }
        val mid = x + tw / 2f
        val gap = min(52f, tw / 3f)
        circleButton("media:prev", Glyph.PREV, mid - gap, by, 17f, false)
        circleButton("media:play", control, mid, by, 20f, true)
        circleButton("media:next", Glyph.NEXT, mid + gap, by, 17f, false)
    }

    private fun WidgetPrimitives.CanvasScope.compactTrack(m: WidgetArt.Music, x: Float, width: Float, cy: Float) {
        val showApp = width >= 88f && h >= 72f && m.app.isNotBlank() && m.app != m.title
        val detail = m.artist.ifBlank { if (showApp || m.app == m.title) "" else m.app }
        val titleY = cy + 5f + (if (showApp) 9f else 0f) - (if (detail.isBlank()) 0f else 8f)
        if (showApp) tag(m.app, x, titleY - 19f, maxW = width)
        label(m.title.ifBlank { m.app }, x, titleY, if (width < 85f) 13f else 15f, p.fg, medium, maxW = width)
        label(detail, x, titleY + 16f, if (width < 85f) 11f else 12f, p.dim, maxW = width)
    }

    private fun WidgetPrimitives.CanvasScope.compactPlayer(m: WidgetArt.Music, control: Glyph) {
        val narrow = w < 224f
        val wp = if (narrow) 10f else 14f
        val artSize = min(h - 2 * wp, if (narrow) 34f else 56f)
        val withArt = w >= 146f
        val x = if (withArt) wp + artSize + (if (narrow) 8f else 12f) else wp
        if (withArt) art(m.art, wp, (h - artSize) / 2f, artSize, Glyph.HEADPHONES, radDp = artSize * 0.25f)
        val btnH = min(40f, h - 22f).coerceAtLeast(32f)
        val sideW = 34f
        val playW = 38f
        val gap = 6f
        val rad = 12f
        val fullWidth = sideW * 2 + playW + gap * 2
        val showSkip = w - x - wp - fullWidth >= 84f
        val controlsLeft = w - wp - if (showSkip) fullWidth else playW
        compactTrack(m, x, controlsLeft - x - 8f, h / 2f)
        hit("open", 0f, 0f, controlsLeft - 3f, h)
        val bt = (h - btnH) / 2f
        val bb = bt + btnH
        val iconSize = 16.5f
        if (showSkip) {
            val nextR = w - wp
            val nextL = nextR - sideW
            val playR = nextL - gap
            val playL = playR - playW
            val prevR = playL - gap
            val prevL = prevR - sideW
            keyButton("media:prev", Glyph.PREV, prevL, bt, prevR, bb, rad, iconSize, false, m.canPrev, hitTop = 0f, hitBottom = h)
            keyButton("media:play", control, playL, bt, playR, bb, rad, iconSize, true, hitTop = 0f, hitBottom = h)
            keyButton("media:next", Glyph.NEXT, nextL, bt, nextR, bb, rad, iconSize, false, m.canNext, hitTop = 0f, hitBottom = h)
        } else {
            keyButton("media:play", control, w - wp - playW, bt, w - wp, bb, rad, iconSize, true, hitTop = 0f, hitBottom = h)
        }
    }

    private fun musicWaveform(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val m = snap.music ?: idleMusic
        val pad = if (h < 115f) 10f else 16f
        val control = if (!m.playbackKnown) Glyph.PLAY_PAUSE else if (m.playing) Glyph.PAUSE else Glyph.PLAY
        if (h < 115f) {
            val btnR = 15f
            val tw = (w - 2 * pad - btnR * 2 - 10f).coerceAtLeast(20f)
            tag(m.app, pad, pad + 8f, tw)
            label(m.title.ifBlank { "Unknown" }, pad, pad + 26f, 13.5f, p.fg, medium, maxW = tw)
            circleButton("media:play", control, w - pad - btnR, pad + 18f, btnR, true)
            hit("open", 0f, 0f, w - pad - btnR * 2 - 10f, h - 18f)
            val dotMode = style.variantIndex == 0 || style.variantIndex == 3
            val wt = pad + 34f
            val wb = h - 7f
            if (wb > wt + 6f) waveform(pad, wt, w - pad, wb, m.playing, dotMode, p.accent, seed = m.title.hashCode())
            return@with
        }
        tag(m.app, pad, pad + 9f)
        label(m.title.ifBlank { "Unknown" }, pad, pad + 32f, 15.5f, p.fg, medium, maxW = w - 2 * pad - 48f)
        circleButton("media:play", control, w - pad - 18f, pad + 24f, 18f, true)
        hit("open", 0f, 0f, w - 58f, pad + 44f)
        val dotMode = style.variantIndex == 0 || style.variantIndex == 3
        val wt = (pad + 46f).coerceAtMost(h - 32f)
        val wb = h - pad - 4f
        if (wb > wt + 6f) waveform(pad, wt, w - pad, wb, m.playing, dotMode, p.accent, seed = m.title.hashCode())
    }

    private fun musicCompact(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val m = snap.music ?: idleMusic
        val control = if (!m.playbackKnown) Glyph.PLAY_PAUSE else if (m.playing) Glyph.PAUSE else Glyph.PLAY
        val short = h < 115f
        val inline = short && w >= 235f
        val inset = if (w < 230f) 10f else 14f
        val gap = if (short) 6f else 8f
        val groupWidth = if (inline) min(156f, w * 0.52f) else min(244f, w - 2 * inset)
        val left = if (inline) w - inset - groupWidth else (w - groupWidth) / 2f
        val right = left + groupWidth
        val keyHeight = when {
            inline -> min(50f, h - 20f)
            short -> min(38f, h - 36f)
            else -> min(62f, h * 0.31f)
        }
        val top = when {
            inline -> (h - keyHeight) / 2f
            short -> h - keyHeight - 9f
            else -> (h - keyHeight) / 2f + 34f
        }
        val bottom = top + keyHeight
        if (inline) {
            val textWidth = left - inset - 10f
            compactTrack(m, inset, textWidth, h / 2f)
            hit("open", 0f, 0f, left - 3f, h)
        } else {
            val titleY = if (short) top / 2f + 5f else top - 48f
            label(m.title.ifBlank { m.app }, w / 2f, titleY, if (short) 13f else 17f, p.fg, medium,
                maxW = w - 2 * inset, align = Paint.Align.CENTER)
            if (!short) {
                label(m.artist.ifBlank { m.app }, w / 2f, titleY + 18f, 12f, p.dim, align = Paint.Align.CENTER)
                m.progress?.let { dotRow(left + 4f, right - 4f, top - 15f, it, p.accent) }
            }
            hit("open", 0f, 0f, w, top - 4f)
        }
        val side = (groupWidth - gap * 2f) * 0.29f
        val radius = min(16f, keyHeight * 0.33f)
        val icon = min(22f, keyHeight * 0.46f)
        keyButton("media:prev", Glyph.PREV, left, top, left + side, bottom, radius, icon, false, m.canPrev)
        keyButton("media:play", control, left + side + gap, top, right - side - gap, bottom, radius, icon, true)
        keyButton("media:next", Glyph.NEXT, right - side, top, right, bottom, radius, icon, false, m.canNext)
    }

    private fun musicTimeline(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val m = snap.music ?: idleMusic
        val control = if (!m.playbackKnown) Glyph.PLAY_PAUSE else if (m.playing) Glyph.PAUSE else Glyph.PLAY
        val compact = h < 105f
        val pad = if (compact) 11f else 16f
        val artSize = if (compact) (h - 2 * pad - 12f).coerceIn(24f, if (w < 224f) 32f else 42f) else min(46f, h - 2 * pad)
        val cy = (h - 16f) / 2f
        art(m.art, pad, if (compact) cy - artSize / 2f else pad, artSize, Glyph.HEADPHONES, radDp = 11f)
        val tx = pad + artSize + 12f
        val btnR = if (compact) 15f else 18f
        val tw = (w - tx - pad - btnR * 2 - 10f).coerceAtLeast(20f)
        if (compact) {
            compactTrack(m, tx, tw, cy)
            hit("open", 0f, 0f, w - pad - btnR * 2 - 10f, h - 14f)
            circleButton("media:play", control, w - pad - btnR, cy, btnR, true)
            val frac = m.progress ?: 0f
            if (style.variantIndex == 1) ledStrip(pad + 4f, h - 16f, w - 2 * pad - 8f, 6f, 18, frac, p.accent)
            else dotRow(pad + 4f, w - pad - 4f, h - 13f, frac, p.accent, dotR = 2f)
        } else if (w < 230f) {
            circleButton("media:play", control, w - pad - 18f, pad + artSize / 2f, 18f, true)
            tag(m.app, pad, pad + artSize + 18f, w - 2 * pad)
            label(m.title.ifBlank { "Unknown" }, pad, pad + artSize + 39f, 15f, p.fg, medium, maxW = w - 2 * pad)
            label(m.artist, pad, pad + artSize + 56f, 12f, p.dim, maxW = w - 2 * pad)
            hit("open", 0f, 0f, w - 58f, h * 0.72f)
            val frac = m.progress ?: 0f
            if (style.variantIndex == 1) ledStrip(pad, h - pad - 12f, w - 2 * pad, 8f, 16, frac, p.accent)
            else dotRow(pad, w - pad, h - pad - 8f, frac, p.accent, dotR = 2.2f)
        } else {
            tag(m.app, tx, pad + 9f, tw)
            label(m.title.ifBlank { "Unknown" }, tx, pad + 29f, 15f, p.fg, medium, maxW = tw)
            label(m.artist, tx, pad + 46f, 12f, p.dim, maxW = tw)
            hit("open", 0f, 0f, w - 58f, h * 0.65f)
            circleButton("media:play", control, w - pad - 18f, pad + artSize / 2f, 18f, true)
            val frac = m.progress ?: 0f
            if (style.variantIndex == 1) ledStrip(pad, h - pad - 14f, w - 2 * pad, 8f, 18, frac, p.accent)
            else dotRow(pad, w - pad, h - pad - 10f, frac, p.accent, dotR = 2.2f)
        }
    }
}

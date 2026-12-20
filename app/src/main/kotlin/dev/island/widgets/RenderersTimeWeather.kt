package dev.island.widgets

import android.graphics.Paint
import dev.island.integrations.WeatherProvider
import dev.island.model.Glyph
import dev.island.model.WidgetKind
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal object RenderersTimeWeather {
    fun draw(
        scope: WidgetPrimitives.CanvasScope,
        kind: WidgetKind,
        snap: WidgetSnapshot,
    ) = when (kind) {
        WidgetKind.CLOCK_DOT_MATRIX -> clockDotMatrix(scope, snap)
        WidgetKind.CLOCK_ANALOG_DIAL -> clockAnalog(scope, snap)
        WidgetKind.CLOCK_RETRO_DIGITAL -> clockRetro(scope, snap)
        WidgetKind.CLOCK_WORLD -> clockWorld(scope, snap)
        WidgetKind.CLOCK_ORBITAL -> clockOrbital(scope, snap)
        WidgetKind.WEATHER_DOT_ICON -> weatherIcon(scope, snap)
        WidgetKind.WEATHER_HOURLY_GRAPH -> weatherHourly(scope, snap)
        WidgetKind.WEATHER_FORECAST -> weatherForecast(scope, snap)
        WidgetKind.WEATHER_SUN_ARC -> weatherSunArc(scope, snap)
        else -> Unit
    }

    /** Keep the date and meridiem next to the digits, even as launchers stretch the row. */
    private fun WidgetPrimitives.CanvasScope.clockRow(
        start: Float,
        now: Date,
        time: String,
        ampm: String?,
        segmented: Boolean = false,
    ) {
        val span = w - start - 16f
        val mid = h / 2f
        if (span < 148f) {
            val day = SimpleDateFormat(if (ampm != null && span < 84f) "EEE" else "EEE d", Locale.getDefault()).format(now)
            val caption = when {
                ampm == null -> day
                span < 64f -> ampm
                else -> "$ampm · $day"
            }
            tag(caption, start, mid - 11f, span)
            dots(time, start, mid + 17f, min(26f, span / 3f), p.fg, span, align = Paint.Align.LEFT)
            return
        }

        val dateWidth = (span * 0.38f).coerceIn(68f, 128f)
        val digitWidth = span - dateWidth - 12f
        val digitCenter = start + digitWidth / 2f
        if (segmented) {
            // The segment renderer uses 0.56 x height per digit and a 0.20 gap.
            val ratio = (time.length - 1) * 0.76f + 0.02f
            sevenSegment(time, digitCenter, mid, min(h * 0.58f, digitWidth / ratio), p.accent)
        } else {
            val size = min(h * 0.70f, digitWidth / 2.75f)
            dots(time, digitCenter, mid + size * 0.34f, size, p.fg, digitWidth)
        }
        val x = start + digitWidth + 12f
        val day = SimpleDateFormat(if (dateWidth >= 98f) "EEEE" else "EEE", Locale.getDefault()).format(now)
        val date = SimpleDateFormat(if (dateWidth >= 126f) "d MMMM" else "d MMM", Locale.getDefault()).format(now)
        tag(if (ampm == null) day else "$ampm · $day", x, mid - 7f, dateWidth)
        label(date, x, mid + 15f, if (dateWidth >= 90f) 16f else 14f, p.fg, medium, maxW = dateWidth)
    }

    private fun clockDotMatrix(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val now = Date(snap.nowWallMs)
        val cal = Calendar.getInstance().apply { time = now }
        val timeFmt = if (snap.is24Hour) "HH:mm" else "h:mm"
        val timeStr = SimpleDateFormat(timeFmt, Locale.getDefault()).format(now)
        val dateStr = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now)
        val ampm = if (snap.is24Hour) null else SimpleDateFormat("a", Locale.getDefault()).format(now).uppercase()
        val pad = 16f
        val v = style.variantIndex
        val short = h < 115f
        when {
            v == 1 && !short -> { // Stacked Hero
                val hh = "%02d".format(if (snap.is24Hour) cal.get(Calendar.HOUR_OF_DAY) else cal.get(Calendar.HOUR).let { if (it == 0) 12 else it })
                val mm = "%02d".format(cal.get(Calendar.MINUTE))
                tag(dateStr, pad, pad + 9f, w - 58f)
                ampm?.let { label(it, w - pad, pad + 9f, 10.5f, p.accent, medium, align = Paint.Align.RIGHT) }
                val fs = min(h * 0.34f, w * 0.30f)
                dots(hh, w / 2f, h * 0.50f, fs, p.fg, w - 2 * pad)
                dots(mm, w / 2f, h * 0.84f, fs, p.accent, w - 2 * pad)
            }
            v == 2 && !short -> { // Seconds Telemetry
                tag("TIME · ${dateStr.uppercase()}", pad, pad + 9f, w - 58f)
                ampm?.let { label(it, w - pad, pad + 9f, 10.5f, p.accent, medium, align = Paint.Align.RIGHT) }
                val size = min(h * 0.44f, w * 0.30f)
                dots(timeStr, w / 2f, h * 0.62f, size, p.fg, w - 2 * pad)
                val sec = cal.get(Calendar.SECOND)
                ledStrip(pad, h - pad - 10f, w - 2 * pad, 6f, 12, sec / 60f, p.accent, gapDp = 4f)
            }
            v == 3 -> { // Date Badge
                val bp = if (short) 10f else pad
                val bw = statusBadge(SimpleDateFormat("EEE d", Locale.getDefault()).format(now), bp, bp)
                ampm?.let { label(it, w - bp, bp + 13f, 10.5f, p.accent, medium, maxW = w - bp - bw - 20f, align = Paint.Align.RIGHT) }
                val size = if (short) min(h * 0.40f, w * 0.28f) else min(h * 0.46f, w * 0.32f)
                val baseY = if (short) h * 0.80f else h * 0.68f
                dots(timeStr, w / 2f, baseY, size, p.fg, w - 2 * bp)
            }
            else -> { // Classic Split
                if (short && w < 230f) {
                    tag(dateStr, 14f, 20f, w - (if (ampm == null) 28f else 54f))
                    ampm?.let { label(it, w - 14f, 20f, 10.5f, p.accent, medium, align = Paint.Align.RIGHT) }
                    val size = min(h * 0.42f, w * 0.28f)
                    dots(timeStr, w / 2f, h * 0.74f, size, p.fg, w - 28f)
                } else if (short) {
                    clockRow(pad, now, timeStr, ampm)
                } else {
                    tag(dateStr, pad, pad + 10f, w - (if (ampm == null) 2 * pad else 2 * pad + 36f))
                    ampm?.let { label(it, w - pad, pad + 10f, 11f, p.accent, medium, align = Paint.Align.RIGHT) }
                    val size = min(h * 0.50f, w * 0.34f)
                    dots(timeStr, w / 2f, h / 2f + size * 0.36f + 6f, size, p.fg, w - 2 * pad)
                }
            }
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun clockAnalog(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val cal = Calendar.getInstance().apply { timeInMillis = snap.nowWallMs }
        val hr = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        val sec = cal.get(Calendar.SECOND)
        val dateStr = SimpleDateFormat("EEE d", Locale.getDefault()).format(cal.time).uppercase()
        val short = h < 115f
        if (short && w >= 146f) {
            val r = min((h - 20f) / 2f, w * 0.18f)
            analogDial(16f + r, h / 2f, r, hr, min, sec, style.variantIndex)
            val time = SimpleDateFormat(if (snap.is24Hour) "HH:mm" else "h:mm", Locale.getDefault()).format(cal.time)
            val ampm = if (snap.is24Hour) null else SimpleDateFormat("a", Locale.getDefault()).format(cal.time)
            clockRow(28f + 2 * r, cal.time, time, ampm)
        } else {
            val size = min(w, h)
            val r = size / 2f - 15f
            analogDial(w / 2f, h / 2f, r, hr, min, sec, style.variantIndex)
            if (size >= 135f) {
                label(dateStr, w / 2f, h / 2f + r * 0.52f, 9.5f, p.dim, medium, maxW = r * 1.2f, align = Paint.Align.CENTER)
            }
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun clockRetro(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val now = Date(snap.nowWallMs)
        val cal = Calendar.getInstance().apply { time = now }
        val hr = if (snap.is24Hour) cal.get(Calendar.HOUR_OF_DAY) else cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val min = cal.get(Calendar.MINUTE)
        val str = if (snap.is24Hour) "%02d:%02d".format(hr, min) else "%d:%02d".format(hr, min)
        val ampm = if (snap.is24Hour) null else if (cal.get(Calendar.HOUR_OF_DAY) < 12) "AM" else "PM"
        val dateStr = SimpleDateFormat("EEE dd MMM", Locale.getDefault()).format(now).uppercase()
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val v = style.variantIndex
        when (v) {
            1 -> { // Flip-Tile Matrix
                tag("CHRONO", pad, pad + 9f, w - 58f)
                ampm?.let { label(it, w - pad, pad + 9f, 10f, p.accent, medium, align = Paint.Align.RIGHT) }
                val tileW = min(56f, (w - 2 * pad - 24f) / 2f)
                val tileH = min(64f, (h - pad * 2 - 22f).coerceAtLeast(28f))
                val midX = w / 2f
                val ty = if (short) h - pad - tileH else (h - tileH + 16f) / 2f
                val parts = listOf("%02d".format(hr), "%02d".format(min))
                parts.forEachIndexed { idx, txt ->
                    val l = if (idx == 0) midX - tileW - 6f else midX + 6f
                    fill.color = p.chip
                    c.drawRoundRect(d(l), d(ty), d(l + tileW), d(ty + tileH), d(10f), d(10f), fill)
                    dots(txt, l + tileW / 2f, ty + tileH * 0.72f, tileH * 0.50f, if (idx == 1) p.accent else p.fg, tileW - 8f)
                }
            }
            2 -> { // LCD Bezel
                val ins = if (short) 8f else 12f
                fill.color = p.chip
                c.drawRoundRect(d(ins), d(ins), d(w - ins), d(h - ins), d(14f), d(14f), fill)
                val digSize = if (short) min(h * 0.36f, 32f) else min(h * 0.44f, 44f)
                val digY = if (short) h / 2f - 4f else h / 2f + 2f
                sevenSegment(str, w / 2f, digY, digSize, p.accent)
                val footer = if (ampm != null) "$dateStr · $ampm" else dateStr
                label(footer, w - ins - 10f, h - ins - 5f, if (short) 8.5f else 9.5f, p.dim, mono, maxW = w - 2 * ins - 20f, align = Paint.Align.RIGHT)
            }
            3 -> { // Telemetry Strip
                tag(dateStr, pad, pad + 9f, w - 58f)
                ampm?.let { label(it, w - pad, pad + 9f, 10f, p.accent, medium, align = Paint.Align.RIGHT) }
                val digSize = if (short) min(h * 0.36f, 30f) else min(h * 0.46f, 44f)
                val digY = if (short) h * 0.65f else h * 0.62f
                sevenSegment(str, if (w < 230f) w * 0.36f else w * 0.42f, digY, digSize, p.fg)
                val sec = "%02d".format(cal.get(Calendar.SECOND))
                label("SEC $sec", w - pad, digY + 4f, if (w < 230f) 9.5f else 11f, p.accent, mono, maxW = 58f, align = Paint.Align.RIGHT)
            }
            else -> { // 7-Segment LED
                if (short && w >= 230f) {
                    clockRow(16f, now, str, ampm, segmented = true)
                } else {
                    tag(dateStr, pad, pad + 9f, w - 58f)
                    ampm?.let { label(it, w - pad, pad + 9f, 10f, p.accent, medium, align = Paint.Align.RIGHT) }
                    val digSize = if (short) min(h * 0.38f, 36f) else min(h * 0.48f, 48f)
                    val digY = if (short) h * 0.65f else h / 2f + 10f
                    sevenSegment(str, w / 2f, digY, min(digSize, (w - 2 * pad) / 3.06f), p.accent)
                }
            }
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun clockWorld(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val zones = snap.zoneTimes()
        val pad = 16f
        val v = style.variantIndex
        val short = h < 115f
        if (!short) tag("WORLD CLOCK", pad, pad + 9f)
        val top = pad + 24f
        if (zones.isEmpty()) {
            label("Set cities in Studio", w / 2f, h / 2f + 6f, 13f, p.dim, align = Paint.Align.CENTER)
            hit("open", 0f, 0f, w, h)
            return
        }
        val showCount = if (w < 230f) 2 else min(3, zones.size)
        val items = zones.take(showCount)
        if (v == 3 || short) { // Offset Table / Compact row
            val cp = if (short) 10f else pad
            val colW = (w - 2 * cp) / items.size
            val timeSize = if (short) min(h * 0.36f, colW * 0.28f) else min(20f, colW * 0.28f)
            val timeY = if (short) h / 2f - 10f + timeSize * 0.34f else h * 0.62f
            val cityY = if (short) h / 2f + 17f else h - cp
            items.forEachIndexed { idx, (city, time, day) ->
                val cx = cp + colW * (idx + 0.5f)
                dots(time, cx, timeY, timeSize, p.fg, colW - 8f)
                label(city, cx, cityY, if (colW < 88f) 8.5f else 10f, if (day) p.accent else p.dim, medium, maxW = colW - 8f, align = Paint.Align.CENTER)
            }
        } else {
            val rowH = ((h - top - pad) / items.size).coerceAtLeast(24f)
            items.forEachIndexed { idx, (city, time, day) ->
                val y = top + rowH * (idx + 0.68f)
                fill.color = if (day) p.accent else p.off
                c.drawCircle(d(pad + 4f), d(y - 4f), d(3f), fill)
                label(city, pad + 14f, y, 12.5f, p.fg, medium, maxW = w * 0.5f)
                dots(time, w - pad, y + 2f, 18f, p.fg, w * 0.36f, align = Paint.Align.RIGHT)
            }
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun clockOrbital(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val cal = Calendar.getInstance().apply { timeInMillis = snap.nowWallMs }
        val hr = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        val sec = cal.get(Calendar.SECOND)
        val timeStr = if (snap.is24Hour) {
            "%02d:%02d".format(hr, min)
        } else {
            val h12 = hr % 12
            "%d:%02d".format(if (h12 == 0) 12 else h12, min)
        }
        val ampm = if (snap.is24Hour) null else if (hr < 12) "AM" else "PM"
        val pad = 14f
        val split = w > h * 1.4f && w >= 146f
        val outerR = (min(w, h) / 2f - pad).coerceAtLeast(15f)
        val cx = if (split) pad + outerR else w / 2f
        val cy = h / 2f
        val v = style.variantIndex
        val hrFrac = ((hr % 12) + min / 60f) / 12f
        val minFrac = min / 60f
        when (v) {
            1 -> { // Orbital Dot Track
                ring(cx, cy, outerR, 24, minFrac, p.fg, 2.1f)
                ring(cx, cy, outerR * 0.72f, 12, hrFrac, p.accent, 2.4f)
            }
            2 -> { // Sector Dial
                arcRing(cx, cy, outerR, 4f, minFrac, p.fg)
                arcRing(cx, cy, outerR * 0.74f, 4f, hrFrac, p.accent)
            }
            3 -> { // Radar Sweep
                ring(cx, cy, outerR, 36, sec / 60f, p.accent, 1.8f)
                arcRing(cx, cy, outerR * 0.68f, 2.5f, minFrac, p.fg)
            }
            else -> { // Concentric Rings
                arcRing(cx, cy, outerR, 3.5f, minFrac, p.fg)
                ring(cx, cy, outerR * 0.72f, 12, hrFrac, p.accent, 2.2f)
            }
        }
        if (split) {
            clockRow(cx + outerR + 16f, cal.time, timeStr, ampm)
        } else {
            dots(timeStr, cx, cy + (if (ampm != null) 4f else 7f), min(20f, outerR * 0.56f), p.fg, outerR * 1.15f)
            ampm?.let { label(it, cx, cy + outerR * 0.46f, 9.5f, p.accent, medium, align = Paint.Align.CENTER) }
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun weatherEmpty(s: WidgetPrimitives.CanvasScope, title: String, status: WeatherProvider.Status): Boolean = with(s) {
        if (status is WeatherProvider.Status.Ready) return false
        val pad = 16f
        val msg = when (status) {
            WeatherProvider.Status.PermissionDenied -> "Grant location or set city"
            WeatherProvider.Status.NeedsLocation -> "Set city in Studio"
            WeatherProvider.Status.Offline -> "Weather offline"
            is WeatherProvider.Status.Ready -> ""
        }
        if (h < 115f) {
            val x = if (w >= 210f) 56f else pad
            if (w >= 210f) glyph(Glyph.WIFI_OFF, 29f, h / 2f, 26f, p.dim)
            tag(title, x, h / 2f - 7f)
            label(msg, x, h / 2f + 13f, 12f, p.fg, maxW = w - x - pad)
        } else {
            tag(title, pad, pad + 10f)
            glyph(Glyph.WIFI_OFF, w / 2f, h * 0.48f, 26f, p.dim)
            label(msg, w / 2f, h - pad - 4f, 12f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
        }
        hit("action:weather_setup", 0f, 0f, w, h)
        return true
    }

    private fun weatherIcon(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val status = snap.weather
        if (weatherEmpty(s, "Weather", status)) return
        val wth = (status as WeatherProvider.Status.Ready).snapshot
        val now = status.current(snap.nothingWeather, snap.nowElapsedMs)
        val unit = snap.dailyConfig.tempUnit
        val pad = 16f
        val v = style.variantIndex
        val tempStr = "${unit.degrees(now.tempC)}°"
        val cond = now.condition
        if (h < 115f) {
            val iconS = min(if (w >= 240f) 54f else 44f, h - 18f)
            val iconCx = pad + iconS / 2f
            weatherIllustration(now.iconCode, now.isDay, iconCx, h / 2f, iconS)
            if (w >= 240f) {
                val tx = pad + iconS + 8f
                val tempWidth = (w * 0.22f).coerceIn(58f, 84f)
                val detailsWidth = if (w >= 340f) 80f else 0f
                val tempEnd = w - pad - detailsWidth
                val textWidth = tempEnd - tempWidth - tx - 10f
                tag(wth.city, tx, h / 2f - 8f, textWidth)
                label(cond, tx, h / 2f + 14f, 14f, p.fg, medium, maxW = textWidth)
                val size = min(h * 0.50f, tempWidth / 1.85f)
                dots(tempStr, tempEnd - tempWidth / 2f, h / 2f + size * 0.34f, size, p.fg, tempWidth)
                if (detailsWidth > 0f) {
                    val hint = now.feelsLikeC?.let { "FEELS ${unit.degrees(it)}°" } ?: "NOTHING"
                    label(hint, w - pad, h / 2f - 8f, 10f, p.accent, medium, maxW = detailsWidth - 6f, align = Paint.Align.RIGHT)
                    label("H ${unit.degrees(now.highC)}°  L ${unit.degrees(now.lowC)}°", w - pad, h / 2f + 13f, 11f, p.dim, medium, maxW = detailsWidth - 6f, align = Paint.Align.RIGHT)
                }
            } else {
                val tx = pad + iconS + 10f
                val tw = w - tx - 10f
                dots(tempStr, tx, h / 2f - 2f, 25f, p.fg, tw, align = Paint.Align.LEFT)
                label(cond, tx, h / 2f + 17f, 11f, p.dim, maxW = tw)
            }
        } else {
            tag(wth.city, pad, pad + 9f)
            when (v) {
                1 -> {
                    weatherIllustration(now.iconCode, now.isDay, w * 0.34f, h * 0.56f, min(w, h) * 0.38f)
                    dots(tempStr, w - pad, h * 0.62f, min(h * 0.30f, 44f), p.fg, w * 0.45f, align = Paint.Align.RIGHT)
                    label(cond, w - pad, h - pad, 11.5f, p.dim, maxW = w * 0.5f, align = Paint.Align.RIGHT)
                }
                2 -> {
                    weatherIllustration(now.iconCode, now.isDay, w / 2f, h * 0.48f, min(w, h) * 0.42f)
                    statusBadge("$tempStr · $cond", pad, h - pad - 18f)
                }
                else -> {
                    weatherIllustration(now.iconCode, now.isDay, w / 2f, h * 0.45f, min(w, h) * 0.42f)
                    dots(tempStr, pad, h - pad, 24f, p.fg, w * 0.42f, align = Paint.Align.LEFT)
                    label(cond, w - pad, h - pad, 12f, p.dim, maxW = w * 0.5f, align = Paint.Align.RIGHT)
                }
            }
        }
        hit("action:refresh_weather", 0f, 0f, w, h)
    }

    private fun weatherHourly(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val status = snap.weather
        if (weatherEmpty(s, "Hourly Temp", status)) return
        val wth = (status as WeatherProvider.Status.Ready).snapshot
        val now = status.current(snap.nothingWeather, snap.nowElapsedMs)
        val unit = snap.dailyConfig.tempUnit
        val pad = 16f
        val temps = wth.hourlyTempsC.take(12).map { it.toFloat() }
        val short = h < 115f
        tag("${wth.city} · ${unit.degrees(now.tempC)}°", pad, if (short) 17f else pad + 9f)
        if (temps.isEmpty()) {
            label("No hourly data", w / 2f, h / 2f + 6f, 12f, p.dim, align = Paint.Align.CENTER)
            hit("action:refresh_weather", 0f, 0f, w, h)
            return
        }
        val barMode = style.variantIndex == 1 || style.variantIndex == 2
        val gt = if (short) 23f else pad + 26f
        val gb = if (short) h - 20f else h - pad - 18f
        if (gb > gt + 4f) sparkline(pad, gt, w - pad, gb, temps, p.fg, barMode = barMode)
        val minT = unit.degrees(temps.min().toDouble())
        val maxT = unit.degrees(temps.max().toDouble())
        val ly = if (short) h - 7f else h - pad + 2f
        label("MIN $minT°", pad, ly, if (short) 9.5f else 10.5f, p.dim, medium, maxW = 90f)
        label("MAX $maxT°", w - pad, ly, if (short) 9.5f else 10.5f, p.accent, medium, maxW = 90f, align = Paint.Align.RIGHT)
        hit("action:refresh_weather", 0f, 0f, w, h)
    }

    private fun weatherForecast(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val status = snap.weather
        if (weatherEmpty(s, "Forecast", status)) return
        val wth = (status as WeatherProvider.Status.Ready).snapshot
        val now = status.current(snap.nothingWeather, snap.nowElapsedMs)
        val unit = snap.dailyConfig.tempUnit
        val pad = 16f
        val short = h < 115f
        val showCity = h >= 72f
        if (showCity) tag("${wth.city} · ${unit.degrees(now.tempC)}°", pad, if (short) 17f else pad + 9f)
        val count = if (w < 230f) 3 else 5
        val days = wth.dailyDaysIso.take(count)
        if (days.isEmpty()) {
            label("Forecast unavailable", w / 2f, h / 2f + 6f, 12f, p.dim, align = Paint.Align.CENTER)
            hit("action:refresh_weather", 0f, 0f, w, h)
            return
        }
        fun high(i: Int) = (if (i == 0) now.highC else wth.dailyHighsC.getOrNull(i))?.let { "${unit.degrees(it)}°" } ?: "–"
        fun low(i: Int) = (if (i == 0) now.lowC else wth.dailyLowsC.getOrNull(i))?.let { "${unit.degrees(it)}°" } ?: "–"
        val colW = (w - 2 * pad) / days.size
        val v = style.variantIndex
        if (v == 2 && h >= 130f) { // Vertical Agenda
            val top = pad + 22f
            val n = min(3, days.size)
            val rowH = (h - top - pad) / n
            for (i in 0 until n) {
                val y = top + rowH * (i + 0.65f)
                val dayLabel = days[i].takeLast(5)
                val code = wth.dailyCodes.getOrElse(i) { 3 }
                label(dayLabel, pad, y, 12f, p.dim, medium, maxW = 60f)
                weatherIllustration(code, true, pad + 82f, y - 4f, 18f)
                label("${low(i)} / ${high(i)}", w - pad, y, 13f, p.fg, medium, maxW = 90f, align = Paint.Align.RIGHT)
            }
        } else {
            val dayY = when {
                !short -> pad + 32f
                showCity -> 31f
                else -> 15f
            }
            val tempY = if (short) h - 8f else h - pad
            val iconY = if (short) (dayY + tempY - 7f) / 2f else h * 0.54f
            val iconSize = if (short) minOf(21f, colW * 0.44f, tempY - dayY - 12f) else min(26f, colW * 0.55f)
            days.forEachIndexed { i, dayIso ->
                val cx = pad + colW * (i + 0.5f)
                val code = wth.dailyCodes.getOrElse(i) { 3 }
                label(if (i == 0) "TOD" else dayIso.takeLast(2), cx, dayY, if (short) 9f else 10f, if (i == 0) p.accent else p.dim, medium, maxW = colW - 4f, align = Paint.Align.CENTER)
                weatherIllustration(code, true, cx, iconY, iconSize)
                label("${high(i)}/${low(i)}", cx, tempY, if (short) 9.5f else 11f, p.fg, medium, maxW = colW - 4f, align = Paint.Align.CENTER)
            }
        }
        hit("action:refresh_weather", 0f, 0f, w, h)
    }

    private fun weatherSunArc(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val status = snap.weather
        if (weatherEmpty(s, "Sun Cycle", status)) return
        val wth = (status as WeatherProvider.Status.Ready).snapshot
        val pad = 16f
        tag("DAYLIGHT · ${wth.city.uppercase()}", pad, if (h < 115f) 19f else pad + 9f)
        val rise = wth.sunriseEpochMs
        val set = wth.sunsetEpochMs
        if (rise <= 0L || set <= rise) {
            label("Sun times unavailable", w / 2f, h / 2f + 6f, 12f, p.dim, align = Paint.Align.CENTER)
            hit("action:refresh_weather", 0f, 0f, w, h)
            return
        }
        val frac = ((snap.nowWallMs - rise).toFloat() / (set - rise)).coerceIn(0f, 1f)
        val fmt = SimpleDateFormat(if (snap.is24Hour) "HH:mm" else "h:mm a", Locale.getDefault())
        val riseStr = fmt.format(Date(rise))
        val setStr = fmt.format(Date(set))
        if (style.variantIndex == 2 || h < 115f) {
            ledStrip(pad, h * 0.50f - 4f, w - 2 * pad, 8f, min(16, ((w - 2 * pad) / 6f).toInt()), frac, p.accent, gapDp = 3f)
        } else {
            val arcR = min((w - 2 * pad) * 0.36f, h - pad * 2 - 44f).coerceAtLeast(24f)
            val cx = w / 2f
            val cy = h - pad - 24f
            val dots = 24
            for (i in 0..dots) {
                val a = PI + PI * i / dots
                fill.color = if (i.toFloat() / dots <= frac) p.accent else p.off
                c.drawCircle(d(cx + arcR * cos(a).toFloat()), d(cy + arcR * sin(a).toFloat()), d(2.1f), fill)
            }
            val sunA = PI + PI * frac
            fill.color = p.fg
            c.drawCircle(d(cx + arcR * cos(sunA).toFloat()), d(cy + arcR * sin(sunA).toFloat()), d(5f), fill)
        }
        val timeW = w / 2f - pad - 2f
        val timeY = if (h < 115f) h - 11f else h - pad + 2f
        label(if (timeW < 62f) riseStr else "RISE $riseStr", pad, timeY, 10.5f, p.dim, medium, maxW = timeW)
        label(if (timeW < 62f) setStr else "SET $setStr", w - pad, timeY, 10.5f, p.dim, medium, maxW = timeW, align = Paint.Align.RIGHT)
        hit("action:refresh_weather", 0f, 0f, w, h)
    }
}

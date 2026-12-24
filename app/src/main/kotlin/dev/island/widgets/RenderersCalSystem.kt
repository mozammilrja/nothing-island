package dev.island.widgets

import android.graphics.Paint
import dev.island.integrations.CalendarProvider
import dev.island.model.Glyph
import dev.island.model.WidgetKind
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.min
import kotlin.math.roundToInt

internal object RenderersCalSystem {
    fun draw(
        scope: WidgetPrimitives.CanvasScope,
        kind: WidgetKind,
        snap: WidgetSnapshot,
    ) = when (kind) {
        WidgetKind.CALENDAR_MONTH -> calMonth(scope, snap)
        WidgetKind.CALENDAR_DOT_GRID -> calDotGrid(scope, snap)
        WidgetKind.CALENDAR_DATE_TYPO -> calDateTypo(scope, snap)
        WidgetKind.CALENDAR_AGENDA -> calAgenda(scope, snap)
        WidgetKind.SYSTEM_CPU -> sysCpu(scope, snap)
        WidgetKind.SYSTEM_RAM -> sysRam(scope, snap)
        WidgetKind.SYSTEM_STORAGE -> sysStorage(scope, snap)
        WidgetKind.SYSTEM_NETWORK -> sysNetwork(scope, snap)
        WidgetKind.SYSTEM_THROUGHPUT -> sysThroughput(scope, snap)
        else -> Unit
    }

    private fun CalendarProvider.EventItem.timeLabel(is24Hour: Boolean): String =
        if (allDay) "All day" else SimpleDateFormat(if (is24Hour) "HH:mm" else "h:mm a", Locale.getDefault()).format(Date(beginMs))

    private fun calMonth(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val cal = Calendar.getInstance().apply { timeInMillis = snap.nowWallMs }
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val first = cal.firstDayOfWeek
        val start = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        val firstCol = (start.get(Calendar.DAY_OF_WEEK) - first + 7) % 7
        val symbols = DateFormatSymbols.getInstance().shortWeekdays
        val weekdays = (0 until 7).map { symbols[(first - 1 + it) % 7 + 1].take(1).uppercase() }
        val title = SimpleDateFormat("MMMM", Locale.getDefault()).format(cal.time)
        val pad = if (h < 115f && w < 230f) 12f else 14f
        val nextEv = if (snap.calendarPermitted) snap.calendarEvents.firstOrNull { it.endMs >= snap.nowWallMs } else null
        if (h < 115f) {
            val dayNum = "%02d".format(today)
            val wide = w >= 270f
            val size = min(h * 0.59f, if (wide) 48f else w * 0.20f)
            val x = pad + size * 1.25f + 10f
            val cy = h / 2f
            dots(dayNum, pad, cy + size * 0.35f, size, p.accent, x - pad - 10f, align = Paint.Align.LEFT)
            val sub = if (!snap.calendarPermitted) "Calendar access off" else nextEv?.title ?: "Schedule clear"
            if (wide) {
                val split = w * 0.54f
                val dateWidth = split - x - 10f
                val weekday = SimpleDateFormat("EEEE", Locale.getDefault()).format(cal.time)
                label(title.uppercase(), x, cy - 5f, 10.5f, p.dim, medium, maxW = dateWidth)
                label(weekday, x, cy + 15f, 15f, p.fg, medium, maxW = dateWidth)
                fill.color = p.off
                c.drawRect(d(split), d(cy - 18f), d(split + 1f), d(cy + 18f), fill)
                val eventX = split + 14f
                val time = nextEv?.timeLabel(snap.is24Hour)
                val eventWidth = w - eventX - pad
                if (time != null) label(time, eventX, cy - 5f, 11f, p.accent, medium, maxW = eventWidth)
                label(sub, eventX, cy + if (time != null) 15f else 5f, 14f, p.fg, medium, maxW = eventWidth)
            } else {
                val date = SimpleDateFormat("EEE · MMM", Locale.getDefault()).format(cal.time)
                label(date.uppercase(), x, cy - 5f, 10f, p.dim, medium, maxW = w - x - pad)
                label(sub, x, cy + 14f, 12f, p.fg, medium, maxW = w - x - pad)
            }
            hit("action:calendar", 0f, 0f, w, h)
            return
        }
        tag(title, pad + 2f, pad + 10f)
        val showEvent = w >= 250f && style.variantIndex != 1
        val gridW = if (showEvent) min(w * 0.56f, 200f) else w - 2 * pad
        val top = pad + 24f
        val rows = (firstCol + days + 6) / 7
        val cellW = gridW / 7f
        val cellH = min((h - top - pad) / (rows + 1), cellW)
        weekdays.forEachIndexed { i, wd ->
            label(wd, pad + cellW * (i + 0.5f), top + cellH * 0.7f, 9f, p.dim, medium, maxW = cellW, align = Paint.Align.CENTER)
        }
        val fs = (cellH * 0.48f).coerceIn(8f, 13f)
        for (day in 1..days) {
            val idx = firstCol + day - 1
            val cx = pad + cellW * (idx % 7 + 0.5f)
            val cy = top + cellH * (idx / 7 + 1.5f)
            if (day == today) {
                fill.color = p.accent
                c.drawCircle(d(cx), d(cy - fs * 0.35f), d(min(cellW, cellH) * 0.44f), fill)
            }
            label("$day", cx, cy, fs, if (day == today) p.onAccent else p.fg, if (day == today) medium else regular, maxW = cellW, align = Paint.Align.CENTER)
        }
        if (showEvent) {
            val ex = pad + gridW + 14f
            val ew = w - ex - pad
            label("NEXT", ex, top + 12f, 10f, p.accent, medium, maxW = ew)
            if (!snap.calendarPermitted) {
                label("Allow calendar access", ex, top + 32f, 12f, p.dim, maxW = ew)
            } else if (nextEv == null) {
                label("No upcoming events", ex, top + 32f, 12f, p.dim, maxW = ew)
            } else {
                label(nextEv.title, ex, top + 32f, 13.5f, p.fg, medium, maxW = ew)
                label(nextEv.timeLabel(snap.is24Hour), ex, top + 50f, 11.5f, p.dim, maxW = ew)
            }
        }
        hit("action:calendar", 0f, 0f, w, h)
    }

    private fun calDotGrid(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val cal = Calendar.getInstance().apply { timeInMillis = snap.nowWallMs }
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val month = SimpleDateFormat("MMM", Locale.getDefault()).format(cal.time).uppercase()
        val pad = if (h < 115f && w < 230f) 12f else 16f
        if (h < 115f) {
            val wide = w >= 230f
            val remaining = if (days - today == 1) "1 day left" else "${days - today} days left"
            val cy = h / 2f
            if (wide) {
                tag("$month · DAY $today/$days", pad, cy - 5f, maxW = w - 2 * pad - 80f)
                label(remaining, w - pad, cy - 5f, 11.5f, p.fg, medium, maxW = 80f, align = Paint.Align.RIGHT)
                ledStrip(pad, cy + 6f, w - 2 * pad, 11f, days, today.toFloat() / days, p.accent, gapDp = 2.5f)
            } else {
                tag("$month · DAY $today/$days", pad, cy - 13f)
                ledStrip(pad, cy - 4f, w - 2 * pad, 8f, 10, today.toFloat() / days, p.accent, gapDp = 2.5f)
                label(remaining, pad, cy + 22f, 10.5f, p.dim, maxW = w - 2 * pad)
            }
            hit("action:calendar", 0f, 0f, w, h)
            return
        }
        tag("$month · DAY $today/$days", pad, pad + 9f)
        val busyDays = snap.calendarEvents.mapNotNull { ev ->
            val ec = Calendar.getInstance().apply { timeInMillis = ev.beginMs }
            if (ec.get(Calendar.MONTH) == cal.get(Calendar.MONTH)) ec.get(Calendar.DAY_OF_MONTH) else null
        }.toSet()
        if (style.variantIndex == 3) {
            val r = (min(w, h) / 2f - 24f).coerceAtLeast(22f)
            ring(w / 2f, h / 2f + 6f, r, days, today.toFloat() / days, p.accent, 2.2f)
            dots("$today", w / 2f, h / 2f + 13f, r * 0.72f, p.fg, r * 1.2f)
        } else {
            val cols = if (w >= 250f) 11 else 7
            val rows = (days + cols - 1) / cols
            val top = pad + 26f
            val cw = (w - 2 * pad) / cols
            val ch = (h - top - pad) / rows
            val dotR = (min(cw, ch) * 0.30f).coerceIn(2.5f, 6.5f)
            for (day in 1..days) {
                val idx = day - 1
                val cx = pad + cw * (idx % cols + 0.5f)
                val cy = top + ch * (idx / cols + 0.5f)
                fill.color = when {
                    day == today -> p.accent
                    day in busyDays -> p.fg
                    day < today -> p.dim
                    else -> p.off
                }
                c.drawCircle(d(cx), d(cy), d(if (day == today) dotR * 1.25f else dotR), fill)
            }
        }
        hit("action:calendar", 0f, 0f, w, h)
    }

    /** Fit one appointment in a short card. Narrow cards move its time to the heading. */
    private fun WidgetPrimitives.CanvasScope.compactEvent(snap: WidgetSnapshot, agenda: Boolean) {
        val event = if (snap.calendarPermitted) snap.calendarEvents.firstOrNull { it.endMs >= snap.nowWallMs } else null
        val wide = w >= 230f
        val pad = if (wide) 16f else 12f
        val cy = h / 2f
        val heading = if (agenda) "Agenda" else "Upcoming"
        val time = event?.timeLabel(snap.is24Hour)
        val title = when {
            !snap.calendarPermitted -> "Grant calendar access"
            event == null -> "Schedule clear"
            else -> event.title
        }
        val date = SimpleDateFormat("EEE d MMM", Locale.getDefault()).apply {
            if (event?.allDay == true) timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(event?.beginMs ?: snap.nowWallMs))
        val headerWidth = w - 2 * pad - if (!wide && time != null) 56f else 0f
        tag(if (wide) "$heading · $date" else heading, pad, cy - 9f, maxW = headerWidth)
        if (!wide && time != null) {
            label(time, w - pad, cy - 9f, 10.5f, p.accent, medium, maxW = 54f, align = Paint.Align.RIGHT)
        }
        val inset = if (agenda) 9f else 0f
        if (agenda) {
            fill.color = p.chip
            c.drawRoundRect(d(pad), d(cy - 2f), d(w - pad), d(cy + 24f), d(8f), d(8f), fill)
        }
        var x = pad + inset
        if (wide && time != null) {
            label(time, x, cy + 15f, 12f, p.accent, medium, maxW = 58f)
            x += 66f
        }
        label(title, x, cy + 16f, if (wide) 15f else 13f, p.fg, medium, maxW = w - pad - inset - x)
        hit(if (snap.calendarPermitted) "action:calendar" else "action:grant_calendar", 0f, 0f, w, h)
    }

    private fun calDateTypo(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val now = Date(snap.nowWallMs)
        val dayNum = SimpleDateFormat("dd", Locale.getDefault()).format(now)
        val weekday = SimpleDateFormat("EEEE", Locale.getDefault()).format(now).uppercase()
        val month = SimpleDateFormat("MMMM", Locale.getDefault()).format(now).uppercase()
        val pad = if (h < 115f) 11f else 16f
        val v = style.variantIndex
        if (h < 115f) {
            val size = min(h * 0.78f, w * 0.23f)
            val gap = min(w * 0.07f, 16f)
            val x = w * 0.44f
            val cy = h / 2f
            dots(dayNum, x - gap, cy + size * 0.35f, size, if (v == 1) p.accent else p.fg,
                x - gap - pad, align = Paint.Align.RIGHT)
            label(month, x, cy - size * 0.09f, (w * 0.063f).coerceIn(9f, 14f), p.accent, medium, maxW = w - pad - x)
            label(weekday, x, cy + size * 0.35f, (w * 0.08f).coerceIn(11f, 21f), p.fg, medium, maxW = w - pad - x)
        } else if (v == 2 && w >= 220f) {
            dots(dayNum, pad, h * 0.68f, min(h * 0.62f, 68f), p.fg, w * 0.45f, align = Paint.Align.LEFT)
            tag(month, w * 0.52f, h * 0.42f, w * 0.42f)
            label(weekday, w * 0.52f, h * 0.66f, 15f, p.fg, medium, maxW = w * 0.42f)
        } else {
            tag(weekday, pad, pad + 9f)
            dots(dayNum, w / 2f, h * 0.64f, min(h * 0.44f, 64f), if (v == 1) p.accent else p.fg, w - 2 * pad)
            label(month, w / 2f, h - pad, 12f, p.dim, medium, maxW = w - 2 * pad, align = Paint.Align.CENTER)
        }
        hit("action:calendar", 0f, 0f, w, h)
    }

    private fun calAgenda(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        if (h < 115f) return@with compactEvent(snap, agenda = true)
        val pad = 16f
        val todayStr = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(snap.nowWallMs)).uppercase()
        tag("AGENDA · $todayStr", pad, pad + 9f)
        if (!snap.calendarPermitted) {
            label("Grant calendar access to view agenda", w / 2f, h / 2f + 6f, 12.5f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
            hit("action:grant_calendar", 0f, 0f, w, h)
            return
        }
        val items = snap.calendarEvents.filter { it.endMs >= snap.nowWallMs }.take(if (h >= 210f) 5 else 3)
        if (items.isEmpty()) {
            label("No events left today", w / 2f, h / 2f + 6f, 13f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
            hit("action:calendar", 0f, 0f, w, h)
            return
        }
        val top = pad + 26f
        val rowH = ((h - top - pad) / items.size).coerceAtLeast(24f)
        val fmt = SimpleDateFormat(if (snap.is24Hour) "HH:mm" else "h:mm a", Locale.getDefault())
        items.forEachIndexed { i, ev ->
            val l = pad
            val bt = top + i * rowH + 2f
            val bb = bt + rowH - 6f
            fill.color = p.chip
            c.drawRoundRect(d(l), d(bt), d(w - pad), d(bb), d(8f), d(8f), fill)
            fill.color = if (i == 0) p.accent else p.dim
            c.drawRoundRect(d(l + 6f), d(bt + 5f), d(l + 9f), d(bb - 5f), d(1.5f), d(1.5f), fill)
            val cy = (bt + bb) / 2f + 4f
            label(ev.title, l + 16f, cy, 12.5f, p.fg, medium, maxW = w - 2 * pad - 88f)
            val tStr = agendaWhen(ev, snap.nowWallMs, fmt)
            label(tStr, w - pad - 10f, cy, 10.5f, p.dim, medium, maxW = 68f, align = Paint.Align.RIGHT)
        }
        hit("action:calendar", 0f, 0f, w, h)
    }

    /** The reading, bar and its caption share a baseline across the one-row system cards. */
    private fun WidgetPrimitives.CanvasScope.compactMeter(value: String, ratio: Float, detail: String) {
        val wide = w >= 230f
        val pad = if (wide) 16f else 12f
        val cy = h / 2f
        val readWidth = min(w * 0.42f, if (value.length > 3) 84f else 68f)
        val meterX = pad + readWidth + if (wide) 14f else 6f
        val meterWidth = w - pad - meterX
        dots(value, pad, cy + 18f, if (wide) 32f else 24f, p.fg, readWidth, align = Paint.Align.LEFT)
        ledStrip(meterX, cy - 5f, meterWidth, 8f, if (wide) 12 else 6, ratio, p.accent, gapDp = 2.5f)
        label(detail, meterX, cy + 18f, if (wide) 11.5f else 9.5f, p.dim, maxW = meterWidth)
    }

    private fun sysCpu(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val cpu = snap.cpu
        val pad = if (h < 115f && w < 230f) 12f else 16f
        tag("CPU · ${cpu.thermalLabel.uppercase()}", pad, if (h < 115f) h / 2f - 13f else pad + 9f,
            dotColor = if (cpu.thermalLevel >= 2) p.accent else p.fg)
        if (!cpu.available) {
            if (h < 115f) {
                label("Frequency unavailable", pad, h / 2f + 13f, 13f, p.dim, maxW = w - 2 * pad)
            } else {
                glyph(Glyph.ERROR, w / 2f, h * 0.48f, 24f, p.dim)
                label("CPU freq restricted on device", w / 2f, h - pad - 4f, 11.5f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
            }
            hit("open", 0f, 0f, w, h)
            return
        }
        if (h < 115f) {
            val avgRatio = cpu.coreRatios.average().toFloat().coerceIn(0f, 1f)
            compactMeter("${cpu.avgMhz}", avgRatio, "MHz · ${cpu.coreRatios.size} cores")
        } else if (style.variantIndex == 1) {
            val avgRatio = cpu.coreRatios.average().toFloat().coerceIn(0f, 1f)
            val r = (min(w, h) / 2f - 24f).coerceAtLeast(22f)
            radialGauge(w / 2f, h / 2f + 4f, r, avgRatio, p.accent, 18)
            dots("${cpu.avgMhz}", w / 2f, h / 2f + 10f, 18f, p.fg, r * 1.4f)
            label("MHZ AVG", w / 2f, h - pad, 9.5f, p.dim, medium, align = Paint.Align.CENTER)
        } else {
            val cores = cpu.coreRatios
            val top = pad + 26f
            val bottom = h - pad - 18f
            val gap = 4f
            val bw = ((w - 2 * pad - gap * (cores.size - 1)) / cores.size).coerceAtLeast(6f)
            cores.forEachIndexed { idx, ratio ->
                val x = pad + idx * (bw + gap)
                fill.color = p.off
                c.drawRoundRect(d(x), d(top), d(x + bw), d(bottom), d(3f), d(3f), fill)
                val fh = (bottom - top) * ratio
                fill.color = if (ratio > 0.8f) p.accent else p.fg
                c.drawRoundRect(d(x), d(bottom - fh), d(x + bw), d(bottom), d(3f), d(3f), fill)
            }
            label("${cores.size} CORES", pad, h - pad + 2f, 10.5f, p.dim, medium, maxW = 90f)
            label("${cpu.avgMhz} / ${cpu.maxMhz} MHz", w - pad, h - pad + 2f, 10.5f, p.fg, medium, maxW = 140f, align = Paint.Align.RIGHT)
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun sysRam(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val ram = snap.ram
        val pad = if (h < 115f && w < 230f) 12f else 16f
        val usedGb = "%.1f".format(ram.usedBytes / (1024f * 1024f * 1024f))
        val totalGb = "%.0f".format(ram.totalBytes / (1024f * 1024f * 1024f))
        val pct = (ram.usedFraction * 100f).roundToInt()
        val v = style.variantIndex
        tag("RAM", pad, if (h < 115f) h / 2f - 13f else pad + 9f, dotColor = if (ram.lowMemory) p.accent else p.fg)
        if (h < 115f) {
            compactMeter("$pct%", ram.usedFraction, "$usedGb / $totalGb GB")
        } else when (v) {
            1 -> {
                dots("$pct%", pad, h * 0.52f, 30f, p.fg, w - 2 * pad, align = Paint.Align.LEFT)
                ledStrip(pad, h * 0.64f, w - 2 * pad, 10f, 12, ram.usedFraction, p.accent)
                label("$usedGb / $totalGb GB", pad, h - pad, 11.5f, p.dim, maxW = w - 2 * pad)
            }
            2 -> {
                val r = (min(w, h) / 2f - 24f).coerceAtLeast(22f)
                ring(w / 2f, h / 2f + 2f, r, 28, ram.usedFraction, p.accent, 2.2f)
                dots("$pct%", w / 2f, h / 2f + 9f, 18f, p.fg, r * 1.4f)
                label("$usedGb/$totalGb GB", w / 2f, h - 10f, 10.5f, p.dim, align = Paint.Align.CENTER)
            }
            else -> {
                val top = pad + 22f
                val bottom = h - pad - 24f
                val cols = 10
                val rows = 5
                val cw = (w - 2 * pad) / cols
                val ch = ((bottom - top) / rows).coerceAtLeast(4f)
                val lit = (ram.usedFraction * (cols * rows)).roundToInt()
                val dotR = min(cw, ch) * 0.30f
                for (i in 0 until cols * rows) {
                    val cx = pad + cw * (i % cols + 0.5f)
                    val cy = top + ch * (i / cols + 0.5f)
                    fill.color = if (i < lit) p.accent else p.off
                    c.drawCircle(d(cx), d(cy), d(dotR), fill)
                }
                dots("$usedGb GB", pad, h - pad + 2f, 16f, p.fg, w * 0.5f, align = Paint.Align.LEFT)
                label("$totalGb GB", w - pad, h - pad + 2f, 11.5f, p.dim, maxW = w * 0.4f, align = Paint.Align.RIGHT)
            }
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun sysStorage(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val st = snap.storage
        val pad = if (h < 115f && w < 230f) 12f else 16f
        val freeGb = (st.freeBytes / (1024f * 1024f * 1024f)).roundToInt()
        val totalGb = (st.totalBytes / (1024f * 1024f * 1024f)).roundToInt()
        val usedPct = (st.usedFraction * 100f).roundToInt()
        tag("STORAGE", pad, if (h < 115f) h / 2f - 13f else pad + 9f)
        if (h < 115f) {
            compactMeter("${freeGb}G", st.usedFraction, "Free of $totalGb GB")
        } else when (style.variantIndex) {
            1 -> {
                dots("${freeGb}G", pad, h * 0.54f, 30f, p.fg, w - 2 * pad, align = Paint.Align.LEFT)
                ledStrip(pad, h * 0.65f, w - 2 * pad, 10f, 14, st.usedFraction, p.accent)
                label("$freeGb GB free of $totalGb GB", pad, h - pad, 11f, p.dim, maxW = w - 2 * pad)
            }
            2 -> {
                val r = (min(w, h) / 2f - 24f).coerceAtLeast(22f)
                arcRing(w / 2f, h / 2f + 2f, r, 5f, st.usedFraction, p.accent)
                dots("$usedPct%", w / 2f, h / 2f + 9f, 18f, p.fg, r * 1.4f)
                label("${freeGb}GB FREE", w / 2f, h - 10f, 10.5f, p.dim, align = Paint.Align.CENTER)
            }
            else -> {
                val top = pad + 20f
                val bottom = h - pad - 24f
                val cw = (w - 2 * pad) / 10f
                val ch = ((bottom - top) / 10f).coerceAtLeast(3f)
                val lit = (st.usedFraction * 100f).roundToInt().coerceIn(0, 100)
                val dotR = min(cw, ch) * 0.30f
                for (i in 0 until 100) {
                    val cx = pad + cw * (i % 10 + 0.5f)
                    val cy = top + ch * (i / 10 + 0.5f)
                    fill.color = if (i < lit) p.fg else p.off
                    c.drawCircle(d(cx), d(cy), d(dotR), fill)
                }
                dots("${freeGb}GB", pad, h - pad + 2f, 16f, p.fg, w * 0.52f, align = Paint.Align.LEFT)
                label("FREE / ${totalGb}GB", w - pad, h - pad + 2f, 10.5f, p.dim, maxW = w * 0.45f, align = Paint.Align.RIGHT)
            }
        }
        hit("action:storage", 0f, 0f, w, h)
    }

    private fun sysNetwork(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val net = snap.network
        val pad = if (h < 115f && w < 230f) 12f else 16f
        val cy = h / 2f
        tag("NETWORK", pad, if (h < 115f) cy - 13f else pad + 9f, maxW = w - 2 * pad - 25f,
            dotColor = if (net.connected) p.accent else p.dim)
        if (!net.connected) {
            if (h < 115f) {
                glyph(Glyph.WIFI_OFF, pad + 10f, cy + 10f, 20f, p.dim)
                label("Offline", pad + 27f, cy + 15f, 14f, p.fg, medium)
            } else {
                glyph(Glyph.WIFI_OFF, w / 2f, h * 0.48f, 26f, p.dim)
                label("Offline", w / 2f, h - pad - 4f, 12.5f, p.dim, align = Paint.Align.CENTER)
            }
            hit("action:wifi", 0f, 0f, w, h)
            return
        }
        val detail = net.linkSpeedMbps?.let { "$it Mbps link" } ?: "↓${net.downMbps} ↑${net.upMbps} Mbps"
        if (h < 115f && w >= 230f) {
            val x = w * 0.54f
            signalBars(pad, cy + 16f, 18f, net.signalLevel, p.fg)
            dots(net.transport.uppercase(), pad + 30f, cy + 16f, 24f, p.fg, x - pad - 40f, align = Paint.Align.LEFT)
            label(if (net.validated) "VALIDATED" else "LIMITED", x, cy - 10f, 10f, if (net.validated) p.dim else p.accent,
                medium, maxW = w - pad - x)
            label(detail, x, cy + 15f, 14f, p.fg, medium, maxW = w - pad - x)
        } else if (h < 115f) {
            signalBars(w - pad - 21f, cy - 13f, 11f, net.signalLevel, p.fg)
            dots(net.transport.uppercase(), pad, cy + 8f, 19f, p.fg, w - 2 * pad, align = Paint.Align.LEFT)
            label(detail, pad, cy + 22f, 10f, p.dim, maxW = w - 2 * pad)
        } else {
            signalBars(w - pad - 24f, pad + 10f, 14f, net.signalLevel, p.fg)
            dots(net.transport.uppercase(), pad, h * 0.52f, 22f, p.fg, w - 2 * pad, align = Paint.Align.LEFT)
            label(detail, pad, h * 0.72f, 12f, p.dim, maxW = w - 2 * pad)
            label(if (net.validated) "VALIDATED" else "LIMITED", pad, h - pad, 10f, if (net.validated) p.fg else p.accent, medium)
        }
        hit("action:wifi", 0f, 0f, w, h)
    }

    private fun sysThroughput(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val net = snap.network
        val pad = if (h < 115f && w < 230f) 12f else 16f
        val cy = h / 2f
        tag("THROUGHPUT · ${net.transport.uppercase()}", pad, if (h < 115f) cy - 14f else pad + 9f)
        val rxFmt = formatBytes(net.totalRxBytes)
        val txFmt = formatBytes(net.totalTxBytes)
        val rxRate = "${formatBytes(net.rxRateBytesPerSec)}/s"
        val txRate = "${formatBytes(net.txRateBytesPerSec)}/s"
        if (h < 115f) {
            val graph = w >= 260f && net.historyRx.size >= 2 && style.variantIndex == 0
            val valuesWidth = if (graph) w * 0.58f else w - 2 * pad
            val col = (valuesWidth - 8f) / 2f
            val txX = pad + col + 8f
            val fs = if (w < 230f) 17f else 21f
            dots("↓$rxFmt", pad, cy + 7f, fs, p.fg, col, align = Paint.Align.LEFT)
            dots("↑$txFmt", txX, cy + 7f, fs, p.accent, col, align = Paint.Align.LEFT)
            label(rxRate, pad, cy + 22f, 10.5f, p.dim, maxW = col)
            label(txRate, txX, cy + 22f, 10.5f, p.dim, maxW = col)
            if (graph) sparkline(pad + valuesWidth + 8f, cy - 14f, w - pad, cy + 16f, net.historyRx, p.accent)
        } else {
            if (style.variantIndex == 0 && net.historyRx.size >= 2) {
                sparkline(pad, pad + 26f, w - pad, h - pad - 22f, net.historyRx, p.accent, barMode = false)
            } else {
                val mid = (w - 2 * pad - 12f) / 2f
                dots(rxFmt, pad, h * 0.54f, 22f, p.fg, mid, align = Paint.Align.LEFT)
                label("RX TOTAL", pad, h * 0.70f, 9.5f, p.dim, medium, maxW = mid)
                dots(txFmt, w - pad, h * 0.54f, 22f, p.accent, mid, align = Paint.Align.RIGHT)
                label("TX TOTAL", w - pad, h * 0.70f, 9.5f, p.dim, medium, maxW = mid, align = Paint.Align.RIGHT)
            }
            label("↓ $rxRate  ↑ $txRate", pad, h - pad + 2f, 11f, p.dim, maxW = w - 2 * pad)
        }
        hit("action:wifi", 0f, 0f, w, h)
    }

    private fun formatBytes(b: Long): String = when {
        b >= 1_000_000_000L -> "%.1fG".format(b / 1_000_000_000.0)
        b >= 1_000_000L -> "%.1fM".format(b / 1_000_000.0)
        b >= 1_000L -> "%.0fK".format(b / 1_000.0)
        else -> "${b}B"
    }
}

/**
 * Right-hand label of an agenda row: "TODAY" / "TMRW" / weekday for all-day events, the time for today's events
 * and "FRI 9:00 AM" for later days. All-day events are stored at UTC midnight, so their date is read in UTC.
 */
private fun agendaWhen(ev: dev.island.integrations.CalendarProvider.EventItem, nowMs: Long, time: SimpleDateFormat): String {
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val day = java.time.Instant.ofEpochMilli(ev.beginMs).atZone(if (ev.allDay) java.time.ZoneOffset.UTC else zone).toLocalDate()
    val dayLabel = when (java.time.temporal.ChronoUnit.DAYS.between(today, day)) {
        0L -> if (ev.allDay) "TODAY" else ""
        1L -> "TMRW"
        else -> day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()).uppercase()
    }
    if (ev.allDay || ev.beginMs <= nowMs && dayLabel.isEmpty()) return dayLabel.ifEmpty { "NOW" }
    val t = time.format(Date(ev.beginMs)).uppercase()
    return if (dayLabel.isEmpty()) t else "$dayLabel $t"
}

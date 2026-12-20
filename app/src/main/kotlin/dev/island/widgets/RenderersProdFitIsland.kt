package dev.island.widgets

import android.graphics.Paint
import android.graphics.RectF
import dev.island.integrations.FitnessProvider
import dev.island.integrations.WeatherProvider
import dev.island.model.ActivityType
import dev.island.model.Glyph
import dev.island.model.IslandMode
import dev.island.model.SmartSource
import dev.island.model.WidgetCategory
import dev.island.model.WidgetKind
import dev.island.model.formatDuration
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

internal object RenderersProdFitIsland {
    fun draw(
        scope: WidgetPrimitives.CanvasScope,
        kind: WidgetKind,
        snap: WidgetSnapshot,
        drawChronoTime: Boolean,
    ): RectF? {
        if (!snap.fitnessRich.available && kind.category == WidgetCategory.FITNESS &&
            kind !in setOf(WidgetKind.FITNESS_STEPS, WidgetKind.FITNESS_WEEKLY, WidgetKind.FITNESS_RINGS,
                WidgetKind.FITNESS_WORKOUT_LAUNCHER, WidgetKind.FITNESS_BREATHING_TIMER)
        ) {
            scope.compactMessage(Glyph.BOLT, kind.title, "Data unavailable")
            scope.hit("open", 0f, 0f, scope.w, scope.h)
            return null
        }
        return drawCard(scope, kind, snap, drawChronoTime)
    }

    private fun drawCard(
        scope: WidgetPrimitives.CanvasScope,
        kind: WidgetKind,
        snap: WidgetSnapshot,
        drawChronoTime: Boolean,
    ): RectF? = when (kind) {
        WidgetKind.PROD_POMODORO -> prodPomodoro(scope, snap, drawChronoTime)
        WidgetKind.PROD_COUNTDOWN -> { prodCountdown(scope, snap); null }
        WidgetKind.PROD_FOCUS -> prodFocus(scope, snap, drawChronoTime)
        WidgetKind.PROD_HABITS -> { prodHabits(scope, snap); null }
        WidgetKind.PROD_TIMELINE -> { prodTimeline(scope, snap); null }
        WidgetKind.FITNESS_RINGS -> { fitRings(scope, snap); null }
        WidgetKind.FITNESS_STEPS -> { fitSteps(scope, snap); null }
        WidgetKind.FITNESS_DISTANCE -> { fitDistance(scope, snap); null }
        WidgetKind.FITNESS_CALORIES -> { fitCalories(scope, snap); null }
        WidgetKind.FITNESS_EXERCISE -> { fitExercise(scope, snap); null }
        WidgetKind.FITNESS_WEEKLY -> { fitWeekly(scope, snap); null }
        WidgetKind.FITNESS_WORKOUT_LAUNCHER -> { fitWorkoutLauncher(scope, snap); null }
        WidgetKind.FITNESS_WORKOUT_TIMER -> { fitWorkoutTimer(scope, snap); null }
        WidgetKind.FITNESS_HYDRATION -> { fitHydration(scope, snap); null }
        WidgetKind.FITNESS_NUTRITION -> { fitNutrition(scope, snap); null }
        WidgetKind.FITNESS_SLEEP -> { fitSleep(scope, snap); null }
        WidgetKind.FITNESS_WEIGHT -> { fitWeight(scope, snap); null }
        WidgetKind.FITNESS_STREAK -> { fitStreak(scope, snap); null }
        WidgetKind.FITNESS_RECOVERY -> { fitRecovery(scope, snap); null }
        WidgetKind.FITNESS_SUMMARY -> { fitSummary(scope, snap); null }
        WidgetKind.FITNESS_WORKOUT_CALENDAR -> { fitWorkoutCalendar(scope, snap); null }
        WidgetKind.FITNESS_PERSONAL_RECORDS -> { fitPersonalRecords(scope, snap); null }
        WidgetKind.FITNESS_BREATHING_TIMER -> { fitBreathingTimer(scope, snap); null }
        WidgetKind.FITNESS_TRAINING_LOAD -> { fitTrainingLoad(scope, snap); null }
        WidgetKind.FITNESS_GOALS -> { fitGoals(scope, snap); null }
        WidgetKind.ISLAND_DASHBOARD -> { islandDashboard(scope, snap); null }
        WidgetKind.ISLAND_CONTROLS -> { islandControls(scope, snap); null }
        WidgetKind.ISLAND_LIVE -> { islandLive(scope, snap); null }
        WidgetKind.ISLAND_PRESETS -> { islandPresets(scope, snap); null }
        WidgetKind.SMART_CONTEXT -> smartContext(scope, snap, drawChronoTime)
        else -> null
    }

    /** Keep the number and its description together even on a wide, one-row widget. */
    private fun WidgetPrimitives.CanvasScope.compactMetric(value: String, heading: String, detail: String) {
        val wide = w >= 230f
        val pad = if (wide) 14f else 10f
        val cy = h / 2f
        val size = min(h - 2 * pad, w * 0.29f).coerceAtMost(64f)
        val radius = d(size * 0.3f)
        fill.color = p.chip
        c.drawRoundRect(d(pad), d(cy - size / 2f), d(pad + size), d(cy + size / 2f), radius, radius, fill)
        val font = min(size * 0.65f, 36f)
        dots(value, pad + size / 2f, cy + font * 0.34f, font, p.fg, size - 6f)
        val x = pad + size + pad
        val space = w - x - pad
        tag(heading, x, cy - 6f, space)
        label(detail, x, cy + 14f, if (wide) 16f else 12f, p.fg, medium, maxW = space)
    }

    private fun WidgetPrimitives.CanvasScope.compactMessage(icon: Glyph, title: String, message: String) {
        val left = if (w >= 230f) 56f else 10f
        if (w >= 230f) glyph(icon, 28f, h / 2f, 24f, p.dim)
        tag(title, left, h / 2f - 6f)
        label(message, left, h / 2f + 13f, if (w >= 230f) 14f else 11f, p.fg, medium, maxW = w - left - 10f)
    }

    private fun prodPomodoro(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot, drawTime: Boolean): RectF? = with(s) {
        val t = snap.timer
        val short = h < 115f
        val pad = if (short) 10f else 16f
        if (t?.remainingMs == null) {
            tag("FOCUS TIMER", pad, pad + 10f)
            if (!short) glyph(Glyph.TIMER, w / 2f, h * 0.40f, 28f, p.dim)
            val bh = if (short) 30f else 34f
            val bw = (w - 2 * pad - 12f) / 3f
            val top = h - pad - bh
            listOf(1, 5, 25).forEachIndexed { i, m ->
                val l = pad + i * (bw + 6f)
                pillButton("start:$m", "${m}m", l, top, l + bw, top + bh, filled = m == 25)
            }
            hit("open", 0f, 0f, w, top - 4f)
            return null
        }
        if (short) {
            val secs = (t.remainingMs / 1000L).coerceAtLeast(0L)
            val cy = h / 2f
            val radius = if (w >= 230f) 20f else 17f
            val right = if (t.ours) w - pad - radius * 2 - 10f else w - pad
            val title = t.label.ifBlank { "Focus" }
            val slot = if (w >= 230f) {
                val timeWidth = min((right - pad) * 0.52f, if (secs >= 3600) 134f else 104f)
                val x = pad + timeWidth + 14f
                val width = right - x
                tag(title, x, if (t.totalMs > 0) cy - 5f else cy + 4f, width)
                if (t.totalMs > 0) {
                    ledStrip(x, cy + 5f, width, 7f, if (width < 96f) 8 else 14,
                        t.remainingMs.toFloat() / t.totalMs, if (t.running) p.accent else p.dim, gapDp = 2.5f)
                }
                RectF(pad, cy - 26f, pad + timeWidth, cy + 26f)
            } else {
                tag(title, pad, pad + 9f, right - pad)
                RectF(pad, 23f, right, h - 6f)
            }
            // The host sizes its Chronometer from the slot height. Leave room for H:MM:SS.
            val maxHeight = slot.width() / (if (secs >= 3600) 3.2f else 2f)
            if (slot.height() > maxHeight) slot.inset(0f, (slot.height() - maxHeight) / 2f)
            if (drawTime) {
                val font = min(slot.height() * 0.62f, 40f)
                dots("%02d:%02d".format(secs / 60, secs % 60), slot.centerX(), slot.centerY() + font * 0.34f,
                    font, p.fg, slot.width())
            }
            if (t.ours) circleButton(if (t.running) "timer:pause" else "timer:resume",
                if (t.running) Glyph.PAUSE else Glyph.PLAY, w - pad - radius, cy, radius, true)
            hit("open", 0f, 0f, if (t.ours) right + 6f else w, h)
            return slot
        }
        val size = min(w, h)
        val cx = w / 2f
        val cy = h / 2f - 4f
        val r = (size / 2f - 18f).coerceAtLeast(24f)
        val frac = if (t.totalMs > 0) 1f - t.remainingMs.toFloat() / t.totalMs else 0f
        if (style.variantIndex == 2) arcRing(cx, cy, r, 4.5f, 1f - frac, if (t.running) p.accent else p.dim)
        else ring(cx, cy, r, 40, 1f - frac, if (t.running) p.accent else p.dim, 2.3f)
        label(t.label.ifBlank { "Focus" }.uppercase(), cx, cy - r * 0.42f, 10f, p.dim, medium, maxW = r * 1.4f, align = Paint.Align.CENTER)
        val slot = RectF(cx - r * 0.85f, cy - r * 0.3f, cx + r * 0.85f, cy + r * 0.3f)
        if (drawTime) {
            val secs = (t.remainingMs / 1000L).coerceAtLeast(0L)
            dots("%02d:%02d".format(secs / 60, secs % 60), cx, cy + r * 0.14f, r * 0.36f, p.fg, r * 1.5f)
        }
        if (t.ours) {
            circleButton(if (t.running) "timer:pause" else "timer:resume", if (t.running) Glyph.PAUSE else Glyph.PLAY, cx, cy + r * 0.56f, 13f, false)
        }
        hit("open", 0f, 0f, w, cy + r * 0.3f)
        return slot
    }

    private fun prodCountdown(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val pad = 16f
        val c0 = snap.countdown
        if (h < 115f) {
            if (c0 == null) compactMessage(Glyph.CALENDAR, "Countdown", "Tap to add one")
            else compactMetric(c0.big, "${c0.unit} · ${c0.date}", c0.title)
            hit("action:countdowns", 0f, 0f, w, h)
            return
        }
        if (c0 == null) {
            tag("Countdown", pad, pad + 10f)
            glyph(Glyph.CALENDAR, w / 2f, h / 2f, 28f, p.dim)
            label("Tap to add one", w / 2f, h - pad - 2f, 12.5f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
            hit("action:countdowns", 0f, 0f, w, h)
            return
        }
        tag(c0.title, pad, pad + 10f)
        if (style.variantIndex == 3 && snap.countdowns.size > 1 && w >= 240f) {
            val items = snap.countdowns.take(2)
            val cw = (w - 2 * pad - 8f) / 2f
            items.forEachIndexed { i, cd ->
                val l = pad + i * (cw + 8f)
                fill.color = p.chip
                c.drawRoundRect(d(l), d(pad + 22f), d(l + cw), d(h - pad), d(12f), d(12f), fill)
                dots(cd.big, l + cw / 2f, h * 0.58f, 30f, p.fg, cw - 12f)
                label("${cd.unit} · ${cd.title}", l + cw / 2f, h - pad - 10f, 10f, p.accent, medium, maxW = cw - 12f, align = Paint.Align.CENTER)
            }
        } else {
            dots(c0.big, w / 2f, h * 0.64f, min(h * 0.42f, 62f), p.fg, w - 2 * pad)
            label(c0.unit, w / 2f, h * 0.64f + 16f, 12f, p.accent, medium, align = Paint.Align.CENTER)
            label(c0.date, w / 2f, h - pad + 2f, 11.5f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
        }
        hit("action:countdowns", 0f, 0f, w, h)
    }

    private fun prodFocus(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot, drawTime: Boolean): RectF? = with(s) {
        val pad = if (h < 115f) 10f else 16f
        val t = snap.timer
        val sw = snap.stopwatch
        if (h < 115f) {
            val half = (w - 2 * pad - 8f) / 2f
            val secs = ((t?.remainingMs ?: 1_500_000L) / 1000L).coerceAtLeast(0L)
            val swSecs = (sw.elapsedMs / 1000L).coerceAtLeast(0L)
            pillButton(
                if (t?.remainingMs != null && t.ours) (if (t.running) "timer:pause" else "timer:resume") else "start:25",
                if (w < 230f) "25m" else "Focus %02d:%02d".format(secs / 60, secs % 60),
                pad, pad + 14f, pad + half, h - pad, filled = true,
            )
            pillButton(
                "sw:toggle",
                if (w < 230f) "SW" else "SW %02d:%02d".format(swSecs / 60, swSecs % 60),
                pad + half + 8f, pad + 14f, w - pad, h - pad,
            )
            tag("FOCUS CONSOLE", pad, pad + 8f)
            return null
        }
        if (t?.remainingMs != null && w < 240f) return prodPomodoro(s, snap, drawTime)
        tag("FOCUS CONSOLE", pad, pad + 9f)
        val half = (w - 2 * pad - 10f) / 2f
        // Left pane: Timer / quick 25m focus
        fill.color = p.chip
        c.drawRoundRect(d(pad), d(pad + 22f), d(pad + half), d(h - pad), d(12f), d(12f), fill)
        if (t?.remainingMs != null) {
            label(t.label.ifBlank { "TIMER" }.uppercase(), pad + 12f, pad + 40f, 10f, p.dim, medium, maxW = half - 24f)
            val secs = (t.remainingMs / 1000L).coerceAtLeast(0L)
            dots("%02d:%02d".format(secs / 60, secs % 60), pad + half / 2f, h * 0.66f, 22f, p.fg, half - 16f)
            if (t.ours) pillButton(if (t.running) "timer:pause" else "timer:resume", if (t.running) "Pause" else "Resume", pad + 10f, h - pad - 30f, pad + half - 10f, h - pad - 6f)
        } else {
            label("POMODORO", pad + 12f, pad + 40f, 10f, p.dim, medium, maxW = half - 24f)
            dots("25:00", pad + half / 2f, h * 0.62f, 22f, p.fg, half - 16f)
            pillButton("start:25", "Start 25m", pad + 10f, h - pad - 30f, pad + half - 10f, h - pad - 6f, filled = true)
        }
        // Right pane: Stopwatch
        val rx = pad + half + 10f
        fill.color = p.chip
        c.drawRoundRect(d(rx), d(pad + 22f), d(rx + half), d(h - pad), d(12f), d(12f), fill)
        label("STOPWATCH", rx + 12f, pad + 40f, 10f, p.dim, medium, maxW = half - 24f)
        val swSecs = (sw.elapsedMs / 1000L).coerceAtLeast(0L)
        dots("%02d:%02d".format(swSecs / 60, swSecs % 60), rx + half / 2f, h * 0.62f, 22f, if (sw.running) p.accent else p.fg, half - 16f)
        pillButton("sw:toggle", if (sw.running) "Pause" else "Start", rx + 10f, h - pad - 30f, rx + half - 10f, h - pad - 6f)
        return null
    }

    private fun prodHabits(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val hb = snap.habits
        val short = h < 115f
        val pad = if (short) 10f else 16f
        if (short && hb.items.isEmpty()) {
            compactMessage(Glyph.CHECK, "Habits", "Add habits in Studio")
            hit("action:habits_setup", 0f, 0f, w, h)
            return
        }
        tag("HABITS · ${hb.todayDone}/${hb.total}", pad, pad + 9f)
        if (hb.items.isEmpty()) {
            glyph(Glyph.CHECK, w / 2f, h * 0.48f, 26f, p.dim)
            label("Add habits in Studio", w / 2f, h - pad - 4f, 12f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
            hit("action:habits_setup", 0f, 0f, w, h)
            return
        }
        val showMatrix = style.variantIndex == 0 && w >= 260f && hb.dayCompletionFractions.isNotEmpty()
        val leftW = if (showMatrix) (w - 2 * pad) * 0.52f else (w - 2 * pad)
        val top = if (short) pad + 14f else pad + 24f
        val rows = hb.items.take(if (short) 2 else 3)
        val rowH = ((h - top - pad) / rows.size).coerceAtLeast(15f)
        rows.forEachIndexed { idx, item ->
            val cy = top + rowH * (idx + 0.5f)
            val l = pad
            val r = pad + leftW
            fill.color = if (item.doneToday) p.accent else p.off
            c.drawCircle(d(l + 8f), d(cy), d(6f), fill)
            label(item.title, l + 22f, cy + 4f, 12.5f, if (item.doneToday) p.fg else p.dim, medium, maxW = leftW - 26f)
            hit("habit:toggle:${item.id}", l, cy - rowH / 2f, r, cy + rowH / 2f)
        }
        if (showMatrix) {
            val cols = 7
            val mRows = 5
            val matrixTop = if (short) pad else top
            val ch = (h - matrixTop - pad) / mRows
            val cw = (w - 2 * pad - leftW - 12f) / cols
            val mx = pad + leftW + 12f
            val dotR = min(cw, ch) * 0.30f
            hb.dayCompletionFractions.takeLast(35).forEachIndexed { i, frac ->
                val cx = mx + cw * (i % cols + 0.5f)
                val cy = matrixTop + ch * (i / cols + 0.5f)
                fill.color = when {
                    frac >= 0.99f -> p.accent
                    frac > 0f -> p.fg
                    else -> p.off
                }
                c.drawCircle(d(cx), d(cy), d(dotR), fill)
            }
        }
    }

    private fun prodTimeline(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val cal = Calendar.getInstance().apply { timeInMillis = snap.nowWallMs }
        val minsOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val dayFrac = (minsOfDay / 1440f).coerceIn(0f, 1f)
        val heading = "DAY PROGRESS · ${(dayFrac * 100f).roundToInt()}%"
        val nextEv = snap.calendarEvents.firstOrNull { it.endMs >= snap.nowWallMs }
        val line1 = if (snap.timer?.remainingMs != null) "Timer: ${snap.timer.label}" else "Habits: ${snap.habits.todayDone}/${snap.habits.total} complete"
        val line2 = nextEv?.let { "Next: ${it.title}" } ?: "No upcoming events"
        if (short) {
            val gap = min(21f, h * 0.27f)
            tag(heading, pad, h / 2f - gap + 3f)
            ledStrip(pad, h / 2f - 3.5f, w - 2 * pad, 7f, if (w < 230f) 10 else 16, dayFrac, p.accent, gapDp = 2.5f)
            val txt = if (w < 230f) line1 else "$line1 · $line2"
            label(txt, pad, h / 2f + gap + 4f, 11.5f, p.fg, medium, maxW = w - 2 * pad)
        } else {
            tag(heading, pad, pad + 9f)
            ledStrip(pad, pad + 26f, w - 2 * pad, 10f, 16, dayFrac, p.accent)
            label(line1, pad, h - pad - 18f, 12.5f, p.fg, medium, maxW = w - 2 * pad)
            label(line2, pad, h - pad + 2f, 11.5f, p.dim, maxW = w - 2 * pad)
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun fitnessUnavailable(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot, title: String): Boolean = with(s) {
        if (snap.fitness.availability == FitnessProvider.Availability.READY) return false
        val msg = if (snap.fitness.availability == FitnessProvider.Availability.PERMISSION_DENIED) {
            "Grant activity recognition"
        } else {
            "Step sensor unavailable"
        }
        if (h < 115f) {
            compactMessage(Glyph.BOLT, title, msg)
        } else {
            val pad = 16f
            tag(title, pad, pad + 9f)
            glyph(Glyph.BOLT, w / 2f, h * 0.48f, 24f, p.dim)
            label(msg, w / 2f, h - pad - 4f, 11.5f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
        }
        hit("action:grant_fitness", 0f, 0f, w, h)
        return true
    }

    private fun fitRings(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        if (fitnessUnavailable(s, snap, "ACTIVITY RINGS")) return
        val f = snap.fitness
        val short = h < 115f
        val pad = if (short) 10f else 14f
        val r = if (short) ((h - 2 * pad) / 2f).coerceAtLeast(18f) else (min(w, h) / 2f - 22f).coerceAtLeast(22f)
        val cx = if (short || w > h * 1.4f) pad + r + 4f else w / 2f
        val cy = h / 2f
        arcRing(cx, cy, r, if (short) 3.5f else 5f, f.progress, p.accent)
        arcRing(cx, cy, r * 0.72f, if (short) 3f else 4.5f, snap.habits.todayProgress, p.fg)
        if (short || w > h * 1.4f) {
            val tx = cx + r + 12f
            val tw = (w - tx - pad).coerceAtLeast(24f)
            val narrow = tw < 130f
            val progress = "${(f.progress * 100).roundToInt()}%"
            val steps = if (narrow) progress else "${f.todaySteps} / ${f.goal}"
            val details = if (narrow) "${f.todaySteps} steps" else "${f.activeMinutes} min active · ${snap.habits.todayDone}/${snap.habits.total} habits"
            val gap = min(21f, h * 0.25f)
            tag("ACTIVITY", tx, cy - gap + 3f, tw)
            dots(steps, tx, cy + 7f, if (narrow) 18f else 25f, p.fg, tw, align = Paint.Align.LEFT)
            label(details, tx, cy + gap + 4f, if (narrow) 10f else 11.5f, p.dim, maxW = tw)
        } else {
            dots("${(f.progress * 100).roundToInt()}%", cx, cy + 6f, 16f, p.fg, r * 1.1f)
            label("${f.todaySteps} steps", cx, h - 10f, 10.5f, p.dim, align = Paint.Align.CENTER)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitDistance(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val distText = String.format(Locale.US, "%.2f", fr.distanceKm)
        if (short) {
            compactMetric(distText, "DISTANCE · KM", "${snap.fitness.todaySteps} steps")
        } else {
            tag("DISTANCE", pad, pad + 9f)
            dots(distText, pad, h * 0.58f, min(h * 0.36f, 40f), p.fg, w - 2 * pad, align = Paint.Align.LEFT)
            label("kilometers · ${snap.fitness.todaySteps} steps", pad, h - pad, 11.5f, p.dim, maxW = w - 2 * pad)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitCalories(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val ratio = if (fr.moveGoalKcal > 0) (fr.moveKcal.toFloat() / fr.moveGoalKcal).coerceIn(0f, 1f) else 0f
        if (short) {
            compactMetric("${fr.moveKcal}", "MOVE KCAL", "/ ${fr.moveGoalKcal} kcal")
        } else {
            tag("ACTIVE CALORIES", pad, pad + 9f)
            dots("${fr.moveKcal}", w / 2f, h * 0.54f, min(h * 0.34f, 38f), p.accent, w - 2 * pad)
            label("/ ${fr.moveGoalKcal} kcal goal", w / 2f, h * 0.73f, 11f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
            ledStrip(pad, h - pad - 10f, w - 2 * pad, 6f, 12, ratio, p.accent)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitExercise(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val ratio = if (fr.exerciseGoalMin > 0) (fr.exerciseMin.toFloat() / fr.exerciseGoalMin).coerceIn(0f, 1f) else 0f
        if (short) {
            compactMetric("${fr.exerciseMin}m", "EXERCISE", "/ ${fr.exerciseGoalMin} min")
        } else {
            val r = (min(w, h) / 2f - 24f).coerceAtLeast(22f)
            tag("EXERCISE", pad, pad + 9f)
            arcRing(w / 2f, h / 2f + 4f, r, 4.5f, ratio, p.accent)
            dots("${fr.exerciseMin}", w / 2f, h / 2f + 10f, r * 0.68f, p.fg, r * 1.3f)
            label("${fr.exerciseGoalMin} min goal", w / 2f, h - 10f, 10.5f, p.dim, align = Paint.Align.CENTER)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitWorkoutLauncher(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val short = h < 115f
        val pad = if (short) 10f else 16f
        tag("WORKOUT LAUNCHER", pad, pad + 9f)
        if (short && w < 230f) {
            val bh = min(32f, h - 28f)
            val y = h - bh - 8f
            pillButton("action:fitness_workouts", "Start Workout", pad, y, w - pad, y + bh, filled = true)
        } else {
            val bw = ((w - pad * 2 - 16f) / 3f).coerceAtLeast(44f)
            val bh = if (short) min(34f, h - 28f) else 42f
            val y = if (short) h - bh - 8f else h / 2f - bh / 2f + 8f
            pillButton("action:fitness_walk", "Walk", pad, y, pad + bw, y + bh, filled = false)
            pillButton("action:fitness_run", "Run", pad + bw + 8f, y, pad + bw * 2f + 8f, y + bh, filled = true)
            pillButton("action:fitness_lift", "Lift", pad + (bw + 8f) * 2f, y, pad + bw * 3f + 16f, y + bh, filled = false)
        }
    }

    private fun fitWorkoutTimer(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val pad = if (h < 115f) 10f else 16f
        if (fr.activeWorkoutTitle != null) {
            compactMetric("${fr.activeWorkoutMinutes}m", "ACTIVE WORKOUT", fr.activeWorkoutTitle)
        } else {
            compactMetric("00:00", "WORKOUT TIMER", "Tap to start a session")
        }
        hit("action:fitness_workouts", 0f, 0f, w, h)
    }

    private fun fitHydration(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val ratio = if (fr.waterGoalMl > 0) (fr.waterMl.toFloat() / fr.waterGoalMl).coerceIn(0f, 1f) else 0f
        if (short && w < 230f) {
            compactMetric("${fr.waterMl}", "HYDRATION", "/ ${fr.waterGoalMl} ml")
            hit("action:fitness", 0f, 0f, w, h)
        } else if (!short) {
            tag("HYDRATION", pad, pad + 9f)
            dots("${fr.waterMl}", pad, h * 0.48f, 32f, p.fg, w - 2 * pad, align = Paint.Align.LEFT)
            label("/ ${fr.waterGoalMl} ml target", pad, h * 0.61f, 11.5f, p.dim, maxW = w - 2 * pad)
            ledStrip(pad, h * 0.68f, w - 2 * pad, 6f, 12, ratio, p.accent)
            val bw = (w - pad * 2 - 10f) / 2f
            val by = h - pad - 30f
            hit("action:fitness", 0f, 0f, w, by - 4f)
            pillButton("fitness:water:250", "+250 ml", pad, by, pad + bw, by + 30f, filled = false)
            pillButton("fitness:water:500", "+500 ml", pad + bw + 10f, by, w - pad, by + 30f, filled = true)
        } else {
            tag("HYDRATION · ${fr.waterGoalMl} ML", pad, pad + 9f)
            val bw = min(92f, (w - pad * 2) * 0.36f)
            dots("${fr.waterMl} ml", pad, h * 0.72f, 22f, p.fg, w - pad * 2 - bw - 12f, align = Paint.Align.LEFT)
            pillButton("fitness:water:250", "+250 ml", w - pad - bw, h / 2f - 15f, w - pad, h / 2f + 15f, filled = true)
            hit("action:fitness", 0f, 0f, w - pad - bw - 4f, h)
        }
    }

    private fun fitNutrition(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val ratio = if (fr.caloriesGoal > 0) (fr.caloriesEaten.toFloat() / fr.caloriesGoal).coerceIn(0f, 1f) else 0f
        if (short) {
            compactMetric("${fr.caloriesEaten}", "NUTRITION KCAL", "P ${fr.proteinG}g · C ${fr.carbsG}g · F ${fr.fatG}g")
        } else {
            tag("NUTRITION", pad, pad + 9f)
            dots("${fr.caloriesEaten}", pad, h * 0.50f, 32f, p.accent, w - 2 * pad, align = Paint.Align.LEFT)
            label("/ ${fr.caloriesGoal} kcal · P ${fr.proteinG}g · C ${fr.carbsG}g · F ${fr.fatG}g", pad, h * 0.68f, 11.5f, p.dim, maxW = w - 2 * pad)
            ledStrip(pad, h - pad - 10f, w - 2 * pad, 6f, 14, ratio, p.accent)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitSleep(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val hrs = String.format(Locale.US, "%.1f", fr.sleepHours)
        if (short) {
            compactMetric("${hrs}h", "SLEEP", "Goal ${String.format(Locale.US, "%.1f", fr.sleepGoalHours)}h")
        } else {
            tag("SLEEP", pad, pad + 9f)
            dots("${hrs}h", w / 2f, h * 0.56f, min(h * 0.34f, 36f), p.fg, w - 2 * pad)
            label("Goal ${String.format(Locale.US, "%.1f", fr.sleepGoalHours)} hrs", w / 2f, h * 0.76f, 11f, p.dim, align = Paint.Align.CENTER)
            ledStrip(pad, h - pad - 10f, w - 2 * pad, 6f, 10, (fr.sleepHours / fr.sleepGoalHours.coerceAtLeast(1f)).coerceIn(0f, 1f), p.accent)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitWeight(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val wt = String.format(Locale.US, "%.1f", fr.weightKg)
        if (short) {
            compactMetric("$wt", "WEIGHT KG", "Target ${String.format(Locale.US, "%.1f", fr.targetWeightKg)} kg")
        } else {
            tag("BODY WEIGHT", pad, pad + 9f)
            dots(wt, w / 2f, h * 0.56f, min(h * 0.34f, 36f), p.fg, w - 2 * pad)
            label("kg · Target ${String.format(Locale.US, "%.1f", fr.targetWeightKg)} kg", w / 2f, h - pad, 11f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitStreak(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        if (short) {
            compactMetric("${fr.streakDays}d", "STREAK", "Consecutive active days")
        } else {
            tag("FITNESS STREAK", pad, pad + 9f)
            dots("${fr.streakDays}", w / 2f, h * 0.56f, min(h * 0.38f, 44f), p.accent, w - 2 * pad)
            label("Consecutive active days", w / 2f, h - pad, 11f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitRecovery(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        if (short) {
            compactMetric("${fr.recoveryScore}", "RECOVERY", fr.recoveryLabel)
        } else {
            val r = (min(w, h) / 2f - 24f).coerceAtLeast(22f)
            tag("RECOVERY", pad, pad + 9f)
            arcRing(w / 2f, h / 2f + 4f, r, 4.5f, (fr.recoveryScore / 100f).coerceIn(0f, 1f), p.accent)
            dots("${fr.recoveryScore}", w / 2f, h / 2f + 10f, r * 0.68f, p.fg, r * 1.3f)
            label(fr.recoveryLabel, w / 2f, h - 10f, 10.5f, p.dim, align = Paint.Align.CENTER)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitSummary(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val f = snap.fitness
        val short = h < 115f
        val pad = if (short) 10f else 16f
        if (short) {
            compactMetric("${fr.moveKcal}", "FITNESS SUMMARY", "${f.todaySteps} steps · ${fr.exerciseMin}m · ${fr.waterMl}ml")
        } else {
            tag("FITNESS SUMMARY", pad, pad + 9f)
            val r = min(h * 0.30f, 34f)
            val cx = pad + r + 4f
            val cy = h / 2f + 6f
            arcRing(cx, cy, r, 4f, (fr.moveKcal.toFloat() / fr.moveGoalKcal.coerceAtLeast(1)).coerceIn(0f, 1f), p.accent)
            arcRing(cx, cy, r * 0.68f, 3.5f, f.progress, p.fg)
            val tx = cx + r + 14f
            val tw = (w - tx - pad).coerceAtLeast(40f)
            label("Move ${fr.moveKcal}/${fr.moveGoalKcal} kcal", tx, cy - 12f, 12.5f, p.accent, medium, maxW = tw)
            label("${f.todaySteps} steps · ${fr.exerciseMin} min", tx, cy + 8f, 12f, p.fg, maxW = tw)
            label("Water ${fr.waterMl} ml · Sleep ${String.format(Locale.US, "%.1f", fr.sleepHours)}h", tx, cy + 26f, 11f, p.dim, maxW = tw)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitWorkoutCalendar(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val days = (0..6).map { i -> fr.activeDaysThisWeek.getOrElse(i) { false } }
        val activeCount = days.count { it }
        val short = h < 115f
        val pad = if (short) 10f else 16f
        if (short && w < 230f) {
            compactMetric("${activeCount}d", "WORKOUT WEEK", "Active days this week")
        } else {
            tag("WORKOUT CALENDAR · $activeCount/7 DAYS", pad, pad + 9f)
            // The repository supplies the last seven days ending today, even in the middle of a week.
            val today = Instant.ofEpochMilli(snap.nowWallMs).atZone(ZoneId.systemDefault()).dayOfWeek
            val labels = (6L downTo 0L).map { today.minus(it).getDisplayName(TextStyle.NARROW, Locale.getDefault()) }
            val slotW = (w - 2f * pad) / 7f
            val r = min(slotW * 0.28f, if (short) 10f else 14f)
            val cy = if (short) h * 0.62f else h * 0.56f
            days.forEachIndexed { idx, active ->
                val cx = pad + idx * slotW + slotW / 2f
                arcRing(cx, cy, r, if (short) 2.5f else 3.2f, if (active) 1f else 0.15f, if (active) p.accent else p.dim)
                if (!short) {
                    label(labels[idx], cx, h - pad - 2f, 10f, if (active) p.fg else p.dim, medium, align = Paint.Align.CENTER)
                }
            }
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun fitPersonalRecords(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val prVal = if (fr.topPrWeightKg > 0f) "${fr.topPrWeightKg.roundToInt()}" else "—"
        if (short) {
            compactMetric("${prVal}kg", "PERSONAL RECORD", fr.topPrLabel)
        } else {
            tag("PERSONAL RECORD", pad, pad + 9f)
            dots(prVal, w / 2f, h * 0.52f, min(h * 0.34f, 38f), p.accent, w - 2 * pad)
            label("${fr.topPrLabel} · EST 1RM KG", w / 2f, h - pad - 2f, 10.5f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun fitBreathingTimer(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val short = h < 115f
        val pad = if (short) 10f else 16f
        if (short) {
            compactMetric("4-4", "BOX BREATHING", "Inhale · Hold · Exhale · Rest")
        } else {
            val r = (min(w, h) / 2f - 24f).coerceAtLeast(22f)
            tag("BREATH CADENCE", pad, pad + 9f)
            arcRing(w / 2f, h / 2f + 4f, r, 4f, 0.75f, p.accent)
            dots("4-4", w / 2f, h / 2f + 10f, r * 0.62f, p.fg, r * 1.3f)
            label("2m Island Guided", w / 2f, h - 10f, 10.5f, p.dim, align = Paint.Align.CENTER)
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun fitTrainingLoad(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val ratioTxt = String.format(Locale.US, "%.2f", fr.acuteLoadRatio)
        if (short) {
            compactMetric(ratioTxt, "TRAINING LOAD", "${fr.workoutsLast7d} sessions / 7d")
        } else {
            tag("TRAINING LOAD", pad, pad + 9f)
            dots(ratioTxt, w / 2f, h * 0.52f, min(h * 0.32f, 34f), p.fg, w - 2 * pad)
            label("${fr.workoutsLast7d} sessions · Acute ratio", w / 2f, h * 0.71f, 10.5f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
            ledStrip(pad, h - pad - 10f, w - 2 * pad, 6f, 10, (fr.acuteLoadRatio / 1.8f).coerceIn(0f, 1f), p.accent)
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun fitGoals(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val fr = snap.fitnessRich
        val f = snap.fitness
        val short = h < 115f
        val pad = if (short) 10f else 16f
        if (short) {
            compactMetric("${(f.progress * 100).roundToInt()}%", "DAILY GOALS", "${f.todaySteps}/${f.goal} steps · ${fr.moveKcal} kcal")
        } else {
            tag("DAILY GOALS", pad, pad + 9f)
            val mProg = if (fr.moveGoalKcal > 0) (fr.moveKcal.toFloat() / fr.moveGoalKcal).coerceIn(0f, 1f) else 0f
            val eProg = if (fr.exerciseGoalMin > 0) (fr.exerciseMin.toFloat() / fr.exerciseGoalMin).coerceIn(0f, 1f) else 0f
            val bw = w - 2f * pad
            label("STEPS · ${f.todaySteps}/${f.goal}", pad, h * 0.34f, 10.5f, p.fg, medium, maxW = bw)
            ledStrip(pad, h * 0.39f, bw, 5f, 14, f.progress, p.fg)
            label("MOVE · ${fr.moveKcal}/${fr.moveGoalKcal} KCAL", pad, h * 0.56f, 10.5f, p.accent, medium, maxW = bw)
            ledStrip(pad, h * 0.61f, bw, 5f, 14, mProg, p.accent)
            label("EXERCISE · ${fr.exerciseMin}/${fr.exerciseGoalMin} MIN", pad, h * 0.78f, 10.5f, p.dim, medium, maxW = bw)
            ledStrip(pad, h * 0.83f, bw, 5f, 14, eProg, p.fg)
        }
        hit("open", 0f, 0f, w, h)
    }

    private fun fitSteps(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        if (fitnessUnavailable(s, snap, "STEPS")) return
        val f = snap.fitness
        val short = h < 115f
        val pad = if (short) 10f else 16f
        if (short) {
            val width = min(w * 0.40f, 90f)
            val x = pad + width + 10f
            val space = w - x - pad
            val cy = h / 2f
            val details = if (w < 230f) "%.1f km" else "%.1f km · ${f.caloriesKcal} kcal"
            tag("STEPS", pad, cy - 9f, width)
            dots("${f.todaySteps}", pad, cy + 16f, if (w < 230f) 22f else 30f, p.fg, width, align = Paint.Align.LEFT)
            ledStrip(x, cy - 14f, space, 8f, if (w < 230f) 6 else 12, f.progress, p.accent, gapDp = 2.5f)
            label(details.format(f.distanceKm), x, cy + 14f, if (w < 230f) 11f else 12.5f, p.dim, maxW = space)
        } else {
            tag("STEPS", pad, pad + 9f)
            dots("${f.todaySteps}", w / 2f, h * 0.56f, min(h * 0.34f, 42f), p.fg, w - 2 * pad)
            label("%.1f km · ${f.caloriesKcal} kcal".format(f.distanceKm), w / 2f, h * 0.75f, 11.5f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
            ledStrip(pad, h - pad - 10f, w - 2 * pad, 6f, 12, f.progress, p.accent)
        }
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun fitWeekly(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        if (fitnessUnavailable(s, snap, "WEEKLY ACTIVITY")) return
        val f = snap.fitness
        val short = h < 115f
        val pad = if (short) 10f else 16f
        val avg = if (f.week.isNotEmpty()) f.week.map { it.steps }.average().roundToInt() else 0
        tag("7-DAY STEPS · AVG $avg", pad, pad + 9f)
        val vals = f.week.map { it.steps.toFloat() }
        val gt = if (short) 28f else pad + 26f
        val gb = if (short) h - 22f else h - pad - 16f
        if (gb > gt + 4f) sparkline(pad, gt, w - pad, gb, vals, p.accent, barMode = style.variantIndex != 2)
        val maxSteps = f.week.maxOfOrNull { it.steps } ?: 0
        val ly = if (short) h - 7f else h - pad + 2f
        label("TODAY ${f.todaySteps}", pad, ly, if (short) 9f else 10f, p.fg, medium, maxW = 120f)
        label("PEAK $maxSteps", w - pad, ly, if (short) 9f else 10f, p.dim, medium, maxW = 120f, align = Paint.Align.RIGHT)
        hit("action:fitness", 0f, 0f, w, h)
    }

    private fun islandDashboard(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val st = snap.islandState
        val short = h < 115f
        val pad = if (short) 11f else 16f
        val primary = st.primary
        val heading = "DYNAMIC ISLAND · ${st.mode.name}"
        val dot = if (st.mode == IslandMode.IDLE) p.dim else p.accent
        if (short) {
            val size = if (w >= 240f) min(h - pad * 2, 62f) else 0f
            if (size > 0f) {
                val music = primary?.type == ActivityType.MEDIA
                val icon = if (music) Glyph.HEADPHONES else primary?.glyph ?: Glyph.APP
                val cover = if (music && primary?.id == snap.musicSessionId) snap.music?.art else null
                art(cover, pad, (h - size) / 2f, size, icon)
            }
            val x = if (size > 0f) pad + size + 12f else pad
            val space = w - x - pad
            val extra = st.stack.size - 1
            val cy = h / 2f
            val gap = min(20f, h * 0.25f)
            val title = primary?.title?.ifBlank { primary.appName } ?: "Island resting around camera"
            val subtitle = if (primary != null) {
                listOf(primary.appName, primary.subtitle).filter { it.isNotBlank() && it != title }.joinToString(" · ")
            } else "Tap to open live preview"
            val top = if (subtitle.isBlank()) cy - 6f else cy - gap + 3f
            if (extra > 0) statusBadge("+$extra", w - pad - 32f, top - 12f)
            tag(heading, x, top, if (extra > 0) space - 38f else space, dot)
            label(title, x, if (subtitle.isBlank()) cy + 14f else cy + 5f, if (size > 0f) 16f else 13.5f, p.fg, medium, maxW = space)
            label(subtitle, x, cy + gap + 4f, if (size > 0f) 12f else 10.5f, p.dim, maxW = space)
            hit("action:preview", 0f, 0f, w, h)
            return
        }
        tag(heading, pad, pad + 9f, w - 2 * pad, dotColor = dot)
        if (primary == null) {
            label("Island resting around camera", pad, h * 0.56f, 14f, p.fg, medium, maxW = w - 2 * pad)
            label("Tap to open live preview", pad, h - pad, 11.5f, p.dim, maxW = w - 2 * pad)
        } else {
            label(primary.title.ifBlank { primary.appName }, pad, h * 0.52f, 16f, p.fg, medium, maxW = w - 2 * pad)
            label(listOf(primary.appName, primary.subtitle).filter { it.isNotBlank() }.joinToString(" · "), pad, h * 0.70f, 12f, p.dim, maxW = w - 2 * pad)
            if (st.stack.size > 1) {
                statusBadge("+${st.stack.size - 1} QUEUED", pad, h - pad - 18f)
            }
        }
        hit("action:preview", 0f, 0f, w, h)
    }

    private fun islandControls(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val narrow = w < 230f
        val pad = if (h < 115f) 10f else 16f
        tag("ISLAND CONTROLS", pad, pad + 9f)
        val bw = (w - 2 * pad - 12f) / 3f
        val top = pad + 22f
        val bot = (h - pad).coerceAtLeast(top + 28f)
        pillButton("media:play", if (snap.music?.playing == true) (if (narrow) "II" else "Pause") else "Play", pad, top, pad + bw, bot)
        pillButton("start:5", "+5m", pad + bw + 6f, top, pad + bw * 2 + 6f, bot)
        pillButton("action:preview", if (narrow) "View" else "Preview", pad + bw * 2 + 12f, top, w - pad, bot, filled = true)
    }

    private fun islandLive(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val st = snap.islandState
        val primary = st.primary
        val short = h < 115f
        val pad = if (short) 11f else 16f
        val sub = primary?.title?.ifBlank { primary.appName } ?: st.mode.name.lowercase()
        if (short) {
            compactMetric("${st.stack.size}", "LIVE QUEUE", sub)
        } else {
            tag("LIVE QUEUE", pad, pad + 9f)
            dots("${st.stack.size}", w / 2f, h * 0.58f, min(h * 0.40f, 52f), p.fg, w - 2 * pad)
            label(sub, w / 2f, h - pad, 12f, p.dim, maxW = w - 2 * pad, align = Paint.Align.CENTER)
        }
        hit("action:preview", 0f, 0f, w, h)
    }

    private fun islandPresets(s: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(s) {
        val pad = if (h < 120f) 12f else 16f
        val set = snap.islandSettings
        tag("ISLAND PRESETS", pad, pad + 9f)
        val narrow = w < 230f
        val waveLbl = if (narrow || h < 120f) "Wave" else "Wave: ${set.waveformStyle.name}"
        val outLbl = if (narrow || h < 120f) "Outline" else if (set.outline) "Outline: ON" else "Outline: OFF"
        val motLbl = if (narrow || h < 120f) "Motion" else if (set.reducedMotion) "Motion: LOW" else "Motion: FULL"
        val appLbl = if (narrow || h < 120f) "Studio" else "Customize"
        if (h < 120f) {
            val top = pad + 20f
            val bot = (h - pad).coerceAtLeast(top + 26f)
            if (narrow) {
                val bw = (w - 2 * pad - 6f) / 2f
                pillButton("island:waveform", waveLbl, pad, top, pad + bw, bot, filled = set.waveformStyle.name == "DOTS")
                pillButton("island:outline", outLbl, pad + bw + 6f, top, w - pad, bot, filled = set.outline)
            } else {
                val gap = 6f
                val bw = (w - 2 * pad - gap * 3f) / 4f
                pillButton("island:waveform", waveLbl, pad, top, pad + bw, bot, filled = set.waveformStyle.name == "DOTS")
                pillButton("island:outline", outLbl, pad + bw + gap, top, pad + bw * 2 + gap, bot, filled = set.outline)
                pillButton("island:motion", motLbl, pad + (bw + gap) * 2, top, pad + bw * 3 + gap * 2, bot, filled = set.reducedMotion)
                pillButton("action:appearance", appLbl, pad + (bw + gap) * 3, top, w - pad, bot)
            }
            return@with
        }
        val bw = (w - 2 * pad - 8f) / 2f
        val rowH = ((h - pad * 2 - 26f) / 2f).coerceAtLeast(24f)
        val t0 = pad + 24f
        val t1 = t0 + rowH + 6f
        pillButton("island:waveform", waveLbl, pad, t0, pad + bw, t0 + rowH, filled = set.waveformStyle.name == "DOTS")
        pillButton("island:outline", outLbl, pad + bw + 8f, t0, w - pad, t0 + rowH, filled = set.outline)
        pillButton("island:motion", motLbl, pad, t1, pad + bw, t1 + rowH, filled = set.reducedMotion)
        pillButton("action:appearance", appLbl, pad + bw + 8f, t1, w - pad, t1 + rowH)
    }

    private data class SmartItem(
        val source: SmartSource,
        val title: String,
        val detail: String,
        val icon: Glyph,
        val action: String,
        val progress: Float? = null,
    )

    /** Only resolve enabled sources, in the order selected in Widget Studio. */
    private fun WidgetSnapshot.itemFor(source: SmartSource): SmartItem? = when (source) {
        SmartSource.MUSIC -> music?.let {
            SmartItem(source, it.title.ifBlank { it.app }, it.artist.ifBlank { it.app }, Glyph.HEADPHONES, "action:music", it.progress)
        }
        SmartSource.CHARGING -> battery.takeIf { it.charging || it.level <= 20 }?.let {
            val state = when {
                !it.charging -> "Low battery"
                it.level >= 100 -> "Fully charged"
                else -> it.pluggedLabel.ifBlank { "Charging" }
            }
            SmartItem(source, "${it.level}%", state, if (it.charging) Glyph.BOLT else Glyph.BATTERY, "action:battery", it.level / 100f)
        }
        SmartSource.TIMER -> timer?.let { timer ->
            timer.remainingMs?.let { ms ->
                val progress = if (timer.totalMs > 0) ms.toFloat() / timer.totalMs else null
                SmartItem(source, formatDuration(ms.coerceAtLeast(0), roundUp = true), timer.label.ifBlank { "Timer" },
                    Glyph.TIMER, "action:timer", progress)
            }
        }
        SmartSource.BLUETOOTH -> bluetooth.takeIf { it.connected }?.let { bt ->
            val levels = bt.parts?.let { parts ->
                listOfNotNull(parts.left?.let { "L $it%" }, parts.case?.let { "Case $it%" }, parts.right?.let { "R $it%" })
            }.orEmpty().joinToString("  ")
            val detail = levels.ifBlank { bt.overallBattery?.let { "$it% battery" } ?: "Connected" }
            SmartItem(source, bt.name, detail, Glyph.BLUETOOTH, "action:bt_settings")
        }
        SmartSource.CALENDAR -> calendarEvents.firstOrNull { calendarPermitted && it.endMs >= nowWallMs }?.let {
            val time = when {
                it.allDay -> "All day"
                it.beginMs <= nowWallMs -> "In progress"
                else -> SimpleDateFormat(if (is24Hour) "EEE HH:mm" else "EEE h:mm a", Locale.getDefault()).format(Date(it.beginMs))
            }
            SmartItem(source, it.title.ifBlank { "Calendar" }, time, Glyph.CALENDAR, "action:calendar")
        }
        SmartSource.WEATHER -> (weather as? WeatherProvider.Status.Ready)?.let {
            val now = it.current(nothingWeather, nowElapsedMs)
            SmartItem(source, "${dailyConfig.tempUnit.degrees(now.tempC)}° · ${it.snapshot.city}", now.condition,
                Glyph.THERMOMETER, "action:refresh_weather")
        }
        SmartSource.ISLAND -> islandState.primary?.takeUnless {
            // Do not surface a disabled source again through the island's mirrored activity.
            val mirrored = when (it.type) {
                ActivityType.MEDIA -> SmartSource.MUSIC
                ActivityType.TIMER, ActivityType.STOPWATCH, ActivityType.TIMER_DONE -> SmartSource.TIMER
                ActivityType.CHARGING, ActivityType.BATTERY -> SmartSource.CHARGING
                ActivityType.BLUETOOTH -> SmartSource.BLUETOOTH
                else -> null
            }
            mirrored != null && mirrored !in smartConfig.enabledSources
        }?.let {
            SmartItem(source, it.title.ifBlank { it.appName }, it.subtitle.ifBlank { it.appName },
                it.glyph ?: Glyph.APP, "action:preview", it.progress)
        }
    }

    /** The clock and the next eligible source occupy a separate area from the primary action. */
    private fun smartContext(
        s: WidgetPrimitives.CanvasScope,
        snap: WidgetSnapshot,
        drawTime: Boolean,
    ): RectF? = with(s) {
        val items = snap.smartConfig.orderedEnabled().asSequence().mapNotNull { snap.itemFor(it) }
            .distinctBy { it.title to it.detail }.take(2).toList()
        val now = Date(snap.nowWallMs)
        val time = SimpleDateFormat(if (snap.is24Hour) "HH:mm" else "h:mm", Locale.getDefault()).format(now)
        val date = SimpleDateFormat(if (snap.is24Hour) "EEE d MMM" else "EEE d · a", Locale.getDefault()).format(now)
        val first = items.firstOrNull()
        if (first == null) {
            val size = min(h * 0.42f, w * 0.24f).coerceAtMost(56f)
            val battery = snap.battery.takeIf { SmartSource.CHARGING in snap.smartConfig.enabledSources }
            val bottom = battery != null && h >= 110f
            val baseline = h / 2f + size * 0.2f - if (bottom) 10f else 0f
            dots(time, w / 2f, baseline, size, p.fg, w - 20f)
            val summary = if (battery == null) date else "$date · ${battery.level}%"
            label(summary.uppercase(), w / 2f, baseline + 16f, 11f, p.accent, medium, align = Paint.Align.CENTER)
            if (bottom) dotRow(18f, w - 18f, h - 16f, snap.battery.level / 100f, p.fg)
            hit("action:smart_config", 0f, 0f, w, h)
            return null
        }
        val second = items.getOrNull(1)
        val short = h < 122f
        val wide = w >= 260f
        val variant = style.variantIndex
        val sideBySide = wide && (short || variant != 2)
        val pad = if (short || !wide) 10f else 14f
        val panel = RectF(pad, pad, w - pad, h - pad)
        val body = RectF(panel)
        if (sideBySide) {
            val width = min(if (short) 72f else 124f, w * if (short) 0.22f else 0.36f)
            if (variant == 3) {
                panel.left = panel.right - width
                body.right = panel.left - pad
            } else {
                panel.right = panel.left + width
                body.left = panel.right + pad
            }
        } else {
            panel.bottom = pad + when {
                short -> 15f
                wide -> min(68f, h * 0.30f)
                else -> min(34f, h * 0.2f)
            }
            body.top = panel.bottom + if (short) 3f else 6f
        }
        smartPanel(panel, time, date, now, second, sideBySide)
        return smartPrimary(body, first, snap, short, drawTime)
    }

    private fun WidgetPrimitives.CanvasScope.smartPanel(
        box: RectF,
        time: String,
        date: String,
        now: Date,
        second: SmartItem?,
        vertical: Boolean,
    ) {
        val cx = box.centerX()
        val cy = box.centerY()
        val variant = style.variantIndex
        if (variant == 2 && second != null) {
            val inset = if (box.height() < 24f) 0f else 8f
            if (inset > 0f) {
                fill.color = p.chip
                c.drawRoundRect(d(box.left), d(box.top), d(box.right), d(box.bottom), d(13f), d(13f), fill)
            }
            if (vertical) {
                glyph(second.icon, cx, cy - 10f, 16f, p.accent)
                label(second.title, cx, cy + 14f, 13f, p.fg, medium, box.width() - 6f, Paint.Align.CENTER)
            } else {
                val x = box.left + inset
                glyph(second.icon, x + 7f, cy, 13f, p.accent)
                val summary = if (box.width() > 215f) "${second.title} · ${second.detail}" else second.title
                label(summary, x + 21f, cy + 4f, 12f, p.fg, medium, box.right - x - inset - 21f)
            }
            hit(second.action, box.left, box.top, box.right, box.bottom)
            return
        }
        if (vertical) {
            val big = box.height() > 90f
            val y = if (big && second != null) cy - 17f else cy
            if (variant == 1) {
                val cal = Calendar.getInstance().apply { this.time = now }
                analogDial(cx, y, min(box.width() * 0.4f, box.height() * 0.36f),
                    cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), null, 3)
            } else {
                val size = min(box.width() * 0.31f, 38f)
                dots(time, cx, y + size * 0.34f - 9f, size, if (variant == 3) p.accent else p.fg,
                    box.width(), face = if (variant == 3) mono else displayFace)
                label(date.uppercase(), cx, y + size * 0.34f + 10f, if (big) 11f else 9f, p.dim, medium, box.width(), Paint.Align.CENTER)
            }
            if (big && second != null) {
                val top = box.bottom - 30f
                fill.color = p.chip
                c.drawRoundRect(d(box.left), d(top), d(box.right), d(box.bottom), d(15f), d(15f), fill)
                glyph(second.icon, box.left + 15f, top + 15f, 14f, p.accent)
                label(second.title, box.left + 29f, top + 19f, 12f, p.fg, medium, box.width() - 36f)
                hit(second.action, box.left, top, box.right, box.bottom)
            }
        } else {
            val small = box.height() < 26f
            val size = if (small) 14f else 21f
            val dateFirst = variant == 3
            val left = if (dateFirst) date.uppercase() else time
            val right = if (dateFirst) time else date.uppercase()
            val leftWidth = box.width() * if (dateFirst) 0.56f else 0.45f
            dots(left, box.left, cy + size * 0.34f, size, if (variant == 1) p.accent else p.fg, leftWidth,
                Paint.Align.LEFT, if (variant == 1 || dateFirst) mono else displayFace)
            label(right, box.right, cy + 4f, 10.5f, p.dim, medium, box.width() - leftWidth - 4f, Paint.Align.RIGHT)
        }
    }

    /** Reserve separate hit areas for the summary, the prioritized item, and transport buttons. */
    private fun WidgetPrimitives.CanvasScope.smartPrimary(
        bounds: RectF,
        item: SmartItem,
        snap: WidgetSnapshot,
        short: Boolean,
        drawTime: Boolean,
    ): RectF? {
        val content = RectF(bounds)
        val music = snap.music?.takeIf { item.source == SmartSource.MUSIC }
        val isTimer = item.source == SmartSource.TIMER
        val timer = snap.timer?.takeIf { isTimer && it.ours }
        if (music != null || timer != null) {
            val inline = short || bounds.height() < 90f
            val skip = music != null && bounds.width() >= if (inline) 210f else 122f
            val radius = min(if (inline) 18f else 20f, bounds.height() / 2f - 3f)
            val gap = if (inline) 38f else 42f
            val side = if (skip) gap else 0f
            val cy = if (inline) bounds.centerY() else bounds.bottom - radius
            val cx = if (inline) bounds.right - radius - side else bounds.centerX()
            if (inline) content.right = cx - side - radius - 8f
            else content.bottom = cy - radius - 8f
            val icon = when {
                music?.playbackKnown == false -> Glyph.PLAY_PAUSE
                music?.playing == true || timer?.running == true -> Glyph.PAUSE
                else -> Glyph.PLAY
            }
            val action = when {
                timer == null -> "media:play"
                timer.running -> "timer:pause"
                else -> "timer:resume"
            }
            if (skip) {
                circleButton("media:prev", Glyph.PREV, cx - gap, cy, radius - 4f, false)
                circleButton("media:next", Glyph.NEXT, cx + gap, cy, radius - 4f, false)
            }
            circleButton(action, icon, cx, cy, radius, true, accentFill = true)
        }
        if (content.width() < 16f) return null
        hit(item.action, content.left, content.top, content.right, content.bottom)
        if (item.progress != null && content.height() >= 47f) {
            dotRow(content.left + 2f, content.right - 2f, content.bottom - 4f, item.progress, p.accent, 1.6f)
            content.bottom -= 12f
        }
        val large = content.width() >= 165f && content.height() >= 55f
        if (large && content.height() >= 128f) {
            val size = min(88f, content.height() - 56f)
            art(music?.art, content.centerX() - size / 2f, content.top, size, item.icon, 16f)
            content.top += size + 8f
        } else if (large && (music?.art != null || content.width() >= 220f || style.variantIndex == 1)) {
            val size = min(content.height() - 2f, content.width() * 0.24f)
            art(music?.art, content.left, content.centerY() - size / 2f, size, item.icon, 12f)
            content.left += size + 10f
        }
        val x = content.left
        val space = content.width()
        val showDetail = content.height() >= 33f && item.detail.isNotBlank() && item.detail != item.title
        val y = content.centerY() - if (showDetail) 9f else 0f
        val slot = if (isTimer) {
            val slotH = min(if (large) 42f else 29f, space / if (item.title.length > 5) 3.2f else 2f)
            val rect = RectF(x, y - slotH / 2f, content.right, y + slotH / 2f)
            if (drawTime) dots(item.title, rect.centerX(), y + slotH * 0.22f, slotH * 0.62f, p.fg, space)
            rect
        } else {
            val font = when {
                large && space > 155f -> 17f
                large -> 14f
                short -> 13f
                else -> 15f
            }
            label(item.title, x, y + font * 0.35f, font, p.fg, medium, space)
            null
        }
        if (showDetail) {
            val line = if (large) 22f else 17f
            label(item.detail, x, y + line + 4f, if (large) 12.5f else 11f, p.dim, maxW = space)
        }
        return slot
    }
}

package dev.island.widgets

import android.graphics.Paint
import dev.island.integrations.FitnessProvider
import dev.island.integrations.WeatherProvider
import dev.island.model.AqiEvaluator
import dev.island.model.AqiReading
import dev.island.model.DailyClockFormat
import dev.island.model.DailyDotDensity
import dev.island.model.NothingDailyConfig
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Flagship Nothing OS all-in-one daily widget renderer ("Nothing Daily"):
 * Clock, Date & Day, Weather, Air Quality Index (AQI), and Daily Steps.
 * Adapts cleanly across 4x2 (Compact), 4x3 (Balanced Default), and 4x4 (Expanded)
 * and all 5 theme variants with 5 independent touch targets.
 */
internal object RenderersNothingDaily {

    private data class DailyWeatherUi(
        val tempText: String,
        val conditionText: String,
        val rangeText: String,
        val cityText: String?,
        val code: Int,
        val isDay: Boolean,
        val offlineOrUnavailable: Boolean,
        val stale: Boolean,
    )

    private data class DailyAqiUi(
        val reading: AqiReading?,
        val standardLabel: String,
        val stateLabel: String,
        val stale: Boolean,
    )

    fun draw(scope: WidgetPrimitives.CanvasScope, snap: WidgetSnapshot) = with(scope) {
        val daily = snap.dailyConfig.normalized()
        val now = Date(snap.nowWallMs)
        val cal = Calendar.getInstance().apply { time = now }
        val use24h = when (daily.clockFormat) {
            DailyClockFormat.H24 -> true
            DailyClockFormat.H12 -> false
            DailyClockFormat.AUTO -> snap.is24Hour
        }
        val timeFmt = if (use24h) "HH:mm" else "h:mm"
        val timeStr = SimpleDateFormat(timeFmt, Locale.getDefault()).format(now)
        val ampm = if (use24h) null else if (cal.get(Calendar.HOUR_OF_DAY) < 12) "AM" else "PM"
        val dateStr = SimpleDateFormat(daily.dateFormat.pattern, Locale.getDefault()).format(now).uppercase(Locale.getDefault())

        val wUi = resolveWeatherUi(snap, daily, cal)
        val aqiUi = resolveAqiUi(snap, daily)
        val stepsAvail = snap.fitness.availability
        val stepsPermitted = stepsAvail == FitnessProvider.Availability.READY
        val stepsCount = if (stepsPermitted) snap.fitness.todaySteps.coerceAtLeast(0) else 0
        val stepGoal = snap.fitness.goal.coerceAtLeast(1)

        when {
            w < 230f && h < 115f -> drawMini2x1(daily, snap.nowWallMs, timeStr, ampm, wUi, aqiUi, stepsPermitted, stepsCount, stepGoal)
            w < 230f -> drawSquare2x2(daily, timeStr, ampm, dateStr, wUi, aqiUi, stepsPermitted, stepsCount, stepGoal)
            h < 115f -> drawStrip4x1(daily, timeStr, ampm, dateStr, wUi, aqiUi, stepsPermitted, stepsCount, stepGoal)
            h < 205f -> drawCompact4x2(daily, timeStr, ampm, dateStr, wUi, aqiUi, stepsPermitted, stepsCount, stepGoal)
            h >= 295f -> drawExpanded4x4(daily, timeStr, ampm, dateStr, wUi, aqiUi, stepsPermitted, stepsCount, stepGoal)
            else -> drawBalanced4x3(daily, timeStr, ampm, dateStr, wUi, aqiUi, stepsPermitted, stepsCount, stepGoal)
        }
    }

    private fun resolveWeatherUi(snap: WidgetSnapshot, daily: NothingDailyConfig, cal: Calendar): DailyWeatherUi {
        val fallbackDay = cal.get(Calendar.HOUR_OF_DAY) in 6..18
        if (snap.weatherLoading) {
            return DailyWeatherUi("--°", "Syncing", "Loading weather", null, 3, fallbackDay, offlineOrUnavailable = true, stale = false)
        }
        return when (val st = snap.weather) {
            is WeatherProvider.Status.Ready -> {
                val w = st.current(snap.nothingWeather, snap.nowElapsedMs)
                val temp = daily.tempUnit.degrees(w.tempC)
                val hi = daily.tempUnit.degrees(w.highC)
                val lo = daily.tempUnit.degrees(w.lowC)
                val cityShort = st.snapshot.city.substringBefore(',').trim().takeIf { it.isNotBlank() && daily.showCityName }
                val range = if (w.stale) "CACHED · H:${hi}° L:${lo}°" else "H: ${hi}° · L: ${lo}°"
                DailyWeatherUi(
                    tempText = "$temp${daily.tempUnit.symbol}",
                    conditionText = w.condition,
                    rangeText = range,
                    cityText = cityShort,
                    code = w.iconCode,
                    isDay = w.isDay,
                    offlineOrUnavailable = false,
                    stale = w.stale,
                )
            }
            WeatherProvider.Status.PermissionDenied -> DailyWeatherUi(
                tempText = "--°",
                conditionText = "Location off",
                rangeText = "Allow GPS or pick city",
                cityText = null,
                code = -1,
                isDay = fallbackDay,
                offlineOrUnavailable = true,
                stale = false,
            )
            WeatherProvider.Status.Offline -> DailyWeatherUi(
                tempText = "--°",
                conditionText = "Offline",
                rangeText = "Weather unavailable",
                cityText = null,
                code = -1,
                isDay = fallbackDay,
                offlineOrUnavailable = true,
                stale = false,
            )
            WeatherProvider.Status.NeedsLocation -> DailyWeatherUi(
                tempText = "--°",
                conditionText = "No location",
                rangeText = "Tap to select city",
                cityText = null,
                code = -1,
                isDay = fallbackDay,
                offlineOrUnavailable = true,
                stale = false,
            )
        }
    }

    private fun resolveAqiUi(snap: WidgetSnapshot, daily: NothingDailyConfig): DailyAqiUi {
        val stdLabel = daily.aqiStandard.label
        if (snap.weatherLoading) {
            return DailyAqiUi(null, stdLabel, "Syncing", false)
        }
        return when (val st = snap.weather) {
            is WeatherProvider.Status.Ready -> {
                val w = st.snapshot
                val reading = if (w.aqiFetchedAtWallMs > 0L || w.usAqi != null || w.pm25 != null) {
                    AqiEvaluator.evaluate(daily.aqiStandard, w.usAqi, w.pm25, w.pm10, w.no2, w.o3)
                } else null
                DailyAqiUi(
                    reading = reading,
                    standardLabel = stdLabel,
                    stateLabel = reading?.category ?: "Unavailable",
                    stale = st.stale,
                )
            }
            WeatherProvider.Status.PermissionDenied -> DailyAqiUi(null, stdLabel, "Location off", false)
            WeatherProvider.Status.Offline -> DailyAqiUi(null, stdLabel, "Offline", false)
            WeatherProvider.Status.NeedsLocation -> DailyAqiUi(null, stdLabel, "No location", false)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 2x1 MINI COMPACT LAYOUT
    // ---------------------------------------------------------------------------------------------
    private fun WidgetPrimitives.CanvasScope.drawMini2x1(
        daily: NothingDailyConfig,
        nowWallMs: Long,
        timeStr: String,
        ampm: String?,
        wUi: DailyWeatherUi,
        aqiUi: DailyAqiUi,
        stepsPermitted: Boolean,
        steps: Int,
        goal: Int,
    ) {
        val pad = 9f
        val splitX = w * 0.50f
        val midY = h * 0.55f

        drawHairlineDivider(pad, midY, w - pad, midY)
        drawHairlineDivider(splitX, midY + 4f, splitX, h - 7f)

        val shortDay = SimpleDateFormat("EEE d", Locale.getDefault()).format(Date(nowWallMs)).uppercase(Locale.getDefault())
        drawClockAndDate(
            left = pad,
            right = splitX - 5f,
            top = 7f,
            bottom = midY - 3f,
            timeStr = timeStr,
            ampm = ampm,
            dateStr = shortDay,
            clockSp = 17.5f,
            dateSp = 7.5f,
            gapDp = 2.5f,
            compactInlineAmPm = false,
        )

        // Top-right mini weather
        val rW = w - pad
        val availW = (rW - splitX - 5f).coerceAtLeast(30f)
        val tFace = if (wUi.tempText.startsWith("--")) mono else displayFace
        dots(wUi.tempText, rW, 24f, 15f, p.fg, availW - 15f, align = Paint.Align.RIGHT, face = tFace)
        val tw = measureTextDp(wUi.tempText, tFace, 15f)
        drawMonochromeWeatherGlyph(wUi.code, wUi.isDay, (rW - tw - 10f).coerceAtLeast(splitX + 10f), 19f, 12.5f, wUi.offlineOrUnavailable)
        val cityOrCond = wUi.cityText ?: wUi.conditionText
        label(cityOrCond, rW, midY - 5f, 7.8f, p.dim, bodyFace, maxW = availW, align = Paint.Align.RIGHT)

        // Bottom-left AQI
        val r = aqiUi.reading
        val isWarn = r?.isWarning == true
        val aqiColor = if (isWarn) p.accent else p.fg
        fill.color = if (isWarn) p.accent else p.dim
        c.drawCircle(d(pad + 2.5f), d(midY + 11f), d(2f), fill)
        val aqiText = r?.let { "${it.value} ${it.category}" } ?: aqiUi.stateLabel
        label(aqiText, pad + 7f, midY + 14f, 8.2f, aqiColor, medium, maxW = splitX - pad - 11f)
        drawSegmentedDotBar(pad, splitX - 6f, h - 8.5f, r?.gaugeFraction ?: 0f, 7, aqiColor, dotR = 1.65f)

        // Bottom-right Steps
        val sx = splitX + 6f
        val fmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val frac = if (stepsPermitted) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f
        val hitGoal = stepsPermitted && steps >= goal
        fill.color = if (hitGoal) p.accent else p.dim
        c.drawCircle(d(sx + 2.5f), d(midY + 11f), d(2f), fill)
        val stLabel = if (stepsPermitted) fmt.format(steps) else "--"
        label(stLabel, sx + 7f, midY + 14f, 8.2f, if (hitGoal) p.accent else p.fg, medium, maxW = w - pad - sx - 7f)
        drawSegmentedDotBar(sx, w - pad, h - 8.5f, frac, 7, p.fg, tipAccent = hitGoal, dotR = 1.65f)

        registerHits(splitX, midY, clockSplitY = midY * 0.66f)
    }

    // ---------------------------------------------------------------------------------------------
    // 2x2 SQUARE LAYOUT
    // ---------------------------------------------------------------------------------------------
    private fun WidgetPrimitives.CanvasScope.drawSquare2x2(
        daily: NothingDailyConfig,
        timeStr: String,
        ampm: String?,
        dateStr: String,
        wUi: DailyWeatherUi,
        aqiUi: DailyAqiUi,
        stepsPermitted: Boolean,
        steps: Int,
        goal: Int,
    ) {
        val pad = 11f
        val splitX = w * 0.50f
        val midY = h * 0.49f

        drawHairlineDivider(pad, midY, w - pad, midY)
        drawHairlineDivider(splitX, midY + 7f, splitX, h - pad)

        drawClockAndDate(
            left = pad,
            right = splitX - 6f,
            top = pad,
            bottom = midY - 6f,
            timeStr = timeStr,
            ampm = ampm,
            dateStr = dateStr,
            clockSp = 21f,
            dateSp = 8.5f,
            gapDp = 4.5f,
            compactInlineAmPm = true,
        )

        drawWeatherBlock(
            left = splitX + 6f,
            right = w - pad,
            top = pad,
            bottom = midY - 6f,
            wUi = wUi,
            iconSize = 15f,
            tempSp = 17f,
            metaSp = 8.2f,
            compact = true,
        )

        // Bottom-left 2x2 AQI gauge quadrant
        val bTop = midY + 7f
        val bBot = h - pad
        val leftW = splitX - pad - 6f
        val r = aqiUi.reading
        val isWarn = r?.isWarning == true
        val activeColor = if (isWarn) p.accent else p.fg
        tag("AQI", pad, bTop + 8f, maxW = leftW - 22f, dotColor = if (isWarn) p.accent else p.dim)
        label(daily.aqiStandard.name.take(3), splitX - 6f, bTop + 8f, 7.5f, if (isWarn) p.accent else p.dim, mono, maxW = 24f, align = Paint.Align.RIGHT)

        val lcx = (pad + splitX - 6f) / 2f
        val arcR = min(leftW * 0.42f, (bBot - bTop - 28f) * 0.85f).coerceAtLeast(16f)
        val arcCy = bBot - 15f
        drawAqiSemicircleGauge(lcx, arcCy, arcR, r?.gaugeFraction ?: 0f, 11, activeColor, dotR = 1.65f)
        val valStr = r?.value?.toString() ?: "--"
        dots(valStr, lcx, arcCy - 2f, 13.5f, if (isWarn) p.accent else p.fg, arcR * 1.4f, align = Paint.Align.CENTER, face = if (valStr == "--") mono else displayFace)
        val catStr = r?.category ?: aqiUi.stateLabel
        label(catStr, pad, bBot, 8.5f, if (isWarn) p.accent else p.fg, medium, maxW = leftW - 14f)
        if (isWarn) label("!", splitX - 6f, bBot, 9f, p.accent, mono, maxW = 10f, align = Paint.Align.RIGHT)

        // Bottom-right 2x2 Steps quadrant
        val sx = splitX + 6f
        val rightW = (w - pad - sx).coerceAtLeast(32f)
        val fmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val frac = if (stepsPermitted) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f
        val pct = if (stepsPermitted) ((steps.toFloat() / goal) * 100f).toInt().coerceAtLeast(0) else 0
        val hitGoal = stepsPermitted && steps >= goal
        tag("STEPS", sx, bTop + 8f, maxW = rightW - 26f, dotColor = if (hitGoal) p.accent else p.dim)
        label(if (stepsPermitted) "$pct%" else "--", w - pad, bTop + 8f, 7.5f, if (hitGoal) p.accent else p.dim, mono, maxW = 28f, align = Paint.Align.RIGHT)

        val ringR = 11.5f
        val ringCx = w - pad - ringR
        val ringCy = (bTop + 16f + bBot - 12f) / 2f
        drawStepsDotRing(ringCx, ringCy, ringR, 16, frac, hitGoal, dotR = 1.45f)

        val countMaxW = (ringCx - ringR - 5f - sx).coerceAtLeast(24f)
        val cntStr = if (stepsPermitted) fmt.format(steps) else "--"
        dots(cntStr, sx, ringCy + 5f, 14.5f, p.fg, countMaxW, align = Paint.Align.LEFT, face = if (cntStr == "--") mono else displayFace)
        label("Goal ${goal / 1000}k", sx, bBot, 8.2f, p.dim, mono, maxW = rightW)

        registerHits(splitX, midY, clockSplitY = midY * 0.68f)
    }

    // ---------------------------------------------------------------------------------------------
    // 4x1 WIDE HORIZONTAL STRIP LAYOUT
    // ---------------------------------------------------------------------------------------------
    private fun WidgetPrimitives.CanvasScope.drawStrip4x1(
        daily: NothingDailyConfig,
        timeStr: String,
        ampm: String?,
        dateStr: String,
        wUi: DailyWeatherUi,
        aqiUi: DailyAqiUi,
        stepsPermitted: Boolean,
        steps: Int,
        goal: Int,
    ) {
        val pad = 12f
        val x1 = w * 0.28f
        val x2 = w * 0.51f
        val x3 = w * 0.755f

        drawHairlineDivider(x1, 12f, x1, h - 12f)
        drawHairlineDivider(x2, 12f, x2, h - 12f)
        drawHairlineDivider(x3, 12f, x3, h - 12f)

        // Col 1: Clock + Date
        drawClockAndDate(
            left = pad,
            right = x1 - 7f,
            top = 10f,
            bottom = h - 10f,
            timeStr = timeStr,
            ampm = ampm,
            dateStr = dateStr,
            clockSp = 25f,
            dateSp = 8.8f,
            gapDp = 4f,
            compactInlineAmPm = true,
        )

        // Col 2: Weather
        drawWeatherBlock(
            left = x1 + 7f,
            right = x2 - 7f,
            top = 10f,
            bottom = h - 10f,
            wUi = wUi,
            iconSize = 15f,
            tempSp = 17f,
            metaSp = 8.2f,
            compact = true,
        )

        // Col 3: AQI
        val aLeft = x2 + 7f
        val aRight = x3 - 7f
        val aWidth = aRight - aLeft
        val r = aqiUi.reading
        val isWarn = r?.isWarning == true
        val activeColor = if (isWarn) p.accent else p.fg
        tag("AQI", aLeft, 20f, maxW = aWidth - 22f, dotColor = if (isWarn) p.accent else p.dim)
        label(daily.aqiStandard.name.take(3), aRight, 20f, 7.5f, if (isWarn) p.accent else p.dim, mono, maxW = 24f, align = Paint.Align.RIGHT)
        val aqiStr = r?.value?.toString() ?: "--"
        dots(aqiStr, aLeft, 44f, 17f, if (isWarn) p.accent else p.fg, aWidth * 0.52f, align = Paint.Align.LEFT, face = if (aqiStr == "--") mono else displayFace)
        label(r?.category ?: aqiUi.stateLabel, aRight, 44f, 8.5f, if (isWarn) p.accent else p.dim, medium, maxW = aWidth * 0.48f, align = Paint.Align.RIGHT)
        drawSegmentedDotBar(aLeft, aRight, h - 14f, r?.gaugeFraction ?: 0f, 8, activeColor, dotR = 1.75f)

        // Col 4: Steps
        val sLeft = x3 + 7f
        val sRight = w - pad
        val sWidth = sRight - sLeft
        val fmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val frac = if (stepsPermitted) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f
        val pct = if (stepsPermitted) ((steps.toFloat() / goal) * 100f).toInt().coerceAtLeast(0) else 0
        val hitGoal = stepsPermitted && steps >= goal
        tag("STEPS", sLeft, 20f, maxW = sWidth - 18f, dotColor = if (hitGoal) p.accent else p.dim)
        label(if (stepsPermitted) "$pct%" else "--", sRight, 20f, 7.5f, if (hitGoal) p.accent else p.dim, mono, maxW = 24f, align = Paint.Align.RIGHT)
        val stStr = if (stepsPermitted) fmt.format(steps) else "--"
        dots(stStr, sLeft, 44f, 16f, p.fg, sWidth, align = Paint.Align.LEFT, face = if (stStr == "--") mono else displayFace)
        drawSegmentedDotBar(sLeft, sRight, h - 14f, frac, 8, p.fg, tipAccent = hitGoal, dotR = 1.75f)

        hit("daily:clock", 0f, 0f, x1, h * 0.65f)
        hit("daily:date", 0f, h * 0.65f, x1, h)
        hit("daily:weather", x1, 0f, x2, h)
        hit("daily:aqi", x2, 0f, x3, h)
        hit("daily:steps", x3, 0f, w, h)
    }

    // ---------------------------------------------------------------------------------------------
    // 4x2 COMPACT LAYOUT
    // ---------------------------------------------------------------------------------------------
    private fun WidgetPrimitives.CanvasScope.drawCompact4x2(
        daily: NothingDailyConfig,
        timeStr: String,
        ampm: String?,
        dateStr: String,
        wUi: DailyWeatherUi,
        aqiUi: DailyAqiUi,
        stepsPermitted: Boolean,
        steps: Int,
        goal: Int,
    ) {
        val pad = 14f
        val splitX = w * 0.49f
        val midY = h * 0.565f

        drawHairlineDivider(pad, midY, w - pad, midY)
        drawHairlineDivider(splitX, midY + 7f, splitX, h - 10f)

        // Top-Left: Compact dot-matrix clock + date directly underneath
        drawClockAndDate(
            left = pad,
            right = splitX - 8f,
            top = 10f,
            bottom = midY - 6f,
            timeStr = timeStr,
            ampm = ampm,
            dateStr = dateStr,
            clockSp = min(33f, (midY - 26f) * 0.70f),
            dateSp = 9.5f,
            gapDp = 4.5f,
            compactInlineAmPm = true,
        )

        // Top-Right: Compact weather (includes compact city inline when enabled)
        drawWeatherBlock(
            left = splitX + 8f,
            right = w - pad,
            top = 10f,
            bottom = midY - 6f,
            wUi = wUi,
            iconSize = 18f,
            tempSp = 19.5f,
            metaSp = 9f,
            compact = true,
        )

        // Bottom-Left: Compact AQI with horizontal segmented bar
        val bTop = midY + 7f
        val bBot = h - 10f
        drawCompactAqiBarBlock(pad, splitX - 10f, bTop, bBot, aqiUi, daily.dotDensity)

        // Bottom-Right: Compact Steps with horizontal segmented bar
        drawCompactStepsBarBlock(splitX + 10f, w - pad, bTop, bBot, stepsPermitted, steps, goal, daily.dotDensity)

        registerHits(splitX, midY, clockSplitY = midY * 0.68f)
    }

    // ---------------------------------------------------------------------------------------------
    // 4x3 BALANCED DEFAULT LAYOUT
    // ---------------------------------------------------------------------------------------------
    private fun WidgetPrimitives.CanvasScope.drawBalanced4x3(
        daily: NothingDailyConfig,
        timeStr: String,
        ampm: String?,
        dateStr: String,
        wUi: DailyWeatherUi,
        aqiUi: DailyAqiUi,
        stepsPermitted: Boolean,
        steps: Int,
        goal: Int,
    ) {
        val pad = 16f
        val splitX = w * 0.50f
        val midY = h * 0.485f

        drawHairlineDivider(pad, midY, w - pad, midY)
        drawHairlineDivider(splitX, midY + 10f, splitX, h - pad)

        // Top-Left: Large clock + aligned date
        drawClockAndDate(
            left = pad,
            right = splitX - 8f,
            top = pad,
            bottom = midY - 8f,
            timeStr = timeStr,
            ampm = ampm,
            dateStr = dateStr,
            clockSp = min(49f, (splitX - pad - 14f) * 0.36f),
            dateSp = 11.5f,
            gapDp = 8f,
            compactInlineAmPm = false,
        )

        // Top-Right: Weather icon, temp, condition, H/L, dynamic city
        drawWeatherBlock(
            left = splitX + 8f,
            right = w - pad,
            top = pad,
            bottom = midY - 8f,
            wUi = wUi,
            iconSize = 26f,
            tempSp = 27f,
            metaSp = 10.5f,
            compact = false,
        )

        // Bottom-Left: Semicircular AQI dot gauge + category + standard
        val bTop = midY + 11f
        val bBot = h - pad
        drawGaugeAqiBlock(pad, splitX - 10f, bTop, bBot, aqiUi, daily.dotDensity, expanded = false)

        // Bottom-Right: Circular dot-matrix steps progress + count + % + goal
        drawRingStepsBlock(splitX + 10f, w - pad, bTop, bBot, stepsPermitted, steps, goal, daily.dotDensity, expanded = false)

        registerHits(splitX, midY, clockSplitY = midY * 0.68f)
    }

    // ---------------------------------------------------------------------------------------------
    // 4x4 EXPANDED LAYOUT
    // ---------------------------------------------------------------------------------------------
    private fun WidgetPrimitives.CanvasScope.drawExpanded4x4(
        daily: NothingDailyConfig,
        timeStr: String,
        ampm: String?,
        dateStr: String,
        wUi: DailyWeatherUi,
        aqiUi: DailyAqiUi,
        stepsPermitted: Boolean,
        steps: Int,
        goal: Int,
    ) {
        val pad = 20f
        val splitX = w * 0.50f
        val midY = h * 0.465f

        drawHairlineDivider(pad, midY, w - pad, midY)
        drawHairlineDivider(splitX, midY + 14f, splitX, h - pad)

        // Top-Left: Oversized dot-matrix clock + refined date
        drawClockAndDate(
            left = pad,
            right = splitX - 10f,
            top = pad + 4f,
            bottom = midY - 12f,
            timeStr = timeStr,
            ampm = ampm,
            dateStr = dateStr,
            clockSp = min(60f, (splitX - pad - 14f) * 0.40f),
            dateSp = 13f,
            gapDp = 12f,
            compactInlineAmPm = false,
        )

        // Top-Right: Larger weather icon + temp + range + city
        drawWeatherBlock(
            left = splitX + 10f,
            right = w - pad,
            top = pad + 4f,
            bottom = midY - 12f,
            wUi = wUi,
            iconSize = 34f,
            tempSp = 33f,
            metaSp = 12f,
            compact = false,
        )

        // Bottom-Left: Spacious AQI semicircular dot-matrix gauge
        val bTop = midY + 16f
        val bBot = h - pad
        drawGaugeAqiBlock(pad, splitX - 12f, bTop, bBot, aqiUi, daily.dotDensity, expanded = true)

        // Bottom-Right: Larger circular steps dot-matrix ring + detailed progress
        drawRingStepsBlock(splitX + 12f, w - pad, bTop, bBot, stepsPermitted, steps, goal, daily.dotDensity, expanded = true)

        registerHits(splitX, midY, clockSplitY = midY * 0.66f)
    }

    // ---------------------------------------------------------------------------------------------
    // REUSABLE SECTION COMPONENTS
    // ---------------------------------------------------------------------------------------------

    private fun WidgetPrimitives.CanvasScope.registerHits(splitX: Float, midY: Float, clockSplitY: Float) {
        hit("daily:clock", 0f, 0f, splitX, clockSplitY)
        hit("daily:date", 0f, clockSplitY, splitX, midY)
        hit("daily:weather", splitX, 0f, w, midY)
        hit("daily:aqi", 0f, midY, splitX, h)
        hit("daily:steps", splitX, midY, w, h)
    }

    private fun WidgetPrimitives.CanvasScope.drawHairlineDivider(x0: Float, y0: Float, x1: Float, y1: Float) {
        stroke.pathEffect = null
        stroke.strokeWidth = d(0.8f)
        stroke.color = WidgetPalette.withAlpha(p.border, if (p.dark) 170 else 190)
        c.drawLine(d(x0), d(y0), d(x1), d(y1), stroke)
    }

    /** Reusable Dot-Matrix Clock & Date block: left-aligned flush, optional AM/PM, zero city clutter. */
    internal fun WidgetPrimitives.CanvasScope.drawClockAndDate(
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        timeStr: String,
        ampm: String?,
        dateStr: String,
        clockSp: Float,
        dateSp: Float,
        gapDp: Float,
        compactInlineAmPm: Boolean,
    ) {
        val availW = (right - left).coerceAtLeast(40f)
        var size = clockSp
        val amSp = (dateSp * 0.88f).coerceIn(7f, 10.5f)
        val ampmReserve = if (ampm != null) max(16f, amSp * 2.2f) else 0f
        while (measureTextDp(timeStr, displayFace, size) > availW - ampmReserve && size > 11f) {
            size -= 1.2f
        }
        val blockH = size * 0.80f + gapDp + dateSp * 0.9f
        val startY = top + ((bottom - top) - blockH).coerceAtLeast(0f) / 2f
        val clockBaseline = startY + size * 0.78f
        dots(timeStr, left, clockBaseline, size, p.fg, availW - ampmReserve, align = Paint.Align.LEFT)

        val timeWidth = measureTextDp(timeStr, displayFace, size)
        if (ampm != null && left + timeWidth + 4f < right) {
            label(
                ampm,
                left + timeWidth + 4f,
                clockBaseline - size * 0.42f,
                amSp,
                p.dim,
                mono,
                maxW = (right - left - timeWidth - 4f).coerceAtLeast(14f),
            )
        }

        val dateBaseline = clockBaseline + gapDp + dateSp * 0.95f
        label(
            dateStr,
            left,
            dateBaseline,
            dateSp,
            p.dim,
            medium,
            maxW = availW,
            align = Paint.Align.LEFT,
        )
    }

    private fun WidgetPrimitives.CanvasScope.drawWeatherBlock(
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        wUi: DailyWeatherUi,
        iconSize: Float,
        tempSp: Float,
        metaSp: Float,
        compact: Boolean,
    ) {
        val availW = (right - left).coerceAtLeast(40f)
        val tempFitW = (availW - iconSize - 10f).coerceAtLeast(28f)
        var tSize = tempSp
        val tempFace = if (wUi.tempText.startsWith("--")) mono else displayFace
        while (measureTextDp(wUi.tempText, tempFace, tSize) > tempFitW && tSize > 12f) {
            tSize -= 1.2f
        }
        val measuredTempW = measureTextDp(wUi.tempText, tempFace, tSize)
        val city = wUi.cityText
        val linesCount = if (city != null && !compact) 4 else 3
        val step = metaSp + (if (compact) 2.5f else 5.5f)
        val blockH = tSize * 0.80f + (linesCount - 1) * step
        val startY = top + ((bottom - top) - blockH).coerceAtLeast(0f) / 2f

        val tempBaseline = startY + tSize * 0.78f
        dots(wUi.tempText, right, tempBaseline, tSize, p.fg, tempFitW, align = Paint.Align.RIGHT, face = tempFace)

        val iconCx = (right - measuredTempW - 8f - iconSize / 2f).coerceAtLeast(left + iconSize / 2f)
        val iconCy = tempBaseline - tSize * 0.36f
        drawMonochromeWeatherGlyph(wUi.code, wUi.isDay, iconCx, iconCy, iconSize, wUi.offlineOrUnavailable)

        val condY = tempBaseline + step + 1.5f
        label(wUi.conditionText, right, condY, metaSp + 0.5f, p.fg, medium, maxW = availW, align = Paint.Align.RIGHT)

        val rangeY = condY + step
        val rangeColor = if (wUi.stale) p.accent else p.dim
        val rangeLine = if (compact && city != null) {
            "${wUi.rangeText.replace("H: ", "").replace(" · L: ", "/")} · $city"
        } else {
            wUi.rangeText
        }
        label(rangeLine, right, rangeY, metaSp - 0.5f, rangeColor, bodyFace, maxW = availW, align = Paint.Align.RIGHT)

        if (city != null && !compact) {
            val cityY = rangeY + step
            val cityW = measureTextDp(city, bodyFace, metaSp - 0.5f).coerceAtMost(availW - 14f)
            drawLocationPin(right - cityW - 6f, cityY - (metaSp - 0.5f) * 0.36f, 8.5f, p.dim)
            label(city, right, cityY, metaSp - 0.5f, p.dim, bodyFace, maxW = availW - 14f, align = Paint.Align.RIGHT)
        }
    }

    /** 4x2 Compact AQI quadrant with segmented horizontal dot-matrix bar. */
    private fun WidgetPrimitives.CanvasScope.drawCompactAqiBarBlock(
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        aqiUi: DailyAqiUi,
        densityCfg: DailyDotDensity,
    ) {
        val width = (right - left).coerceAtLeast(40f)
        val r = aqiUi.reading
        val isWarn = r?.isWarning == true
        val activeColor = if (isWarn) p.accent else p.fg

        tag("AIR QUALITY", left, top + 9f, maxW = width - 48f, dotColor = if (isWarn) p.accent else p.dim)
        label(aqiUi.standardLabel.uppercase(), right, top + 9f, 8.5f, p.dim, mono, maxW = 54f, align = Paint.Align.RIGHT)

        val numText = r?.value?.toString() ?: "--"
        val numFace = if (numText == "--") mono else displayFace
        val midY = (top + 13f + bottom - 12f) / 2f + 6f
        dots(numText, left, midY, 20f, if (isWarn) p.accent else p.fg, width * 0.45f, align = Paint.Align.LEFT, face = numFace)
        val nw = measureTextDp(numText, numFace, 20f)
        label("AQI", left + nw + 4f, midY, 8.5f, p.dim, mono, maxW = 24f)

        val statusRight = if (r != null) "${r.category} ${if (isWarn) "!" else ""}".trim() else aqiUi.stateLabel
        label(statusRight, right, midY, 10f, if (isWarn) p.accent else p.fg, medium, maxW = width * 0.52f, align = Paint.Align.RIGHT)

        drawSegmentedDotBar(left, right, bottom - 4f, r?.gaugeFraction ?: 0f, densityCfg.barSegments, activeColor, dotR = 2.1f)
    }

    /** 4x2 Compact Steps quadrant with segmented horizontal dot-matrix bar. */
    private fun WidgetPrimitives.CanvasScope.drawCompactStepsBarBlock(
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        permitted: Boolean,
        steps: Int,
        goal: Int,
        densityCfg: DailyDotDensity,
    ) {
        val width = (right - left).coerceAtLeast(40f)
        val fmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val frac = if (permitted) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f
        val pct = if (permitted) ((steps.toFloat() / goal) * 100f).toInt().coerceAtLeast(0) else 0
        val hitGoal = permitted && steps >= goal

        tag("DAILY STEPS", left, top + 9f, maxW = width - 54f, dotColor = if (hitGoal) p.accent else p.dim)
        label("GOAL ${fmt.format(goal)}", right, top + 9f, 8.5f, p.dim, mono, maxW = 58f, align = Paint.Align.RIGHT)

        val midY = (top + 13f + bottom - 12f) / 2f + 6f
        val countText = if (permitted) fmt.format(steps) else "--"
        val countFace = if (countText == "--") mono else displayFace
        dots(countText, left, midY, 20f, p.fg, width * 0.56f, align = Paint.Align.LEFT, face = countFace)

        val pctText = when {
            !permitted -> "Sensor off"
            hitGoal -> "${pct}% · HIT"
            else -> "$pct% done"
        }
        label(pctText, right, midY, 10f, if (hitGoal) p.accent else p.dim, medium, maxW = width * 0.44f, align = Paint.Align.RIGHT)

        drawSegmentedDotBar(left, right, bottom - 4f, frac, densityCfg.barSegments, p.fg, tipAccent = hitGoal, dotR = 2.1f)
    }

    /** 4x3 & 4x4 Bottom-Left AQI quadrant with segmented semicircular dot-matrix gauge. */
    private fun WidgetPrimitives.CanvasScope.drawGaugeAqiBlock(
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        aqiUi: DailyAqiUi,
        densityCfg: DailyDotDensity,
        expanded: Boolean,
    ) {
        val width = (right - left).coerceAtLeast(40f)
        val r = aqiUi.reading
        val isWarn = r?.isWarning == true
        val activeColor = if (isWarn) p.accent else p.fg

        val stdTag = if (r != null && aqiUi.stale) "${aqiUi.standardLabel.substringBefore(' ')} · OLD" else aqiUi.standardLabel.uppercase()
        tag("AIR QUALITY", left, top + 9f, maxW = width - 58f, dotColor = if (isWarn) p.accent else p.dim)
        label(
            stdTag,
            right,
            top + 9f,
            if (expanded) 9.5f else 8.5f,
            if (isWarn || aqiUi.stale) p.accent else p.dim,
            mono,
            maxW = 68f,
            align = Paint.Align.RIGHT,
        )

        val footerY = bottom - 2f
        val gaugeTop = top + 20f
        val gaugeBottom = footerY - (if (expanded) 26f else 21f)
        val cx = (left + right) / 2f
        val arcR = min(width * 0.43f, (gaugeBottom - gaugeTop) * 0.88f).coerceAtLeast(24f)
        val arcCy = gaugeBottom - 4f

        drawAqiSemicircleGauge(
            cx = cx,
            cy = arcCy,
            radius = arcR,
            fraction = r?.gaugeFraction ?: 0f,
            dotsCount = densityCfg.arcDots,
            onColor = activeColor,
            dotR = if (expanded) 2.9f else 2.2f,
        )

        val valueStr = r?.value?.toString() ?: "--"
        val valSp = if (expanded) 28f else 22f
        val valFace = if (valueStr == "--") mono else displayFace
        dots(valueStr, cx, arcCy - 6f, valSp, if (isWarn) p.accent else p.fg, arcR * 1.45f, align = Paint.Align.CENTER, face = valFace)
        label("AQI", cx, arcCy + 5.5f, if (expanded) 9.5f else 8.5f, p.dim, mono, maxW = arcR, align = Paint.Align.CENTER)

        val catText = r?.category ?: aqiUi.stateLabel
        val sevText = r?.severityGlyph ?: "NO DATA"
        val catSp = if (expanded) 12.5f else 11f
        label(catText, left, footerY, catSp, if (isWarn) p.accent else p.fg, medium, maxW = width * 0.58f)
        label(sevText, right, footerY, catSp - 1.5f, if (isWarn) p.accent else p.dim, mono, maxW = width * 0.40f, align = Paint.Align.RIGHT)
    }

    /** 4x3 & 4x4 Bottom-Right Daily Steps quadrant with original Nothing circular dot-matrix ring. */
    private fun WidgetPrimitives.CanvasScope.drawRingStepsBlock(
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        permitted: Boolean,
        steps: Int,
        goal: Int,
        densityCfg: DailyDotDensity,
        expanded: Boolean,
    ) {
        val width = (right - left).coerceAtLeast(40f)
        val fmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val frac = if (permitted) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f
        val pct = if (permitted) ((steps.toFloat() / goal) * 100f).toInt().coerceAtLeast(0) else 0
        val hitGoal = permitted && steps >= goal

        tag("DAILY STEPS", left, top + 9f, maxW = width - 48f, dotColor = if (hitGoal) p.accent else p.dim)
        label(
            if (hitGoal) "GOAL HIT" else "${pct}%",
            right,
            top + 9f,
            if (expanded) 9.5f else 8.5f,
            if (hitGoal) p.accent else p.dim,
            mono,
            maxW = 54f,
            align = Paint.Align.RIGHT,
        )

        val ringR = min((bottom - top - 32f) * 0.40f, width * 0.21f).coerceAtLeast(21f)
        val ringCx = right - ringR - 2f
        val ringCy = (top + 18f + (bottom - 14f)) / 2f

        drawStepsDotRing(
            cx = ringCx,
            cy = ringCy,
            radius = ringR,
            count = densityCfg.ringDots,
            fraction = frac,
            goalCompleted = hitGoal,
            dotR = if (expanded) 2.4f else 1.85f,
        )

        val insideLabel = if (permitted) "$pct%" else "--"
        label(
            insideLabel,
            ringCx,
            ringCy + (if (expanded) 4.2f else 3.5f),
            if (expanded) 12f else 10f,
            if (hitGoal) p.accent else p.fg,
            mono,
            maxW = ringR * 1.45f,
            align = Paint.Align.CENTER,
        )

        val textMaxW = (ringCx - ringR - 8f - left).coerceAtLeast(42f)
        val countStr = if (permitted) fmt.format(steps) else "--"
        val countSp = if (expanded) 28f else 23f
        val countFace = if (countStr == "--") mono else displayFace
        val countBaseline = ringCy - (if (expanded) 2f else 0f)
        dots(countStr, left, countBaseline, countSp, p.fg, textMaxW, align = Paint.Align.LEFT, face = countFace)

        val subText = if (permitted) "$pct% complete" else "Allow sensor"
        val metaSp = if (expanded) 11.5f else 10f
        label(subText, left, countBaseline + (if (expanded) 18f else 15f), metaSp, if (hitGoal) p.accent else p.dim, bodyFace, maxW = textMaxW)

        val footerY = bottom - 2f
        label("Goal: ${fmt.format(goal)}", left, footerY, if (expanded) 11f else 9.5f, p.dim, mono, maxW = width)
    }

    // ---------------------------------------------------------------------------------------------
    // REUSABLE GRAPHIC PRIMITIVES (AQI Semicircle, Steps Circular Ring, Weather Glyphs)
    // ---------------------------------------------------------------------------------------------

    /** Reusable 180-degree segmented dot-matrix gauge for AQI & instrumentation. */
    private fun WidgetPrimitives.CanvasScope.drawAqiSemicircleGauge(
        cx: Float,
        cy: Float,
        radius: Float,
        fraction: Float,
        dotsCount: Int,
        onColor: Int,
        dotR: Float,
    ) {
        val clamped = fraction.coerceIn(0f, 1f)
        val litCount = if (clamped <= 0f) 0 else (clamped * dotsCount).toInt().coerceAtLeast(1)
        for (i in 0 until dotsCount) {
            val t = i.toFloat() / (dotsCount - 1).coerceAtLeast(1)
            val a = PI + PI * t
            val isLit = i < litCount
            fill.color = if (isLit) onColor else p.off
            val r = if (isLit && i == litCount - 1) dotR * 1.28f else dotR
            c.drawCircle(d(cx + radius * cos(a).toFloat()), d(cy + radius * sin(a).toFloat()), d(r), fill)
        }
        // Baseline endpoint ticks
        stroke.pathEffect = null
        stroke.strokeWidth = d(1f)
        stroke.color = p.off
        c.drawLine(d(cx - radius - 4f), d(cy + 3f), d(cx - radius + 5f), d(cy + 3f), stroke)
        c.drawLine(d(cx + radius - 5f), d(cy + 3f), d(cx + radius + 4f), d(cy + 3f), stroke)
    }

    /** Reusable Nothing-style circular dot-matrix steps ring (white active dots, dark gray inactive, red goal beacon). */
    private fun WidgetPrimitives.CanvasScope.drawStepsDotRing(
        cx: Float,
        cy: Float,
        radius: Float,
        count: Int,
        fraction: Float,
        goalCompleted: Boolean,
        dotR: Float,
    ) {
        val clamped = fraction.coerceIn(0f, 1f)
        val lit = if (clamped <= 0f) 0 else (clamped * count).toInt().coerceAtLeast(1)
        for (i in 0 until count) {
            val a = -PI / 2.0 + 2.0 * PI * i / count
            val isLit = i < lit
            val isBeacon = goalCompleted && (i == 0 || i == count / 2)
            fill.color = when {
                isBeacon -> p.accent
                isLit -> p.fg
                else -> p.off
            }
            val r = if (isBeacon || (isLit && i == lit - 1 && !goalCompleted)) dotR * 1.25f else dotR
            c.drawCircle(d(cx + radius * cos(a).toFloat()), d(cy + radius * sin(a).toFloat()), d(r), fill)
        }
    }

    private fun WidgetPrimitives.CanvasScope.drawSegmentedDotBar(
        l: Float,
        r: Float,
        cy: Float,
        fraction: Float,
        count: Int,
        activeColor: Int,
        tipAccent: Boolean = false,
        dotR: Float = 2.1f,
    ) {
        val clamped = fraction.coerceIn(0f, 1f)
        val step = (r - l) / (count - 1).coerceAtLeast(1)
        val lit = if (clamped <= 0f) 0 else (clamped * count).toInt().coerceAtLeast(1)
        for (i in 0 until count) {
            val isLit = i < lit
            fill.color = when {
                tipAccent && i == count - 1 -> p.accent
                isLit -> activeColor
                else -> p.off
            }
            c.drawCircle(d(l + i * step), d(cy), d(dotR), fill)
        }
    }

    /**
     * Original Nothing OS monochrome weather icon collection:
     * geometric solar rays, crescent moon + stars, cloud, fog bars, rain droplets, snow, thunder, offline.
     */
    fun WidgetPrimitives.CanvasScope.drawMonochromeWeatherGlyph(
        code: Int,
        isDay: Boolean,
        cx: Float,
        cy: Float,
        size: Float,
        offline: Boolean = false,
    ) {
        val s = size / 2f
        if (offline || code < 0) {
            stroke.pathEffect = null
            stroke.strokeCap = Paint.Cap.ROUND
            stroke.strokeWidth = d(1.5f)
            stroke.color = p.dim
            c.drawCircle(d(cx), d(cy), d(s * 0.62f), stroke)
            c.drawLine(d(cx - s * 0.45f), d(cy + s * 0.45f), d(cx + s * 0.45f), d(cy - s * 0.45f), stroke)
            return
        }
        when (code) {
            0 -> {
                if (isDay) {
                    fill.color = p.fg
                    c.drawCircle(d(cx), d(cy), d(s * 0.42f), fill)
                    stroke.pathEffect = null
                    stroke.strokeCap = Paint.Cap.ROUND
                    stroke.strokeWidth = d(max(1.5f, size * 0.068f))
                    stroke.color = p.fg
                    for (i in 0 until 8) {
                        val a = 2 * PI * i / 8
                        c.drawLine(
                            d(cx + s * 0.62f * cos(a).toFloat()),
                            d(cy + s * 0.62f * sin(a).toFloat()),
                            d(cx + s * 0.88f * cos(a).toFloat()),
                            d(cy + s * 0.88f * sin(a).toFloat()),
                            stroke,
                        )
                    }
                } else {
                    fill.color = p.fg
                    c.drawCircle(d(cx), d(cy), d(s * 0.56f), fill)
                    fill.color = opaqueCutoutColor(p.bg, p.dark)
                    c.drawCircle(d(cx + s * 0.28f), d(cy - s * 0.22f), d(s * 0.48f), fill)
                    fill.color = p.dim
                    c.drawCircle(d(cx + s * 0.58f), d(cy - s * 0.54f), d(s * 0.09f), fill)
                    c.drawCircle(d(cx + s * 0.68f), d(cy + s * 0.06f), d(s * 0.07f), fill)
                }
            }
            1, 2 -> {
                if (isDay) {
                    stroke.pathEffect = null
                    stroke.strokeWidth = d(1.3f)
                    stroke.color = p.dim
                    c.drawCircle(d(cx + s * 0.34f), d(cy - s * 0.32f), d(s * 0.28f), stroke)
                } else {
                    fill.color = p.dim
                    c.drawCircle(d(cx + s * 0.34f), d(cy - s * 0.32f), d(s * 0.24f), fill)
                }
                drawMonoCloud(cx - s * 0.12f, cy + s * 0.14f, s * 1.48f, p.fg)
            }
            3 -> {
                drawMonoCloud(cx + s * 0.14f, cy - s * 0.12f, s * 1.15f, p.dim)
                drawMonoCloud(cx - s * 0.06f, cy + s * 0.18f, s * 1.45f, p.fg)
            }
            45, 48 -> {
                drawMonoCloud(cx, cy - s * 0.24f, s * 1.38f, p.dim)
                stroke.pathEffect = null
                stroke.strokeCap = Paint.Cap.ROUND
                stroke.strokeWidth = d(max(1.5f, size * 0.065f))
                stroke.color = p.fg
                c.drawLine(d(cx - s * 0.62f), d(cy + s * 0.22f), d(cx + s * 0.62f), d(cy + s * 0.22f), stroke)
                c.drawLine(d(cx - s * 0.44f), d(cy + s * 0.48f), d(cx + s * 0.44f), d(cy + s * 0.48f), stroke)
                c.drawLine(d(cx - s * 0.26f), d(cy + s * 0.72f), d(cx + s * 0.26f), d(cy + s * 0.72f), stroke)
            }
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> {
                drawMonoCloud(cx, cy - s * 0.18f, s * 1.48f, p.fg)
                stroke.pathEffect = null
                stroke.strokeCap = Paint.Cap.ROUND
                stroke.strokeWidth = d(max(1.5f, size * 0.065f))
                stroke.color = p.dim
                for (i in -1..1) {
                    val rx = cx + i * s * 0.34f
                    c.drawLine(d(rx), d(cy + s * 0.34f), d(rx - s * 0.12f), d(cy + s * 0.72f), stroke)
                }
            }
            71, 73, 75, 77, 85, 86 -> {
                drawMonoCloud(cx, cy - s * 0.18f, s * 1.48f, p.fg)
                fill.color = p.fg
                for (i in -1..1) {
                    c.drawCircle(d(cx + i * s * 0.34f), d(cy + s * 0.46f), d(s * 0.10f), fill)
                    c.drawCircle(d(cx + i * s * 0.34f - s * 0.10f), d(cy + s * 0.74f), d(s * 0.09f), fill)
                }
            }
            95, 96, 99 -> {
                drawMonoCloud(cx, cy - s * 0.22f, s * 1.48f, p.fg)
                fill.color = p.fg
                path.reset()
                path.moveTo(d(cx + s * 0.08f), d(cy + s * 0.16f))
                path.lineTo(d(cx - s * 0.22f), d(cy + s * 0.50f))
                path.lineTo(d(cx + s * 0.02f), d(cy + s * 0.50f))
                path.lineTo(d(cx - s * 0.12f), d(cy + s * 0.88f))
                path.lineTo(d(cx + s * 0.24f), d(cy + s * 0.42f))
                path.lineTo(d(cx + s * 0.02f), d(cy + s * 0.42f))
                path.close()
                c.drawPath(path, fill)
            }
            else -> drawMonoCloud(cx, cy, s * 1.45f, p.fg)
        }
    }

    private fun WidgetPrimitives.CanvasScope.drawMonoCloud(cx: Float, cy: Float, width: Float, color: Int) {
        fill.color = color
        c.drawCircle(d(cx - width * 0.22f), d(cy + width * 0.05f), d(width * 0.21f), fill)
        c.drawCircle(d(cx + width * 0.04f), d(cy - width * 0.10f), d(width * 0.27f), fill)
        c.drawCircle(d(cx + width * 0.27f), d(cy + width * 0.08f), d(width * 0.19f), fill)
        c.drawRoundRect(
            d(cx - width * 0.34f),
            d(cy + width * 0.04f),
            d(cx + width * 0.37f),
            d(cy + width * 0.27f),
            d(width * 0.12f),
            d(width * 0.12f),
            fill,
        )
    }

    private fun WidgetPrimitives.CanvasScope.drawLocationPin(cx: Float, cy: Float, size: Float, color: Int) {
        stroke.pathEffect = null
        stroke.strokeWidth = d(1.1f)
        stroke.color = color
        c.drawCircle(d(cx), d(cy - size * 0.12f), d(size * 0.34f), stroke)
        fill.color = color
        c.drawCircle(d(cx), d(cy - size * 0.12f), d(size * 0.12f), fill)
        c.drawCircle(d(cx), d(cy + size * 0.36f), d(size * 0.10f), fill)
    }

    private fun opaqueCutoutColor(bg: Int, dark: Boolean): Int {
        val alpha = android.graphics.Color.alpha(bg)
        return if (alpha < 245) {
            if (dark) 0xFF0E0E10.toInt() else 0xFFF5F5F7.toInt()
        } else {
            bg
        }
    }
}

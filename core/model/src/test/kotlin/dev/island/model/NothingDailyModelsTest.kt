package dev.island.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NothingDailyModelsTest {
    @Test
    fun aqiEvaluatorIndiaAndUsStandards() {
        val good = AqiEvaluator.evaluate(AirQualityStandard.INDIA_NAQI, usAqi = 32, pm25 = 18.0, pm10 = 35.0, no2 = 15.0, o3 = 20.0)
        assertNotNull(good)
        assertEquals("Good", good!!.category)
        assertFalse(good.isWarning)

        val poorIndia = AqiEvaluator.evaluate(AirQualityStandard.INDIA_NAQI, usAqi = 176, pm25 = 104.2, pm10 = 178.0, no2 = 42.0, o3 = 58.0)
        assertNotNull(poorIndia)
        assertEquals("Poor", poorIndia!!.category)
        assertTrue(poorIndia.value in 201..300)
        assertTrue(poorIndia.isWarning)
        assertTrue(poorIndia.severityGlyph.contains("!"))

        val severeIndia = AqiEvaluator.evaluate(AirQualityStandard.INDIA_NAQI, usAqi = 420, pm25 = 310.0, pm10 = 460.0, no2 = 90.0, o3 = 100.0)
        assertEquals("Severe", severeIndia!!.category)
        assertTrue(severeIndia.isWarning)

        val usMod = AqiEvaluator.evaluate(AirQualityStandard.US_EPA, usAqi = 85, pm25 = 25.0, pm10 = 40.0, no2 = 20.0, o3 = 30.0)
        assertEquals(85, usMod!!.value)
        assertEquals("Moderate", usMod.category)
        assertFalse(usMod.isWarning)
    }

    @Test
    fun temperatureConversionAndConfigNormalization() {
        assertEquals(68, AqiEvaluator.convertTemp(20.0, DailyTempUnit.FAHRENHEIT))
        assertEquals(20, AqiEvaluator.convertTemp(20.0, DailyTempUnit.CELSIUS))

        val cfg = NothingDailyConfig(backgroundOpacity = 0.05f, cornerRadiusDp = 99f).normalized()
        assertEquals(0.15f, cfg.backgroundOpacity, 0.001f)
        assertEquals(32f, cfg.cornerRadiusDp, 0.001f)
    }

    @Test
    fun studioStateRoundTripsNothingDailyConfig() {
        val state = WidgetStudioState(
            nothingDaily = NothingDailyConfig(
                theme = NothingDailyTheme.TRANSPARENT,
                clockFormat = DailyClockFormat.H12,
                dateFormat = DailyDateFormat.FULL_DAY_DATE,
                dotDensity = DailyDotDensity.DENSE,
                tempUnit = DailyTempUnit.FAHRENHEIT,
                aqiStandard = AirQualityStandard.US_EPA,
                showCityName = false,
                backgroundOpacity = 0.72f,
                cornerRadiusDp = 28f,
            ),
        )
        val decoded = WidgetStudioState.decode(WidgetStudioState.encode(state))
        assertEquals(state.nothingDaily, decoded.nothingDaily)
        assertEquals(WidgetSizePreset.LARGE_4X3, WidgetKind.NOTHING_DAILY.defaultSize)
        assertEquals(WidgetCategory.DAILY, WidgetKind.NOTHING_DAILY.category)
    }
}

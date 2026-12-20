package dev.island.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class NothingDailyTheme(val label: String, val subtitle: String) {
    AMOLED_BLACK("AMOLED Black", "Pure #000000 surface with maximum contrast"),
    DARK_GRAY("Dark Gray", "Matte #161618 charcoal industrial card"),
    PURE_WHITE("Pure White", "Crisp #FFFFFF editorial daylight surface"),
    TRANSPARENT("Transparent", "Smoked translucency adapted for wallpaper"),
    SYSTEM_ADAPTIVE("System Adaptive", "Follows Android system day/night palette"),
}

@Serializable
enum class DailyClockFormat(val label: String) {
    AUTO("System"),
    H12("12-Hour"),
    H24("24-Hour"),
}

@Serializable
enum class DailyDateFormat(val label: String, val pattern: String) {
    DAY_DATE("SUN, 20 DEC", "EEE, d MMM"),
    FULL_DAY_DATE("SUNDAY, 20 DEC", "EEEE, d MMM"),
    DATE_YEAR("20 DEC 2026", "d MMM yyyy"),
    NUMERIC("20/12 SUN", "dd/MM EEE"),
}

@Serializable
enum class DailyDotDensity(val label: String, val ringDots: Int, val barSegments: Int, val arcDots: Int) {
    COMPACT("Low", 20, 10, 13),
    BALANCED("Medium", 28, 14, 17),
    DENSE("High", 36, 18, 23),
}

@Serializable
enum class DailyTempUnit(val label: String, val symbol: String) {
    CELSIUS("Celsius", "°C"),
    FAHRENHEIT("Fahrenheit", "°F");

    fun degrees(tempC: Double): Int = when (this) {
        CELSIUS -> tempC.roundToInt()
        FAHRENHEIT -> (tempC * 9.0 / 5.0 + 32.0).roundToInt()
    }
}

@Serializable
enum class AirQualityStandard(val label: String, val shortLabel: String) {
    INDIA_NAQI("India AQI", "INDIA AQI"),
    US_EPA("US AQI", "US AQI"),
}

@Serializable
data class NothingDailyConfig(
    val theme: NothingDailyTheme = NothingDailyTheme.SYSTEM_ADAPTIVE,
    val clockFormat: DailyClockFormat = DailyClockFormat.AUTO,
    val dateFormat: DailyDateFormat = DailyDateFormat.DAY_DATE,
    val dotDensity: DailyDotDensity = DailyDotDensity.BALANCED,
    val tempUnit: DailyTempUnit = DailyTempUnit.CELSIUS,
    val aqiStandard: AirQualityStandard = AirQualityStandard.INDIA_NAQI,
    val showCityName: Boolean = true,
    val backgroundOpacity: Float = 1.0f,
    val cornerRadiusDp: Float = 24f,
) {
    fun normalized(): NothingDailyConfig = copy(
        backgroundOpacity = backgroundOpacity.coerceIn(0.15f, 1.0f),
        cornerRadiusDp = cornerRadiusDp.coerceIn(12f, 32f),
    )
}

data class AqiReading(
    val value: Int,
    val category: String,
    val severityLevel: Int,
    val isWarning: Boolean,
    val severityGlyph: String,
) {
    val gaugeFraction: Float get() = (value / 500f).coerceIn(0.03f, 1f)
}

/**
 * Evaluates real AQI scores using official CPCB India NAQI breakpoints or US EPA AQI,
 * returning category labels and non-color severity indicators.
 */
object AqiEvaluator {
    fun convertTemp(tempC: Double, unit: DailyTempUnit): Int = unit.degrees(tempC)

    fun evaluate(
        standard: AirQualityStandard,
        usAqi: Int?,
        pm25: Double?,
        pm10: Double?,
        no2: Double?,
        o3: Double?,
    ): AqiReading? = when (standard) {
        AirQualityStandard.INDIA_NAQI -> {
            val subIndices = listOfNotNull(
                pm25?.let { linearIndex(it, INDIA_PM25) },
                pm10?.let { linearIndex(it, INDIA_PM10) },
                no2?.let { linearIndex(it, INDIA_NO2) },
                o3?.let { linearIndex(it, INDIA_O3) },
            )
            val aqi = subIndices.maxOrNull() ?: usAqi
            aqi?.let { classifyIndia(it) }
        }
        AirQualityStandard.US_EPA -> {
            val aqi = usAqi ?: pm25?.let { linearIndex(it, US_PM25) }
            aqi?.let { classifyUs(it) }
        }
    }

    private fun classifyIndia(aqi: Int): AqiReading {
        val clamped = aqi.coerceIn(0, 500)
        return when {
            clamped <= 50 -> AqiReading(clamped, "Good", 0, false, "LVL 1")
            clamped <= 100 -> AqiReading(clamped, "Satisfactory", 1, false, "LVL 2")
            clamped <= 200 -> AqiReading(clamped, "Moderate", 2, false, "LVL 3")
            clamped <= 300 -> AqiReading(clamped, "Poor", 3, true, "! LVL 4")
            clamped <= 400 -> AqiReading(clamped, "Very Poor", 4, true, "!! LVL 5")
            else -> AqiReading(clamped, "Severe", 5, true, "!!! LVL 6")
        }
    }

    private fun classifyUs(aqi: Int): AqiReading {
        val clamped = aqi.coerceIn(0, 500)
        return when {
            clamped <= 50 -> AqiReading(clamped, "Good", 0, false, "LVL 1")
            clamped <= 100 -> AqiReading(clamped, "Moderate", 1, false, "LVL 2")
            clamped <= 150 -> AqiReading(clamped, "Sensitive", 2, true, "! LVL 3")
            clamped <= 200 -> AqiReading(clamped, "Unhealthy", 3, true, "! LVL 4")
            clamped <= 300 -> AqiReading(clamped, "Very Unhealthy", 4, true, "!! LVL 5")
            else -> AqiReading(clamped, "Hazardous", 5, true, "!!! LVL 6")
        }
    }

    private fun linearIndex(c: Double, bp: Array<DoubleArray>): Int {
        val v = c.coerceAtLeast(0.0)
        for (row in bp) {
            val cLo = row[0]
            val cHi = row[1]
            val iLo = row[2]
            val iHi = row[3]
            if (v <= cHi) {
                val raw = ((iHi - iLo) / (cHi - cLo).coerceAtLeast(0.001)) * (v - cLo) + iLo
                return raw.roundToInt().coerceIn(0, 500)
            }
        }
        return 500
    }

    private val INDIA_PM25 = arrayOf(
        doubleArrayOf(0.0, 30.0, 0.0, 50.0),
        doubleArrayOf(30.0, 60.0, 51.0, 100.0),
        doubleArrayOf(60.0, 90.0, 101.0, 200.0),
        doubleArrayOf(90.0, 120.0, 201.0, 300.0),
        doubleArrayOf(120.0, 250.0, 301.0, 400.0),
        doubleArrayOf(250.0, 380.0, 401.0, 500.0),
    )
    private val INDIA_PM10 = arrayOf(
        doubleArrayOf(0.0, 50.0, 0.0, 50.0),
        doubleArrayOf(50.0, 100.0, 51.0, 100.0),
        doubleArrayOf(100.0, 250.0, 101.0, 200.0),
        doubleArrayOf(250.0, 350.0, 201.0, 300.0),
        doubleArrayOf(350.0, 430.0, 301.0, 400.0),
        doubleArrayOf(430.0, 600.0, 401.0, 500.0),
    )
    private val INDIA_NO2 = arrayOf(
        doubleArrayOf(0.0, 40.0, 0.0, 50.0),
        doubleArrayOf(40.0, 80.0, 51.0, 100.0),
        doubleArrayOf(80.0, 180.0, 101.0, 200.0),
        doubleArrayOf(180.0, 280.0, 201.0, 300.0),
        doubleArrayOf(280.0, 400.0, 301.0, 400.0),
        doubleArrayOf(400.0, 600.0, 401.0, 500.0),
    )
    private val INDIA_O3 = arrayOf(
        doubleArrayOf(0.0, 50.0, 0.0, 50.0),
        doubleArrayOf(50.0, 100.0, 51.0, 100.0),
        doubleArrayOf(100.0, 168.0, 101.0, 200.0),
        doubleArrayOf(168.0, 208.0, 201.0, 300.0),
        doubleArrayOf(208.0, 748.0, 301.0, 400.0),
        doubleArrayOf(748.0, 1000.0, 401.0, 500.0),
    )
    private val US_PM25 = arrayOf(
        doubleArrayOf(0.0, 9.0, 0.0, 50.0),
        doubleArrayOf(9.1, 35.4, 51.0, 100.0),
        doubleArrayOf(35.5, 55.4, 101.0, 150.0),
        doubleArrayOf(55.5, 125.4, 151.0, 200.0),
        doubleArrayOf(125.5, 225.4, 201.0, 300.0),
        doubleArrayOf(225.5, 500.4, 301.0, 500.0),
    )
}

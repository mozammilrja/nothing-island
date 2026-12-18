package dev.island.model

import kotlinx.serialization.Serializable

/** Percentages reported independently by the buds and charging case. Null means not reported. */
data class EarbudBattery(val left: Int? = null, val right: Int? = null, val case: Int? = null)

/** Silhouettes available for the Bluetooth connection card. */
enum class AccessoryShape { REALME_AIR, NOTHING_EAR, STEM, EARBUDS, HEADPHONES, SPEAKER }

/** Colour choices for the accessory drawing. */
@Serializable
enum class AccessoryFinish { TITANIUM, SILVER_BLUE, WHITE, BLACK, YELLOW, BLUE, GREEN, RED, SILVER, GRAY }

/** An illustration selected from the Bluetooth name and device class. */
data class AccessoryStyle(val shape: AccessoryShape, val finish: AccessoryFinish) {
    companion object {
        private val separators = Regex("""[^\p{L}\p{N}]+""")
        private val realme = Regex("""\b(?:realme *)?buds *air *6 *pro\b""")
        private val nothing = Regex("""\bnothing *ear(?: *[12])?\b""")
        private val headphones = Regex("""\b(?:air *pods *max|headphones?|over ear|wh *1000xm\d+|beats (?:solo|studio) *\d*)\b""")
        private val speaker = Regex("""\b(?:speakers?|soundbar|jbl (?:flip|go|charge|clip|xtreme|boombox) *\d*)\b""")
        private val airPods = Regex("""\bair *pods(?: *pro)? *\d*\b""")
        private val stems = Regex("""\b(?:galaxy *buds *3|oneplus *buds|realme *buds *air *\d+)\b""")
        private val buds = Regex("""\b(?:galaxy *buds|pixel *buds|earbuds|buds|wf *1000xm) *\d*\b""")
        private val colour = Regex("""\b(silver *blue|titanium(?: twilight)?|white|black|yellow|blue|green|red|silver|gr[ae]y)\b""")

        /**
         * Prefer a recognised device name over a local nickname. Bluetooth often omits the finish,
         * so use the selected Air6 Pro colour or a neutral illustration when no colour is given.
         */
        fun resolve(
            modelName: String?,
            alias: String?,
            fallback: AccessoryShape = AccessoryShape.EARBUDS,
            realmeFinish: AccessoryFinish = AccessoryFinish.TITANIUM,
        ): AccessoryStyle {
            val names = listOfNotNull(modelName, alias).map { it.lowercase().replace(separators, " ").trim() }
            val shape = names.firstNotNullOfOrNull { name ->
                when {
                    realme.containsMatchIn(name) -> AccessoryShape.REALME_AIR
                    nothing.containsMatchIn(name) -> AccessoryShape.NOTHING_EAR
                    headphones.containsMatchIn(name) -> AccessoryShape.HEADPHONES
                    speaker.containsMatchIn(name) -> AccessoryShape.SPEAKER
                    airPods.containsMatchIn(name) || stems.containsMatchIn(name) -> AccessoryShape.STEM
                    buds.containsMatchIn(name) -> AccessoryShape.EARBUDS
                    else -> null
                }
            } ?: fallback
            val finish = names.firstNotNullOfOrNull { name ->
                // Avoid interpreting a possessive name like "Black's AirPods" as a finish.
                val word = colour.findAll(name).firstOrNull { !name.startsWith(" s ", it.range.last + 1) }?.value
                when (word) {
                    null -> null
                    "titanium twilight" -> AccessoryFinish.TITANIUM
                    "silver blue", "silverblue" -> AccessoryFinish.SILVER_BLUE
                    "grey" -> AccessoryFinish.GRAY
                    else -> AccessoryFinish.valueOf(word.uppercase())
                }
            } ?: when (shape) {
                AccessoryShape.REALME_AIR -> realmeFinish
                AccessoryShape.NOTHING_EAR -> AccessoryFinish.WHITE
                AccessoryShape.STEM -> if (names.any(airPods::containsMatchIn)) AccessoryFinish.WHITE else AccessoryFinish.GRAY
                else -> AccessoryFinish.GRAY
            }
            return AccessoryStyle(shape, finish)
        }
    }
}

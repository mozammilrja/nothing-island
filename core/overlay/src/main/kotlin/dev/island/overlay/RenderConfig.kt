package dev.island.overlay

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import dev.island.model.WaveformStyle

/** Camera hole geometry in screen pixels for the current rotation. */
data class CutoutGeometry(val cx: Float, val cy: Float, val r: Float, val screenW: Int, val screenH: Int, val detected: Boolean) {
    companion object {
        /**
         * Where the island goes for a camera cutout reported by Android (or null when there is none).
         * A centre camera: around it. A camera near a corner (or none): a plain pill at the top centre, at the
         * camera's height; wrapping a corner camera would push the island off the screen.
         */
        private const val MAX_RADIUS_DP = 20f

        fun forCutout(cutoutCx: Float?, cutoutCy: Float, cutoutR: Float, screenW: Int, screenH: Int, density: Float): CutoutGeometry {
            val centred = cutoutCx != null && kotlin.math.abs(cutoutCx - screenW / 2f) <= screenW * 0.15f
            // A wide notch reads as a huge "hole": cap the size so the pill stays a pill.
            val r = cutoutR.coerceAtMost(MAX_RADIUS_DP * density)
            return when {
                centred -> CutoutGeometry(cutoutCx!!, cutoutCy, r, screenW, screenH, true)
                cutoutCx != null -> CutoutGeometry(screenW / 2f, cutoutCy, 10 * density, screenW, screenH, false)
                else -> CutoutGeometry(screenW / 2f, 14 * density, 10 * density, screenW, screenH, false)
            }
        }
    }
}

/** Visual options from settings. */
data class RenderConfig(
    val scale: Float = 1f,
    val expandedMarginDp: Int = 10,
    val outline: Boolean = false,
    /** Accent for non-semantic alerts (recording dot, error mark, badge, red activity accents); null = none (ink). */
    val alertAccent: Int? = 0xFFD71921.toInt(),
    val dotDigits: Boolean = true,
    val reducedMotion: Boolean = false,
    val bounciness: Float = 0.3f,
    val speed: Float = 1f,
    val waveform: WaveformStyle = WaveformStyle.BARS,
    val showArt: Boolean = true,
    val showProgress: Boolean = true,
    val showActions: Boolean = true,
    /** 0 = display refresh rate. */
    val maxFps: Int = 0,
    /** Padlock on the idle pill while the phone is locked. */
    val showLock: Boolean = false,
    /** Colours for expanded cards. The compact island and bubble always use [IslandPalette.Black]. */
    val expandedPalette: IslandPalette = IslandPalette.Black,
    /**
     * The app theme's colour for highlights on the (black) island: progress bars and the main button. Null = ink.
     * Semantic colours (call green/red, timer orange, charging) are never replaced.
     */
    val themeAccent: Int? = null,
)

/**
 * Island colours. The compact pill is always [Black] so it blends with the camera; expanded cards may use another
 * palette chosen in Appearance (the camera area stays black inside a light card).
 */
data class IslandPalette(
    val surface: Int,
    val text: Int,
    /** Secondary text: app names, captions, elapsed time. */
    val secondary: Int,
    /** Body text under titles. */
    val body: Int,
    /** Neutral button and tile background. */
    val button: Int,
    /** Avatar placeholder background. */
    val avatar: Int,
    val light: Boolean,
) {
    /** Accents are tuned for black; on light cards bright ones are darkened so text and glyphs stay readable. */
    fun accent(argb: Int): Int = if (!light) argb else when (argb) {
        0xFF34C759.toInt() -> 0xFF1F7A35.toInt()
        0xFFFF9F0A.toInt() -> 0xFFB45309.toInt()
        0xFFFFD60A.toInt() -> 0xFF8A6A00.toInt()
        else -> argb
    }

    companion object {
        val Black = IslandPalette(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF98989F.toInt(), 0xFFC7C7CC.toInt(), 0xFF2C2C2E.toInt(), 0xFF3A3A3C.toInt(), false)
        /** App dark theme surfaces (spec tokens: surface #181818, elevated #242424). */
        val Dark = IslandPalette(0xFF181818.toInt(), 0xFFFFFFFF.toInt(), 0xFF858585.toInt(), 0xFFB3B3B3.toInt(), 0xFF2E2E2E.toInt(), 0xFF333333.toInt(), false)
        /** App light theme surfaces (spec tokens: surface #FFFFFF, elevated #EDEDED, text #111111). */
        val Light = IslandPalette(0xFFFFFFFF.toInt(), 0xFF111111.toInt(), 0xFF666666.toInt(), 0xFF555555.toInt(), 0xFFEDEDED.toInt(), 0xFFD9D9D9.toInt(), true)
        /** Maximum contrast: black card, pure white text everywhere. */
        val HighContrast = IslandPalette(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF3A3A3A.toInt(), 0xFF3A3A3A.toInt(), false)
    }
}

/** Supplies icons and images referenced by key from activities. */
interface ImageSource {
    fun icon(key: String): Drawable?
    fun image(key: String): Bitmap?
}

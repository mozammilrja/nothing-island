package dev.island.overlay

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import dev.island.model.WaveformStyle

/** Camera hole geometry in screen pixels for the current rotation. */
data class CutoutGeometry(val cx: Float, val cy: Float, val r: Float, val screenW: Int, val screenH: Int, val detected: Boolean)

/** Visual options from settings. */
data class RenderConfig(
    val scale: Float = 1f,
    val expandedMarginDp: Int = 10,
    val outline: Boolean = false,
    val redAccent: Boolean = true,
    val dotDigits: Boolean = true,
    val reducedMotion: Boolean = false,
    val bounciness: Float = 0.3f,
    val speed: Float = 1f,
    val waveform: WaveformStyle = WaveformStyle.DOTS,
    val showArt: Boolean = true,
    val showProgress: Boolean = true,
    val showActions: Boolean = true,
    /** 0 = display refresh rate. */
    val maxFps: Int = 0,
)

/** Supplies icons and images referenced by key from activities. */
interface ImageSource {
    fun icon(key: String): Drawable?
    fun image(key: String): Bitmap?
}

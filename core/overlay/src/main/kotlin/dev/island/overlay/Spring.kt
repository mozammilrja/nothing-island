package dev.island.overlay

import android.animation.TimeInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sqrt

/** Damped harmonic spring as an interpolator. [zeta] < 1 overshoots; [response] is the period in seconds. */
class Spring(private val zeta: Double, private val response: Double) : TimeInterpolator {
    /** Time until the motion has settled (amplitude below 0.1%). */
    val settleSeconds: Double = (6.9 / (zeta * 2 * PI / response)).coerceIn(0.2, 1.6)

    override fun getInterpolation(f: Float): Float {
        val t = f * settleSeconds
        val w0 = 2 * PI / response
        if (zeta >= 1.0) return (1 - exp(-w0 * t) * (1 + w0 * t)).toFloat()
        val wd = w0 * sqrt(1 - zeta * zeta)
        return (1 - exp(-zeta * w0 * t) * (cos(wd * t) + zeta * w0 / wd * kotlin.math.sin(wd * t))).toFloat()
    }

    companion object {
        /** Builds the expand/collapse springs from user settings. */
        fun of(bounciness: Float, speed: Float, growing: Boolean): Spring {
            val b = bounciness.coerceIn(0f, 1f)
            val zeta = if (growing) 1.0 - 0.55 * b else 1.0 - 0.25 * b
            val response = (if (growing) 0.5 else 0.42) / speed.coerceIn(0.3f, 3f)
            return Spring(zeta, response)
        }
    }
}

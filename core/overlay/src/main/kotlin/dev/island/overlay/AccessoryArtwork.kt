package dev.island.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import dev.island.model.AccessoryFinish
import dev.island.model.AccessoryShape
import dev.island.model.AccessoryStyle

/** The components of an earbud set that can each have a battery reading. */
enum class AccessoryPart { LEFT, RIGHT, CASE }

/** Local illustrations shared by the camera island, compact alerts and the optional bottom card. */
class AccessoryArtwork {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val batteryPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bounds = RectF()
    private var last: AccessoryStyle? = null
    // One image per component, plus the complete accessory used in the compact pill.
    private val icons = arrayOfNulls<Bitmap>(AccessoryPart.entries.size + 1)

    fun draw(canvas: Canvas, style: AccessoryStyle, x: Float, y: Float, size: Float, alpha: Int = 255) {
        drawImage(canvas, style, null, x, y, size, alpha)
    }

    /** Draw one bud or the closed charging case, centred inside the given square. */
    fun drawPart(canvas: Canvas, style: AccessoryStyle, part: AccessoryPart, x: Float, y: Float, size: Float, alpha: Int = 255) {
        drawImage(canvas, style, part, x, y, size, alpha)
    }

    private fun drawImage(canvas: Canvas, style: AccessoryStyle, part: AccessoryPart?, x: Float, y: Float, size: Float, alpha: Int) {
        if (size <= 0 || alpha == 0) return
        // Rasterise once per change of accessory. The animation only scales and fades the image.
        if (last != style) {
            icons.fill(null)
            last = style
        }
        val slot = part?.ordinal ?: icons.lastIndex
        val image = icons[slot] ?: run {
            val pixels = if (part == null) 384 else 240
            val bitmap = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888)
            val c = Canvas(bitmap)
            c.scale(pixels / 100f, pixels / 100f)
            illustrate(c, style, part)
            icons[slot] = bitmap
            bitmap
        }
        bounds.set(x - size / 2, y - size / 2, x + size / 2, y + size / 2)
        paint.alpha = alpha
        canvas.drawBitmap(image, null, bounds, paint)
    }

    /** Draw a battery centred on (x, y). An unknown reading has a neutral outline and no fill. */
    fun drawBattery(c: Canvas, x: Float, y: Float, width: Float, level: Float?, outline: Int, tint: Int, alpha: Int = 255) {
        val p = batteryPaint
        c.save()
        c.translate(x, y)
        c.scale(width / 36f, width / 36f)
        p.color = outline
        p.alpha = alpha
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f
        c.drawRoundRect(-17f, -8f, 13.5f, 8f, 4.5f, 4.5f, p)
        p.style = Paint.Style.FILL
        c.drawRoundRect(15.5f, -3.2f, 18f, 3.2f, 1.2f, 1.2f, p)
        if (level != null && level > 0f) {
            p.color = tint
            p.alpha = alpha
            c.drawRoundRect(-14.5f, -5.5f, -14.5f + 25.5f * level.coerceAtMost(1f), 5.5f, 2.25f, 2.25f, p)
        }
        c.restore()
    }

    private fun illustrate(c: Canvas, style: AccessoryStyle, part: AccessoryPart?) {
        val base = when (style.finish) {
            AccessoryFinish.TITANIUM -> 0xFF837F76
            AccessoryFinish.SILVER_BLUE -> 0xFF9FBBD6
            AccessoryFinish.WHITE -> 0xFFF5F6F9
            AccessoryFinish.BLACK -> 0xFF35363A
            AccessoryFinish.YELLOW -> 0xFFFFDA24
            AccessoryFinish.BLUE -> 0xFF4479CC
            AccessoryFinish.GREEN -> 0xFF65A087
            AccessoryFinish.RED -> 0xFFD63840
            AccessoryFinish.SILVER -> 0xFFC8CBCF
            AccessoryFinish.GRAY -> 0xFF777D87
        }.toInt()
        fun shade(tone: Float): Int {
            fun channel(v: Int) = (v + (if (tone > 0) 255 - v else v) * tone).toInt()
            return Color.rgb(channel(Color.red(base)), channel(Color.green(base)), channel(Color.blue(base)))
        }
        val light = shade(0.65f)
        val dark = shade(-0.7f)
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 0.9f
            color = shade(0.24f)
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun solid(color: Int): Paint = p.apply { shader = null; this.color = color }
        fun gloss(x: Float, y: Float, r: Float): Paint = p.apply {
            color = Color.WHITE
            shader = RadialGradient(x, y, r, intArrayOf(light, base, dark), floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP)
        }
        if (part == AccessoryPart.CASE) {
            val shell = Path().apply {
                when (style.shape) {
                    AccessoryShape.REALME_AIR -> {
                        moveTo(50f, 13f)
                        cubicTo(82f, 13f, 97f, 26f, 97f, 47f)
                        cubicTo(97f, 73f, 81f, 87f, 50f, 87f)
                        cubicTo(19f, 87f, 3f, 73f, 3f, 47f)
                        cubicTo(3f, 26f, 18f, 13f, 50f, 13f)
                        close()
                    }
                    AccessoryShape.NOTHING_EAR -> addRoundRect(9f, 9f, 91f, 91f, 19f, 19f, Path.Direction.CW)
                    else -> addRoundRect(4f, 15f, 96f, 85f, 26f, 26f, Path.Direction.CW)
                }
            }
            // A satin body and a brighter lid with a recessed seam that follows the front curve.
            p.shader = RadialGradient(42f, 34f, 62f,
                intArrayOf(shade(0.52f), shade(0.1f), shade(-0.24f), dark),
                floatArrayOf(0f, 0.51f, 0.73f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(shell, p)
            c.save()
            c.clipPath(shell)
            val seam = Path().apply {
                moveTo(0f, 36f)
                cubicTo(22f, 42f, 78f, 42f, 100f, 36f)
            }
            val lid = Path(seam).apply { lineTo(100f, 0f); lineTo(0f, 0f); close() }
            p.shader = LinearGradient(0f, 0f, 100f, 0f,
                intArrayOf(dark, shade(0.22f), light, shade(0.25f), base, shade(-0.48f)),
                floatArrayOf(0f, 0.12f, 0.28f, 0.48f, 0.8f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(lid, p)
            p.shader = LinearGradient(0f, 11f, 0f, 41f,
                intArrayOf(0x77000000, 0x55FFFFFF, 0x00FFFFFF, 0x44000000),
                floatArrayOf(0f, 0.2f, 0.54f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(lid, p)
            edge.color = light
            edge.strokeWidth = 3.5f
            c.drawPath(seam, edge)
            edge.color = dark
            edge.strokeWidth = 2.2f
            c.drawPath(seam, edge)
            c.restore()
            edge.color = shade(0.3f)
            edge.strokeWidth = 1f
            c.drawPath(shell, edge)
            c.drawCircle(50f, 54f, 2.4f, solid(dark))
            c.drawCircle(50f, 54f, 1.25f, solid(0xFFFAF8EF.toInt()))
            return
        }
        if (style.shape == AccessoryShape.SPEAKER) {
            c.drawRoundRect(16f, 5f, 84f, 95f, 16f, 16f, gloss(25f, 10f, 100f))
            for ((y, r) in listOf(29f to 13f, 65f to 23f)) {
                c.drawCircle(50f, y, r, solid(dark))
                c.drawCircle(50f, y, r - 3, edge)
                c.drawCircle(50f, y, r / 2, gloss(45f, y - 5, r))
            }
            return
        }
        if (style.shape == AccessoryShape.HEADPHONES) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 10f
            c.drawArc(11f, 11f, 89f, 94f, 168f, 204f, false, gloss(35f, 0f, 95f))
            p.style = Paint.Style.FILL
        }
        repeat(2) { side ->
            if (part == AccessoryPart.LEFT && side == 1 || part == AccessoryPart.RIGHT && side == 0) return@repeat
            c.save()
            if (side == 1) { c.translate(100f, 0f); c.scale(-1f, 1f) }
            if (part != null) {
                // Both buds use the left half of the original illustration before mirroring.
                val scale = if (style.shape == AccessoryShape.EARBUDS) 1.3f else 1.08f
                c.translate(50f, 50f)
                c.scale(scale, scale)
                c.translate(-25f, -50f)
            }
            when (style.shape) {
                AccessoryShape.HEADPHONES -> {
                    c.rotate(-12f, 20f, 70f)
                    c.drawRoundRect(6f, 46f, 34f, 91f, 12f, 12f, gloss(8f, 51f, 42f))
                    c.drawRoundRect(23f, 45f, 36f, 92f, 6f, 6f, solid(shade(-0.3f)))
                    c.drawRoundRect(23f, 45f, 36f, 92f, 6f, 6f, edge)
                }
                AccessoryShape.EARBUDS -> {
                    c.rotate(-24f, 25f, 50f)
                    c.drawOval(1f, 43f, 25f, 66f, solid(shade(-0.35f)))
                    c.drawOval(6f, 22f, 46f, 77f, gloss(19f, 32f, 43f))
                    c.drawOval(6f, 22f, 46f, 77f, edge)
                    c.drawOval(16f, 29f, 42f, 61f, gloss(32f, 32f, 33f))
                    c.drawCircle(27f, 68f, 1.8f, solid(Color.BLACK))
                }
                AccessoryShape.REALME_AIR -> {
                    // Air6 Pro: silicone tip, oval shell, inset vent and a polished cylindrical stem.
                    c.rotate(9f, 27f, 29f)
                    c.drawOval(2f, 25f, 24f, 50f, gloss(9f, 30f, 24f))
                    c.drawOval(11f, 10f, 47f, 48f, gloss(21f, 12f, 40f))
                    c.drawOval(11f, 10f, 47f, 48f, edge)
                    p.shader = LinearGradient(26f, 0f, 42f, 0f,
                        intArrayOf(dark, light, shade(0.88f), base, dark, shade(0.34f), dark),
                        floatArrayOf(0f, .18f, .31f, .49f, .7f, .9f, 1f), Shader.TileMode.CLAMP)
                    c.drawRoundRect(26f, 24f, 42f, 91f, 3f, 3f, p)
                    c.drawRoundRect(26f, 24f, 42f, 91f, 3f, 3f, edge)
                    c.drawRoundRect(30f, 28f, 38f, 31f, 2f, 2f, solid(0xFF171719.toInt()))
                    c.drawLine(28f, 88f, 40f, 88f, edge)
                }
                AccessoryShape.NOTHING_EAR, AccessoryShape.STEM -> {
                    val transparent = style.shape == AccessoryShape.NOTHING_EAR
                    c.rotate(12f, 26f, 31f)
                    c.drawRoundRect(22f, 27f, 38f, 88f, 8f, 8f, gloss(27f, 56f, 39f))
                    if (transparent) {
                        c.drawRoundRect(22f, 27f, 38f, 88f, 8f, 8f, edge)
                        c.drawRoundRect(25f, 41f, 35f, 79f, 4f, 4f, solid(0xFF242528.toInt()))
                        c.drawCircle(30f, 72f, 3f, solid(if (side == 1) 0xFFEF2929.toInt() else Color.WHITE))
                    }
                    c.drawOval(5f, 12f, 46f, 52f, gloss(20f, 22f, 37f))
                    c.drawOval(5f, 12f, 46f, 52f, edge)
                    c.drawOval(10f, 24f, 21f, 40f, solid(0xFF212227.toInt()))
                    c.drawCircle(30f, 84f, 1.6f, solid(dark))
                }
                AccessoryShape.SPEAKER -> Unit
            }
            c.restore()
        }
    }
}

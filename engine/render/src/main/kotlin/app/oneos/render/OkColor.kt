package app.oneos.render

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Farbe in OKLCH: wahrgenommene Helligkeit, Buntheit und Farbton in Grad. */
data class Lch(val lightness: Float, val chroma: Float, val hue: Float) {
    fun toArgb(): Int = OkColor.toArgb(this)
}

/** Rechnet zwischen sRGB und OKLCH um. Nur dort bleiben Farbton und Helligkeit beim Mischen getrennt. */
object OkColor {
    private val toLinear = FloatArray(256) { index ->
        val value = index / 255f
        if (value <= 0.04045f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)
    }

    fun toLch(argb: Int): Lch {
        val r = toLinear[argb shr 16 and 0xFF]
        val g = toLinear[argb shr 8 and 0xFF]
        val b = toLinear[argb and 0xFF]
        val l = cbrt(0.41222147f * r + 0.53633254f * g + 0.051445995f * b)
        val m = cbrt(0.2119035f * r + 0.6806995f * g + 0.10739696f * b)
        val s = cbrt(0.08830246f * r + 0.28171884f * g + 0.6299787f * b)
        val a = 1.9779985f * l - 2.4285922f * m + 0.4505937f * s
        val bb = 0.025904037f * l + 0.78277177f * m - 0.80867577f * s
        val lightness = 0.21045426f * l + 0.7936178f * m - 0.004072047f * s
        return Lch(lightness, hypot(a, bb), normalizeHue(atan2(bb, a) * 180f / PI.toFloat()))
    }

    fun toArgb(color: Lch): Int {
        val rgb = toRgb(color)
        return (0xFF shl 24) or (byte(rgb[0]) shl 16) or (byte(rgb[1]) shl 8) or byte(rgb[2])
    }

    /** sRGB-Kanäle von 0 bis 1. Senkt die Buntheit so weit, dass die Farbe darstellbar ist. */
    fun toRgb(color: Lch): FloatArray {
        val lightness = color.lightness.coerceIn(0f, 1f)
        val chroma = color.chroma.coerceAtLeast(0f)
        val rgb = FloatArray(3)
        if (!convert(lightness, chroma, color.hue, rgb)) {
            var low = 0f
            var high = chroma
            repeat(12) {
                val middle = (low + high) / 2f
                if (convert(lightness, middle, color.hue, rgb)) low = middle else high = middle
            }
            convert(lightness, low, color.hue, rgb)
        }
        for (index in rgb.indices) rgb[index] = encode(rgb[index])
        return rgb
    }

    fun normalizeHue(hue: Float): Float = ((hue % 360f) + 360f) % 360f

    /** Kürzester Weg auf dem Farbkreis. */
    fun mix(from: Lch, to: Lch, fraction: Float): Lch {
        val delta = ((to.hue - from.hue + 540f) % 360f) - 180f
        // Unbunte Farben haben keinen sinnvollen Farbton, dann zählt nur der bunte Partner.
        val hue = when {
            from.chroma < NEUTRAL -> to.hue
            to.chroma < NEUTRAL -> from.hue
            else -> normalizeHue(from.hue + delta * fraction)
        }
        return Lch(
            from.lightness + (to.lightness - from.lightness) * fraction,
            from.chroma + (to.chroma - from.chroma) * fraction,
            hue,
        )
    }

    private fun convert(lightness: Float, chroma: Float, hue: Float, out: FloatArray): Boolean {
        val radians = hue * PI.toFloat() / 180f
        val a = chroma * cos(radians)
        val b = chroma * sin(radians)
        val l = (lightness + 0.39633778f * a + 0.21580376f * b).let { it * it * it }
        val m = (lightness - 0.105561346f * a - 0.06385417f * b).let { it * it * it }
        val s = (lightness - 0.08948418f * a - 1.2914855f * b).let { it * it * it }
        out[0] = 4.0767417f * l - 3.3077116f * m + 0.23096993f * s
        out[1] = -1.268438f * l + 2.6097574f * m - 0.34131938f * s
        out[2] = -0.0041960863f * l - 0.7034186f * m + 1.7076147f * s
        return out.all { it in -0.0005f..1.0005f }
    }

    private fun encode(linear: Float): Float {
        val value = linear.coerceIn(0f, 1f)
        return if (value <= 0.0031308f) value * 12.92f else 1.055f * value.pow(1f / 2.4f) - 0.055f
    }

    private fun byte(value: Float): Int = (value * 255f).roundToInt().coerceIn(0, 255)

    const val NEUTRAL = 0.03f
}

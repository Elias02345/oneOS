package app.oneos.render

import app.oneos.model.PixelImage
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Symbol, das auf gleiche optische Größe gebracht und nach seinem Schwerpunkt ausgerichtet ist.
 *
 * Kanäle liegen mit eingerechnetem Alpha als Werte von 0 bis 1 vor.
 */
class Glyph private constructor(
    internal val size: Int,
    internal val red: FloatArray,
    internal val green: FloatArray,
    internal val blue: FloatArray,
    internal val alpha: FloatArray,
    /** Mittlere Farbe der sichtbaren Fläche. */
    internal val average: Lch,
    /** Farbe der größten zusammengehörigen Helligkeitsstufe, meist die Grundform. */
    internal val dominant: Lch,
) {
    /** Verkleinerte Fassungen, jeweils halbe Kantenlänge. */
    private val levels: List<Glyph> by lazy {
        generateSequence(this) { if (it.size >= 96) it.halved() else null }.toList()
    }

    internal fun levelFor(target: Int): Glyph = levels.last { it.size >= target || it === this }

    private fun halved(): Glyph {
        val half = size / 2
        fun shrink(source: FloatArray) = FloatArray(half * half) { index ->
            val x = index % half * 2
            val y = index / half * 2
            val row = y * size
            (source[row + x] + source[row + x + 1] + source[row + size + x] + source[row + size + x + 1]) / 4f
        }
        return Glyph(half, shrink(red), shrink(green), shrink(blue), shrink(alpha), average, dominant)
    }

    companion object {
        private const val CANVAS = 512
        private const val VISIBLE = 24
        private const val LEVELS = 8

        /** Kantenlänge, die ein durchschnittlich gefülltes Symbol auf der Platte einnimmt. */
        private const val TARGET_EXTENT = 0.67f
        private const val MAX_EXTENT = 0.72f
        private const val MIN_EXTENT = 0.52f
        private const val TYPICAL_FILL = 0.62f

        /** Liefert `null`, wenn das Bild keine sichtbaren Pixel hat. */
        fun prepare(image: PixelImage): Glyph? {
            var left = image.width
            var top = image.height
            var right = -1
            var bottom = -1
            var mass = 0.0
            var massX = 0.0
            var massY = 0.0
            for (y in 0 until image.height) {
                for (x in 0 until image.width) {
                    val alpha = image.alphaAt(x, y)
                    if (alpha < VISIBLE) continue
                    left = min(left, x)
                    right = max(right, x)
                    top = min(top, y)
                    bottom = max(bottom, y)
                    mass += alpha
                    massX += alpha * (x + 0.5)
                    massY += alpha * (y + 0.5)
                }
            }
            if (right < 0) return null

            val width = right - left + 1f
            val height = bottom - top + 1f
            val extent = max(width, height)
            // Volle Flächen wirken größer als Linien, darum schrumpfen sie und dünne Symbole wachsen.
            val fill = sqrt((mass / 255.0 / (extent * extent)).toFloat())
            val balanced = TARGET_EXTENT * sqrt(TYPICAL_FILL / fill.coerceIn(0.2f, 1f))
            val scale = balanced.coerceIn(MIN_EXTENT, MAX_EXTENT) * CANVAS / extent

            val boxX = (left + right + 1) / 2f
            val boxY = (top + bottom + 1) / 2f
            val offsetX = opticalOffset((massX / mass).toFloat() - boxX, width)
            val offsetY = opticalOffset((massY / mass).toFloat() - boxY, height)
            return resample(image, scale, boxX + offsetX, boxY + offsetY)
        }

        /** Verschiebt nur zum Teil zum Schwerpunkt, sonst rutschen asymmetrische Symbole sichtbar zur Seite. */
        private fun opticalOffset(distance: Float, extent: Float): Float =
            (distance * 0.6f).coerceIn(-extent * 0.09f, extent * 0.09f)

        private fun resample(image: PixelImage, scale: Float, centerX: Float, centerY: Float): Glyph {
            val count = CANVAS * CANVAS
            val red = FloatArray(count)
            val green = FloatArray(count)
            val blue = FloatArray(count)
            val alpha = FloatArray(count)
            // Beim Verkleinern mehrere Quellpunkte mitteln, damit feine Kanten nicht flimmern.
            val taps = (1f / scale).toInt().coerceIn(1, 4)
            for (y in 0 until CANVAS) {
                for (x in 0 until CANVAS) {
                    val index = y * CANVAS + x
                    for (tapY in 0 until taps) {
                        for (tapX in 0 until taps) {
                            val sourceX = (x + (tapX + 0.5f) / taps - CANVAS / 2f) / scale + centerX - 0.5f
                            val sourceY = (y + (tapY + 0.5f) / taps - CANVAS / 2f) / scale + centerY - 0.5f
                            image.accumulate(sourceX, sourceY, index, red, green, blue, alpha)
                        }
                    }
                    val weight = 1f / (taps * taps)
                    red[index] *= weight
                    green[index] *= weight
                    blue[index] *= weight
                    alpha[index] *= weight
                }
            }
            val all = averageColor(red, green, blue, alpha) { true }
            val levels = FloatArray(LEVELS)
            for (index in alpha.indices) {
                if (alpha[index] > 0.5f) levels[level(red, green, blue, alpha, index)] += alpha[index]
            }
            val peak = levels.indices.maxBy { levels[it] }
            val dominant = averageColor(red, green, blue, alpha) { index ->
                alpha[index] > 0.5f && level(red, green, blue, alpha, index) == peak
            }
            return Glyph(CANVAS, red, green, blue, alpha, all, dominant)
        }

        /** Grobe Helligkeitsstufe. Luma genügt hier und spart die Umrechnung nach OKLCH. */
        private fun level(red: FloatArray, green: FloatArray, blue: FloatArray, alpha: FloatArray, index: Int): Int {
            val luma = (0.30f * red[index] + 0.59f * green[index] + 0.11f * blue[index]) / alpha[index]
            return (luma * LEVELS).toInt().coerceIn(0, LEVELS - 1)
        }

        private fun PixelImage.accumulate(
            x: Float,
            y: Float,
            index: Int,
            red: FloatArray,
            green: FloatArray,
            blue: FloatArray,
            alpha: FloatArray,
        ) {
            if (x <= -1f || y <= -1f || x >= width || y >= height) return
            val x0 = floor(x).toInt()
            val y0 = floor(y).toInt()
            val fractionX = x - x0
            val fractionY = y - y0
            for (dy in 0..1) {
                for (dx in 0..1) {
                    val px = x0 + dx
                    val py = y0 + dy
                    if (px !in 0 until width || py !in 0 until height) continue
                    val argb = pixels[py * width + px]
                    val share = (if (dx == 0) 1f - fractionX else fractionX) *
                        (if (dy == 0) 1f - fractionY else fractionY) * (argb ushr 24) / 255f
                    alpha[index] += share
                    red[index] += share * (argb shr 16 and 0xFF) / 255f
                    green[index] += share * (argb shr 8 and 0xFF) / 255f
                    blue[index] += share * (argb and 0xFF) / 255f
                }
            }
        }

        private inline fun averageColor(
            red: FloatArray,
            green: FloatArray,
            blue: FloatArray,
            alpha: FloatArray,
            include: (Int) -> Boolean,
        ): Lch {
            var r = 0f
            var g = 0f
            var b = 0f
            var a = 0f
            for (index in alpha.indices) {
                if (!include(index)) continue
                r += red[index]
                g += green[index]
                b += blue[index]
                a += alpha[index]
            }
            if (a == 0f) return Lch(0.5f, 0f, 0f)
            val argb = (0xFF shl 24) or ((r / a * 255).toInt() shl 16) or ((g / a * 255).toInt() shl 8) or
                (b / a * 255).toInt()
            return OkColor.toLch(argb)
        }
    }
}

package app.oneos.render

import app.oneos.model.PixelImage
import kotlin.math.abs

/** Findet die prägende Farbe eines Icons. */
object ColorAnalysis {
    private const val BUCKETS = 24
    private const val SAMPLES_PER_SIDE = 96

    /** Kleinere Anteile sind meist nur Kantenglättung zwischen zwei Flächen. */
    private const val MIN_SHARE = 0.12f
    private const val MIN_BUCKET_GAP = 2

    /** Prägende Farbe zuerst, danach weitere deutlich andere Farbtöne nach Gewicht. */
    fun palette(image: PixelImage, limit: Int = 4): List<Int> {
        val histogram = Histogram(image)
        if (histogram.opaque == 0f) return listOf(0xFF808080.toInt())
        val first = histogram.dominant()
            ?: return listOf(Lch(histogram.neutralLightness / histogram.opaque, 0f, 0f).toArgb())
        val chosen = mutableListOf(first)
        val candidates = (0 until BUCKETS).sortedByDescending { histogram.weights[it] }
        for (bucket in candidates) {
            if (chosen.size == limit || histogram.weights[bucket] < histogram.weights[first] * MIN_SHARE) break
            if (chosen.all { abs(it - bucket).let { gap -> minOf(gap, BUCKETS - gap) } >= MIN_BUCKET_GAP }) chosen += bucket
        }
        return chosen.map(histogram::color)
    }

    /** Bunte Flächen zählen mehr als weiße, graue und schwarze. Ohne bunte Fläche gewinnt der Mittelwert. */
    fun primaryColor(image: PixelImage): Int = palette(image, limit = 1).first()

    private class Histogram(image: PixelImage) {
        val weights = FloatArray(BUCKETS)
        private val lightness = FloatArray(BUCKETS)
        private val chroma = FloatArray(BUCKETS)
        private val hueOffset = FloatArray(BUCKETS)
        var opaque = 0f
        var neutralLightness = 0f

        init {
            val step = maxOf(1, maxOf(image.width, image.height) / SAMPLES_PER_SIDE)
            for (y in 0 until image.height step step) {
                for (x in 0 until image.width step step) add(image.pixels[y * image.width + x])
            }
        }

        private fun add(argb: Int) {
            val alpha = (argb ushr 24) / 255f
            if (alpha < 0.5f) return
            val color = OkColor.toLch(argb)
            opaque += alpha
            neutralLightness += color.lightness * alpha
            if (color.chroma < 0.05f) return
            val bucket = (color.hue / 360f * BUCKETS).toInt().coerceIn(0, BUCKETS - 1)
            val weight = alpha * color.chroma
            weights[bucket] += weight
            lightness[bucket] += color.lightness * weight
            chroma[bucket] += color.chroma * weight
            hueOffset[bucket] += (color.hue - bucketHue(bucket)) * weight
        }

        /** Nachbarn zählen mit, damit ein Farbton auf der Grenze zweier Fächer nicht verliert. */
        fun dominant(): Int? {
            val best = (0 until BUCKETS).maxBy { index ->
                weights[index] + 0.5f * (weights[(index + 1) % BUCKETS] + weights[(index + BUCKETS - 1) % BUCKETS])
            }
            return best.takeIf { weights[it] >= opaque * 0.004f }
        }

        fun color(bucket: Int): Int {
            val weight = weights[bucket]
            return Lch(lightness[bucket] / weight, chroma[bucket] / weight, bucketHue(bucket) + hueOffset[bucket] / weight).toArgb()
        }
    }

    /** Farbe als Text für den Prompt. */
    fun hex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

    fun hueDistance(first: Float, second: Float): Float = abs(((first - second + 540f) % 360f) - 180f)

    private fun bucketHue(bucket: Int) = (bucket + 0.5f) * 360f / BUCKETS
}

package app.oneos.render

import app.oneos.model.PixelImage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Farbe der Grundfläche eines Icons, oben und unten getrennt, damit Verläufe erhalten bleiben. */
data class Ground(val top: Int, val bottom: Int) {
    companion object {
        /** Icons ohne eigene Grundfläche liegen in One UI auf Weiß. */
        val WHITE = Ground(-1, -1)

        private const val RADIUS = 0.42f
        private const val STEPS = 180

        /**
         * Liest die Grundfläche aus der Hintergrundebene, wenn es sie gibt, sonst vom Rand des Icons.
         * Es zählt die häufigste Farbe, damit Teile des Symbols am Rand das Ergebnis nicht verfärben.
         */
        fun of(original: PixelImage, background: PixelImage?): Ground {
            val source = background ?: original
            val top = dominantOnArc(source, upper = true)
            val bottom = dominantOnArc(source, upper = false)
            return if (top == null || bottom == null) WHITE else Ground(top, bottom)
        }

        /** `null`, wenn der Bogen überwiegend durchsichtig ist, das Icon also keine Platte hat. */
        private fun dominantOnArc(image: PixelImage, upper: Boolean): Int? {
            val groups = HashMap<Int, IntArray>()
            var visible = 0
            val radius = min(image.width, image.height) * RADIUS
            for (step in 0 until STEPS) {
                val angle = (if (upper) PI else 0.0) + PI * (step + 0.5) / STEPS
                val x = (image.width / 2f + radius * cos(angle)).toInt().coerceIn(0, image.width - 1)
                val y = (image.height / 2f + radius * sin(angle)).toInt().coerceIn(0, image.height - 1)
                val argb = image.pixels[y * image.width + x]
                if (argb ushr 24 < 200) continue
                visible++
                val group = groups.getOrPut(argb and 0xE0E0E0) { IntArray(4) }
                group[0] += argb shr 16 and 0xFF
                group[1] += argb shr 8 and 0xFF
                group[2] += argb and 0xFF
                group[3]++
            }
            if (visible < STEPS / 2) return null
            val (r, g, b, count) = groups.values.maxBy { it[3] }
            return (0xFF shl 24) or (r / count shl 16) or (g / count shl 8) or (b / count)
        }
    }
}

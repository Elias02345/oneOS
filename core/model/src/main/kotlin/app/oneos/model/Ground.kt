package app.oneos.model

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Farbe der Grundfläche eines Icons, oben und unten getrennt, damit Verläufe erhalten bleiben. */
data class Ground(val top: Int, val bottom: Int) {
    private class Arc(val color: Int, val visible: Float, val share: Float)

    companion object {
        /** Icons ohne eigene Grundfläche liegen in One UI auf Weiß. */
        val WHITE = Ground(-1, -1)

        private const val RADIUS = 0.42f
        private const val CORNER = 0.33f
        private const val STEPS = 180
        private const val OPAQUE = 200

        /** Grundfläche für die Platte. [background] ist die Hintergrundebene eines adaptiven Icons. */
        fun of(original: PixelImage, background: PixelImage?): Ground {
            if (background == null) return find(original) ?: WHITE
            val top = arc(background, upper = true) ?: return WHITE
            val bottom = arc(background, upper = false) ?: return WHITE
            return Ground(top.color, bottom.color)
        }

        /**
         * Sucht die Grundfläche in einem fertigen Icon. Liefert `null` für freie Formen und bildhafte Icons:
         * Dort fehlen die Ecken, oder am Rand überwiegt keine einzelne Farbe.
         */
        fun find(image: PixelImage): Ground? {
            if (!hasCorners(image)) return null
            val top = arc(image, upper = true) ?: return null
            val bottom = arc(image, upper = false) ?: return null
            val even = listOf(top, bottom).all { it.visible > 0.8f && it.share > 0.55f }
            return if (even) Ground(top.color, bottom.color) else null
        }

        private fun hasCorners(image: PixelImage): Boolean = listOf(-CORNER, CORNER).all { dx ->
            listOf(-CORNER, CORNER).all { dy ->
                image.alphaAt(((0.5f + dx) * image.width).toInt(), ((0.5f + dy) * image.height).toInt()) >= OPAQUE
            }
        }

        /** Häufigste Farbe auf einem Halbkreis nahe am Rand, damit Teile des Symbols das Ergebnis nicht verfärben. */
        private fun arc(image: PixelImage, upper: Boolean): Arc? {
            val groups = HashMap<Int, IntArray>()
            var visible = 0
            val radius = min(image.width, image.height) * RADIUS
            for (step in 0 until STEPS) {
                val angle = (if (upper) PI else 0.0) + PI * (step + 0.5) / STEPS
                val x = (image.width / 2f + radius * cos(angle)).toInt().coerceIn(0, image.width - 1)
                val y = (image.height / 2f + radius * sin(angle)).toInt().coerceIn(0, image.height - 1)
                val argb = image.pixels[y * image.width + x]
                if (argb ushr 24 < OPAQUE) continue
                visible++
                val group = groups.getOrPut(argb and 0xE0E0E0) { IntArray(4) }
                group[0] += argb shr 16 and 0xFF
                group[1] += argb shr 8 and 0xFF
                group[2] += argb and 0xFF
                group[3]++
            }
            val (r, g, b, count) = groups.values.maxByOrNull { it[3] } ?: return null
            val color = (0xFF shl 24) or (r / count shl 16) or (g / count shl 8) or (b / count)
            return Arc(color, visible / STEPS.toFloat(), count / visible.toFloat())
        }
    }
}

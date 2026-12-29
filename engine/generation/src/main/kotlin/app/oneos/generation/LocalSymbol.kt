package app.oneos.generation

import app.oneos.model.Ground
import app.oneos.model.PixelImage
import kotlin.math.abs
import kotlin.math.max

/** Löst das Symbol eines Icons ohne Bildmodell aus seinem Grund. */
object LocalSymbol {
    /**
     * Bevorzugt [layer], meist die Vordergrundebene eines adaptiven Icons.
     * Fehlt sie oder füllt sie die Fläche, wird die Grundfläche des Originals entfernt.
     * Freie Formen und bildhafte Icons bleiben ganz, wie One UI sie auf eine weiße Platte legt.
     */
    fun extract(original: PixelImage, layer: PixelImage?): PixelImage =
        pad(layer?.takeIf(::isUsable) ?: Ground.find(original)?.let { cutOut(original, it) } ?: original)

    private fun isUsable(image: PixelImage): Boolean {
        val coverage = image.pixels.count { it ushr 24 > 96 } / image.pixels.size.toFloat()
        return coverage in 0.01f..0.60f
    }

    /** Macht die Grundfläche durchsichtig. Bei Verläufen zählt an jeder Stelle die passende Mischung aus oben und unten. */
    private fun cutOut(image: PixelImage, ground: Ground): PixelImage {
        val pixels = IntArray(image.pixels.size)
        for (y in 0 until image.height) {
            val color = mix(ground.top, ground.bottom, y / (image.height - 1f))
            for (x in 0 until image.width) {
                val index = y * image.width + x
                val argb = image.pixels[index]
                val keep = ((distance(argb, color) - 28) / 40f).coerceIn(0f, 1f)
                pixels[index] = (((argb ushr 24) * keep).toInt() shl 24) or (argb and 0xFFFFFF)
            }
        }
        // Einfarbige Icons blieben sonst leer.
        return if (pixels.count { it ushr 24 > 96 } < pixels.size / 100) image else PixelImage(image.width, image.height, pixels)
    }

    private fun mix(from: Int, to: Int, fraction: Float): Int {
        fun channel(shift: Int): Int {
            val start = from shr shift and 0xFF
            return (start + ((to shr shift and 0xFF) - start) * fraction).toInt() shl shift
        }
        return channel(16) or channel(8) or channel(0)
    }

    private fun distance(first: Int, second: Int): Int =
        max(
            abs((first shr 16 and 0xFF) - (second shr 16 and 0xFF)),
            max(abs((first shr 8 and 0xFF) - (second shr 8 and 0xFF)), abs((first and 0xFF) - (second and 0xFF))),
        )

    /** Gibt dem Symbol Luft zum Rand, wie es der Prompt vom Bildmodell verlangt. */
    private fun pad(image: PixelImage): PixelImage {
        val marginX = image.width / 8
        val marginY = image.height / 8
        val result = PixelImage(image.width + 2 * marginX, image.height + 2 * marginY)
        for (y in 0 until image.height) {
            image.pixels.copyInto(
                destination = result.pixels,
                destinationOffset = (y + marginY) * result.width + marginX,
                startIndex = y * image.width,
                endIndex = (y + 1) * image.width,
            )
        }
        return result
    }
}

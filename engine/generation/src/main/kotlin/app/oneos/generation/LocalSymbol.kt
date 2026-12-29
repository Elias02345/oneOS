package app.oneos.generation

import app.oneos.model.PixelImage
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Löst das Symbol eines Icons ohne Bildmodell aus seinem Grund. */
object LocalSymbol {
    /**
     * Bevorzugt [layer], meist die Vordergrundebene eines adaptiven Icons.
     * Fehlt sie oder füllt sie die Fläche, wird die Grundfläche des Originals entfernt.
     */
    fun extract(original: PixelImage, layer: PixelImage?): PixelImage = pad(layer?.takeIf(::isUsable) ?: cutOut(original))

    private fun isUsable(image: PixelImage): Boolean {
        val coverage = image.pixels.count { it ushr 24 > 96 } / image.pixels.size.toFloat()
        return coverage in 0.01f..0.60f
    }

    /** Macht die Farbe durchsichtig, die am Rand der sichtbaren Fläche überwiegt. */
    private fun cutOut(image: PixelImage): PixelImage {
        val ground = groundColor(image) ?: return image
        val pixels = IntArray(image.pixels.size) { index ->
            val argb = image.pixels[index]
            val keep = ((distance(argb, ground) - 28) / 40f).coerceIn(0f, 1f)
            val alpha = ((argb ushr 24) * keep).toInt()
            (alpha shl 24) or (argb and 0xFFFFFF)
        }
        val result = PixelImage(image.width, image.height, pixels)
        // Einfarbige Icons blieben sonst leer.
        return if (result.pixels.count { it ushr 24 > 96 } < pixels.size / 100) image else result
    }

    private fun groundColor(image: PixelImage): Int? {
        val votes = HashMap<Int, Int>()
        val radius = min(image.width, image.height) * 0.40f
        for (step in 0 until 360 step 2) {
            val angle = Math.toRadians(step.toDouble())
            val x = (image.width / 2f + radius * Math.cos(angle)).toInt()
            val y = (image.height / 2f + radius * Math.sin(angle)).toInt()
            val argb = image.pixels[y * image.width + x]
            if (argb ushr 24 < 128) continue
            votes.merge(argb and 0xF0F0F0, 1, Int::plus)
        }
        return votes.maxByOrNull { it.value }?.key?.or(0x080808)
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

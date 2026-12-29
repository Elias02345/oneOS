package app.oneos.render

import app.oneos.model.PixelImage

/** Grund, warum ein generiertes Bild kein brauchbares Symbol ist. */
enum class GlyphProblem { EMPTY, NO_TRANSPARENCY, CLIPPED }

/** Prüft generierte Bilder, bevor sie in ein Icon wandern. */
object GlyphInspector {
    private const val VISIBLE = 96
    private const val MIN_COVERAGE = 0.012f
    private const val MAX_COVERAGE = 0.93f
    private const val MAX_BORDER_CONTACT = 0.02f

    fun inspect(image: PixelImage): GlyphProblem? {
        val coverage = image.pixels.count { it ushr 24 > VISIBLE } / image.pixels.size.toFloat()
        if (coverage < MIN_COVERAGE) return GlyphProblem.EMPTY

        val contact = borderContact(image)
        return when {
            // Ein Bild mit deckendem Grund berührt fast den ganzen Rand.
            coverage > MAX_COVERAGE || contact > 0.6f -> GlyphProblem.NO_TRANSPARENCY
            contact > MAX_BORDER_CONTACT -> GlyphProblem.CLIPPED
            else -> null
        }
    }

    private fun borderContact(image: PixelImage): Float {
        val right = image.width - 1
        val bottom = image.height - 1
        var visible = 0
        for (x in 0..right) {
            if (image.alphaAt(x, 0) > VISIBLE) visible++
            if (image.alphaAt(x, bottom) > VISIBLE) visible++
        }
        for (y in 0..bottom) {
            if (image.alphaAt(0, y) > VISIBLE) visible++
            if (image.alphaAt(right, y) > VISIBLE) visible++
        }
        return visible / (2f * (image.width + image.height))
    }
}

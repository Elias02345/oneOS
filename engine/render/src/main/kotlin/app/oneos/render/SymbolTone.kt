package app.oneos.render

import app.oneos.model.Finish
import app.oneos.model.Material
import kotlin.math.abs

/** Passt die Farben eines Symbols an die Platte an, ohne seinen Farbton zu verlieren. */
internal class SymbolTone(private val look: Look, private val average: Lch, private val dominant: Lch) {
    private val tonalHue = if (look.finish == Finish.TINTED) {
        Lch(0f, 0.018f, Material.TINT_HUE)
    } else {
        OkColor.toLch(look.wallpaperColor).let { color -> Lch(0f, if (color.chroma < OkColor.NEUTRAL) 0.006f else 0.055f, color.hue) }
    }
    private val turn = look.material.hue
    private val neutral = average.chroma < OkColor.NEUTRAL

    private val brand = OkColor.toLch(look.brandColor)

    /** Weiße Symbole auf farbigem Grund verlören ohne diesen Grund ihre Markenfarbe, darum tragen sie sie selbst. */
    private val pale = dominant.chroma < 0.05f && dominant.lightness > 0.8f
    private val wearsBrand = pale && brand.chroma >= OkColor.NEUTRAL

    private val ground = OkColor.toLch(look.ground.top)

    /** Falls das Bildmodell das Symbol in der Farbe des Grunds gezeichnet hat, wäre es sonst unsichtbar. */
    private val standsOut: Boolean = look.keepsSymbol || run {
        val lightness = abs(dominant.lightness - ground.lightness)
        val apart = ColorAnalysis.hueDistance(dominant.hue, ground.hue) > 50f && minOf(dominant.chroma, ground.chroma) > 0.08f
        lightness > 0.17f || apart || abs(dominant.chroma - ground.chroma) > 0.12f
    }

    fun apply(argb: Int): Lch {
        val color = OkColor.toLch(argb)
        return when (look.finish) {
            Finish.ORIGINAL -> when {
                standsOut -> color.turned()
                ground.lightness > 0.72f -> colorize(color, 0.42f)
                else -> whiten(color)
            }
            Finish.NIGHT -> if (wearsBrand) colorize(color, 0.74f) else lighten(color, target = if (neutral) 0.90f else 0.72f)
            Finish.CLEAR -> when {
                wearsBrand -> colorize(color, 0.58f)
                // Weiß auf klarem Glas wäre unsichtbar.
                pale && brand.chroma < OkColor.NEUTRAL -> color.copy(lightness = 1.18f - color.lightness).let {
                    // Fast unsichtbares Glas liegt auf hellen und dunklen Hintergründen, darum rückt Schwarz zur Mitte.
                    it.copy(lightness = it.lightness + (0.58f - it.lightness) * ((look.transparency - 0.5f) / 0.35f).coerceIn(0f, 1f))
                }
                else -> settle(color)
            }
            Finish.TONAL, Finish.TINTED -> Lch(
                ((if (look.finish == Finish.TINTED) 0.95f else 0.86f) + (color.lightness - average.lightness) * 0.45f).coerceIn(0.58f, 0.985f),
                tonalHue.chroma,
                OkColor.normalizeHue(tonalHue.hue + turn),
            )
            Finish.SOFT -> whiten(color)
        }
    }

    /** Färbt die Hauptfläche in der Markenfarbe. Abweichende Teile werden weiß. */
    private fun colorize(color: Lch, lightness: Float): Lch {
        val offset = color.lightness - dominant.lightness
        val detail = ((abs(offset) - 0.16f) / 0.08f).coerceIn(0f, 1f)
        val main = Lch((lightness + offset * 0.3f).coerceIn(0.3f, 0.95f), brand.chroma.coerceAtLeast(0.10f), brand.hue).turned()
        return if (detail == 0f) main else OkColor.mix(main, Lch(0.98f, 0f, brand.hue), detail)
    }

    /** Rückt die Helligkeit in Richtung Weiß, bis das Symbol im Mittel hell genug ist. */
    private fun lighten(color: Lch, target: Float): Lch {
        if (average.lightness >= target) return color.turned()
        val factor = (1f - target) / (1f - average.lightness).coerceAtLeast(0.01f)
        return Lch(1f - (1f - color.lightness) * factor, color.chroma * 1.04f, color.hue).turned()
    }

    /** Dunkelt nur zu helle Symbole ab. Weiße Details im Inneren bleiben dabei hell. */
    private fun settle(color: Lch): Lch {
        if (average.lightness <= CLEAR_LIMIT) return color.turned()
        val factor = (CLEAR_LIMIT / average.lightness).coerceAtLeast(if (neutral) 0.70f else 0.80f)
        val hue = if (color.hue in 75f..115f) 75f else color.hue
        return Lch(color.lightness * factor, color.chroma * 1.25f, hue).turned()
    }

    /**
     * Die Hauptfläche wird mattweiß und behält feine Schattierungen. Deutlich hellere oder dunklere Teile
     * nehmen den Ton der Platte an, sonst verschwänden etwa Punkte in einer Sprechblase.
     */
    private fun whiten(color: Lch): Lch {
        val offset = color.lightness - dominant.lightness
        val detail = if (look.isMulticolor) {
            // In bunten Logos liegen die Farben selbst weit auseinander, Details sind dort nur weiße Stellen.
            ((color.lightness - 0.90f) / 0.05f).coerceIn(0f, 1f) * if (color.chroma < 0.05f) 1f else 0f
        } else {
            ((abs(offset) - 0.16f) / 0.08f).coerceIn(0f, 1f)
        }
        val inner = Lch(0.56f, if (brand.chroma < OkColor.NEUTRAL) 0f else brand.chroma.coerceIn(0.10f, 0.18f), brand.hue).turned()
        val white = Lch((0.99f + offset * 0.30f).coerceIn(0.90f, 1f), 0.003f, brand.hue)
        return if (detail == 0f) white else OkColor.mix(white, inner, detail)
    }

    private fun Lch.turned() = if (turn == 0f) this else copy(hue = OkColor.normalizeHue(hue + turn))

    private companion object {
        const val CLEAR_LIMIT = 0.68f
    }
}

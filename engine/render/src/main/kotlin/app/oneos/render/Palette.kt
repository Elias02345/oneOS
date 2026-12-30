package app.oneos.render

import app.oneos.model.Finish
import app.oneos.model.Ground
import app.oneos.model.Material

/** Alles, was das Aussehen eines Icons außer dem Symbol selbst bestimmt. */
data class Look(
    val finish: Finish,
    val material: Material,
    /** Prägende Farbe des Originals. */
    val brandColor: Int,
    /** Hauptfarbe des Hintergrundbilds, wichtig für [Finish.TONAL]. */
    val wallpaperColor: Int,
    /** Farben des Originals nach Gewicht, wichtig für [Finish.SOFT]. */
    val accents: List<Int> = emptyList(),
    /** Grundfläche des Originals, wichtig für [Finish.ORIGINAL]. */
    val ground: Ground = Ground(brandColor, brandColor),
    /** Das Symbol hebt sich schon durch die Wahl der Platte ab. */
    internal val keepsSymbol: Boolean = false,
) {
    internal val isMulticolor: Boolean get() = accents.size >= 3

    internal val transparency: Float get() = material.transparency ?: finish.transparency

    /**
     * Auf weißem Grund bleiben die Farben des Symbols immer unangetastet. Ist es selbst durchweg hell,
     * bekommt stattdessen die Platte einen zarten Ton der Markenfarbe.
     */
    internal fun withVisibleGround(glyph: Glyph): Look {
        if (finish != Finish.ORIGINAL || OkColor.toLch(ground.top).lightness <= 0.90f) return this
        val pale = listOf(glyph.dominant, glyph.average).all { it.lightness > 0.84f && it.chroma < 0.06f }
        if (!pale) return copy(keepsSymbol = true)
        val brand = OkColor.toLch(brandColor)
        val tint = Lch((glyph.dominant.lightness - 0.20f).coerceAtMost(0.74f), brand.chroma.coerceAtMost(0.075f), brand.hue).toArgb()
        return copy(ground = Ground(tint, tint), keepsSymbol = true)
    }
}

/** Fertig berechnete Farben für Platte und Kante. */
internal class Palette(
    val top: Lch,
    val bottom: Lch,
    /** Widerschein am unteren Rand. */
    val bounce: Lch,
    val rim: Lch,
    val shadow: Float,
    val symbolScale: Float = 1f,
    /** Farben der vier Ecken im Uhrzeigersinn ab links oben, nur für [Finish.SOFT]. */
    val corners: List<Lch>? = null,
) {
    companion object {
        fun of(look: Look): Palette {
            val shift = look.material.brightness
            val source = when (look.finish) {
                Finish.TONAL -> OkColor.toLch(look.wallpaperColor)
                Finish.TINTED -> Lch(0.6f, 0.13f, Material.TINT_HUE)
                else -> OkColor.toLch(look.brandColor)
            }
            val neutral = source.chroma < OkColor.NEUTRAL
            val hue = OkColor.normalizeHue(source.hue + look.material.hue)

            fun tone(lightness: Float, chroma: Float, turn: Float = 0f) =
                Lch((lightness + shift * 0.18f).coerceIn(0.03f, 0.985f), chroma, OkColor.normalizeHue(hue + turn))

            return when (look.finish) {
                Finish.ORIGINAL -> {
                    fun keep(argb: Int, lift: Float): Lch {
                        val color = OkColor.toLch(argb)
                        return Lch(
                            (color.lightness + lift + shift * 0.18f).coerceIn(0.10f, 0.995f),
                            color.chroma * 1.04f,
                            OkColor.normalizeHue(color.hue + look.material.hue),
                        )
                    }
                    val light = OkColor.toLch(look.ground.top).lightness > 0.9f
                    // Der Verlauf deutet nur Tiefe an, die Farbe selbst bleibt die des Originals.
                    Palette(
                        top = keep(look.ground.top, 0.045f),
                        bottom = keep(look.ground.bottom, if (light) -0.045f else -0.065f),
                        bounce = keep(look.ground.bottom, 0.03f),
                        rim = Lch(1f, 0f, 0f),
                        shadow = if (light) 0.18f else 0.34f,
                    )
                }

                Finish.NIGHT -> {
                    val chroma = if (neutral) 0.004f else 0.026f
                    Palette(
                        top = tone(0.215f, chroma),
                        bottom = tone(0.09f, chroma * 0.7f),
                        bounce = tone(0.30f, if (neutral) 0.006f else 0.075f),
                        rim = tone(0.80f, if (neutral) 0.01f else 0.12f),
                        shadow = 0.6f,
                    )
                }

                Finish.CLEAR -> {
                    val chroma = if (neutral) 0f else 0.014f
                    Palette(
                        top = tone(0.985f, chroma),
                        bottom = tone(0.90f, chroma * 1.6f),
                        bounce = tone(0.95f, if (neutral) 0f else 0.045f),
                        rim = Lch(1f, 0f, 0f),
                        shadow = 0.16f,
                    )
                }

                Finish.TONAL -> {
                    val chroma = if (neutral) 0.004f else source.chroma.coerceIn(0.045f, 0.085f)
                    Palette(
                        top = tone(0.40f, chroma),
                        bottom = tone(0.25f, chroma * 0.85f),
                        bounce = tone(0.50f, chroma * 1.1f),
                        rim = tone(0.93f, chroma * 0.6f),
                        shadow = 0.34f,
                    )
                }

                Finish.TINTED -> Palette(
                    top = tone(0.66f, 0.120f),
                    bottom = tone(0.50f, 0.135f),
                    bounce = tone(0.76f, 0.115f),
                    rim = tone(0.97f, 0.02f),
                    shadow = 0.36f,
                )

                Finish.SOFT -> {
                    val corners = softCorners(look, source, shift, look.material.hue)
                    Palette(
                        top = corners[0],
                        bottom = corners[2],
                        bounce = corners[3],
                        rim = Lch(1f, 0f, 0f),
                        shadow = 0.62f,
                        symbolScale = 1.02f,
                        corners = corners,
                    )
                }
            }
        }

        /** Bunte Originale behalten ihre Farben als Verlauf, einfarbige bekommen benachbarte Töne. */
        private fun softCorners(look: Look, source: Lch, shift: Float, turn: Float): List<Lch> {
            fun vivid(color: Lch, lift: Float, extra: Float = 0f): Lch {
                val neutral = color.chroma < OkColor.NEUTRAL
                val hue = OkColor.normalizeHue(color.hue + turn + extra)
                // Unter weißem Symbol darf auch Gelb nicht zu hell werden.
                val base = if (neutral) 0.42f else (brightest(hue) - 0.06f).coerceAtMost(0.74f)
                return Lch(
                    (base + lift + shift * 0.16f).coerceIn(0.12f, 0.88f),
                    if (neutral) 0.006f else color.chroma.coerceIn(0.14f, 0.21f),
                    hue,
                )
            }
            val others = look.accents.map(OkColor::toLch).filter { it.chroma >= OkColor.NEUTRAL }
            if (others.size >= 3) {
                return listOf(vivid(others[0], 0.05f), vivid(others[1], 0.02f), vivid(others[2], -0.04f), vivid(others.getOrElse(3) { others[1] }, -0.02f))
            }
            val warm = source.hue in 45f..125f
            val drift = if (warm) -18f else 14f
            val start = if (source.hue in 80f..125f) 82f - source.hue else 0f
            return listOf(
                vivid(source, 0.09f, start - drift * 0.6f),
                vivid(source, 0.03f, start),
                vivid(source, -0.11f, start + drift),
                vivid(source, -0.04f, start + drift * 0.4f),
            )
        }

        /** Helligkeit, bei der ein Farbton in sRGB am kräftigsten leuchtet. */
        private fun brightest(hue: Float): Float {
            val next = PEAKS.indexOfFirst { it.first > hue }.coerceAtLeast(1)
            val (fromHue, from) = PEAKS[next - 1]
            val (toHue, to) = PEAKS[next]
            return from + (to - from) * ((hue - fromHue) / (toHue - fromHue)).coerceIn(0f, 1f)
        }

        private val PEAKS = listOf(
            0f to 0.68f, 28f to 0.66f, 55f to 0.76f, 95f to 0.88f, 145f to 0.80f,
            195f to 0.82f, 255f to 0.68f, 300f to 0.66f, 330f to 0.70f, 360f to 0.68f,
        )
    }
}

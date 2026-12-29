package app.oneos.data

import app.oneos.render.ColorAnalysis
import app.oneos.render.OkColor

/** Wählt drei Icons mit möglichst verschiedenen Farben, damit die Proben etwas über das ganze Set sagen. */
object SamplePicker {
    const val COUNT = 3

    /** [round] blättert zu einer anderen Auswahl weiter. */
    fun pick(icons: List<IconEntity>, round: Int = 0): List<IconEntity> {
        val candidates = icons.filter { it.included }.ifEmpty { icons }
        if (candidates.size <= COUNT) return candidates
        val chosen = mutableListOf(candidates[(round * 7) % candidates.size])
        while (chosen.size < COUNT) {
            chosen += (candidates - chosen.toSet()).maxBy { candidate -> chosen.minOf { distance(candidate, it) } }
        }
        return chosen
    }

    private fun distance(first: IconEntity, second: IconEntity): Float {
        val a = OkColor.toLch(first.brandColor)
        val b = OkColor.toLch(second.brandColor)
        val bothColorful = a.chroma > OkColor.NEUTRAL && b.chroma > OkColor.NEUTRAL
        return if (bothColorful) ColorAnalysis.hueDistance(a.hue, b.hue) else 60f * kotlin.math.abs(a.chroma - b.chroma) / 0.1f
    }
}

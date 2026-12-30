package app.oneos.render

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt

/** Lage einer Scheibe im Icon, jeweils als Anteil der Kantenlänge. */
internal data class Place(val share: Float, val shiftX: Float = 0f, val shiftY: Float = 0f) {
    /** Größe gegenüber einer Scheibe, die das Icon füllt. */
    val scale: Float get() = share / PlateShape.PLATE_SHARE

    companion object {
        val FULL = Place(PlateShape.PLATE_SHARE)
        val INSET = Place(0.68f)
        val BACK = Place(0.80f, shiftX = 0.068f, shiftY = -0.068f)
        val FRONT = Place(0.80f, shiftX = -0.068f, shiftY = 0.068f)
    }
}

/**
 * Abstand zum Rand und Richtung nach außen für jeden Pixel einer Superellipse.
 *
 * Positive Abstände liegen innen. Die Näherung ist am Rand exakt genug für Kantenglättung und Licht.
 */
internal class PlateShape(val size: Int, val roundness: Float, val place: Place = Place.FULL) {
    val distance = FloatArray(size * size)
    val normalX = FloatArray(size * size)
    val normalY = FloatArray(size * size)

    init {
        val exponent = 2f + 5f * (1f - roundness).pow(1.5f)
        val half = size * place.share / 2f
        for (y in 0 until size) {
            val v = (y + 0.5f - size / 2f + size * (LIFT - place.shiftY)) / half
            val powV = abs(v).pow(exponent - 1f)
            for (x in 0 until size) {
                val u = (x + 0.5f - size / 2f - size * place.shiftX) / half
                val powU = abs(u).pow(exponent - 1f)
                val sum = powU * abs(u) + powV * abs(v)
                val index = y * size + x
                if (sum < 1e-6f) {
                    distance[index] = half
                    continue
                }
                val field = sum.pow(1f / exponent)
                val falloff = field.pow(exponent - 1f)
                val gradientX = powU * sign(u) / falloff
                val gradientY = powV * sign(v) / falloff
                val steepness = sqrt(gradientX * gradientX + gradientY * gradientY).coerceAtLeast(1e-4f)
                distance[index] = (1f - field) / steepness * half
                normalX[index] = gradientX / steepness
                normalY[index] = gradientY / steepness
            }
        }
    }

    companion object {
        /** Anteil der Platte an der Kantenlänge. Der Rest ist Platz für den Schatten. */
        const val PLATE_SHARE = 0.94f

        /** Die Platte sitzt etwas höher, damit der Schatten unten Platz hat. */
        const val LIFT = 0.006f
    }
}

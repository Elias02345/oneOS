package app.oneos.render

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Drei Durchgänge eines Mittelwertfilters. Das ergibt fast eine Gauß-Kurve bei fester Laufzeit. */
internal fun blur(source: FloatArray, size: Int, radius: Float): FloatArray {
    val reach = (radius * 0.6f).roundToInt()
    if (reach < 1) return source.copyOf()
    var current = source
    var target = FloatArray(source.size)
    var spare = FloatArray(source.size)
    repeat(3) {
        blurRows(current, spare, size, reach)
        blurColumns(spare, target, size, reach)
        val previous = current
        current = target
        target = if (previous === source) FloatArray(source.size) else previous
    }
    return current
}

private fun blurRows(source: FloatArray, target: FloatArray, size: Int, reach: Int) {
    val weight = 1f / (2 * reach + 1)
    for (y in 0 until size) {
        val row = y * size
        var sum = 0f
        for (x in 0..min(reach, size - 1)) sum += source[row + x]
        for (x in 0 until size) {
            target[row + x] = sum * weight
            if (x + reach + 1 < size) sum += source[row + x + reach + 1]
            if (x - reach >= 0) sum -= source[row + max(x - reach, 0)]
        }
    }
}

private fun blurColumns(source: FloatArray, target: FloatArray, size: Int, reach: Int) {
    val weight = 1f / (2 * reach + 1)
    val sums = FloatArray(size)
    for (y in 0..min(reach, size - 1)) for (x in 0 until size) sums[x] += source[y * size + x]
    for (y in 0 until size) {
        val row = y * size
        val entering = (y + reach + 1) * size
        val leaving = (y - reach) * size
        for (x in 0 until size) {
            target[row + x] = sums[x] * weight
            if (y + reach + 1 < size) sums[x] += source[entering + x]
            if (y - reach >= 0) sums[x] -= source[leaving + x]
        }
    }
}

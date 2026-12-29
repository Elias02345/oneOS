package app.oneos.generation

import app.oneos.model.PixelImage
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LocalSymbolTest {
    private val green = 0xFF1FA45A.toInt()
    private val dark = 0xFF26282C.toInt()

    private fun image(paint: (Int, Int) -> Int) = PixelImage(200, 200, IntArray(200 * 200) { paint(it % 200, it / 200) })

    private fun PixelImage.center() = pixels[height / 2 * width + width / 2]

    private fun PixelImage.coverage() = pixels.count { it ushr 24 > 96 } / pixels.size.toFloat()

    @Test
    fun `löst das Symbol aus einer farbigen Platte`() {
        val icon = image { x, y -> if (x in 70..130 && y in 70..130) -1 else green }
        val symbol = LocalSymbol.extract(icon, null)
        assertThat(symbol.center()).isEqualTo(-1)
        assertThat(symbol.coverage()).isWithin(0.02f).of(61f * 61f / (250f * 250f))
    }

    @Test
    fun `rundes Icon ohne Platte bleibt ganz`() {
        val clock = image { x, y ->
            val distance = (x - 100) * (x - 100) + (y - 100) * (y - 100)
            if (distance > 84 * 84) 0 else if (distance > 70 * 70) -1 else dark
        }
        assertThat(LocalSymbol.extract(clock, null).center()).isEqualTo(dark)
    }

    @Test
    fun `brauchbare Ebene hat Vorrang, flächige nicht`() {
        val icon = image { x, y -> if (x in 70..130 && y in 70..130) -1 else green }
        val layer = image { x, y -> if (x in 80..120 && y in 80..120) dark else 0 }
        assertThat(LocalSymbol.extract(icon, layer).center()).isEqualTo(dark)
        assertThat(LocalSymbol.extract(icon, image { _, _ -> dark }).center()).isEqualTo(-1)
    }
}

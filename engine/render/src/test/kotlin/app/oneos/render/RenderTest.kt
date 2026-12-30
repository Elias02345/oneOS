package app.oneos.render

import app.oneos.model.Finish
import app.oneos.model.Ground
import app.oneos.model.Material
import app.oneos.model.PixelImage
import app.oneos.model.Stack
import com.google.common.collect.Range
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import kotlin.math.abs

class RenderTest {
    private val green = 0xFF1FA45A.toInt()

    private fun canvas(size: Int = 256, paint: (Int, Int) -> Int) =
        PixelImage(size, size, IntArray(size * size) { paint(it % size, it / size) })

    private fun disc(centerX: Int, centerY: Int, radius: Int, color: Int = green) = canvas { x, y ->
        if ((x - centerX) * (x - centerX) + (y - centerY) * (y - centerY) <= radius * radius) color else 0
    }

    @Test
    fun `brauchbares Symbol wird angenommen`() {
        assertThat(GlyphInspector.inspect(disc(128, 128, 80))).isNull()
    }

    @Test
    fun `leeres Bild wird erkannt`() {
        assertThat(GlyphInspector.inspect(canvas { _, _ -> 0 })).isEqualTo(GlyphProblem.EMPTY)
    }

    @Test
    fun `fehlende Transparenz wird erkannt`() {
        assertThat(GlyphInspector.inspect(canvas { _, _ -> green })).isEqualTo(GlyphProblem.NO_TRANSPARENCY)
        val tile = canvas { x, y -> if (x in 40..216 && y in 40..216) green else -1 }
        assertThat(GlyphInspector.inspect(tile)).isEqualTo(GlyphProblem.NO_TRANSPARENCY)
    }

    @Test
    fun `abgeschnittenes Symbol wird erkannt`() {
        assertThat(GlyphInspector.inspect(disc(20, 128, 80))).isEqualTo(GlyphProblem.CLIPPED)
    }

    @Test
    fun `Symbole landen unabhängig von Lage und Größe an derselben Stelle`() {
        val first = checkNotNull(Glyph.prepare(disc(70, 80, 40)))
        val second = checkNotNull(Glyph.prepare(disc(150, 140, 90)))
        assertThat(extent(first)).isWithin(6).of(extent(second))
    }

    @Test
    fun `dünne Symbole werden größer gesetzt als volle`() {
        val full = checkNotNull(Glyph.prepare(canvas { x, y -> if (x in 40..200 && y in 40..200) green else 0 }))
        val thin = checkNotNull(Glyph.prepare(canvas { x, y -> if (x in 40..200 && y in 110..130) green else 0 }))
        assertThat(extent(thin)).isGreaterThan(extent(full))
    }

    @Test
    fun `leeres Bild ergibt kein Symbol`() {
        assertThat(Glyph.prepare(canvas { _, _ -> 0 })).isNull()
    }

    @Test
    fun `Markenfarbe schlägt weiße Fläche`() {
        val icon = canvas { x, y -> if (x in 90..160 && y in 90..160) green else -1 }
        val found = OkColor.toLch(ColorAnalysis.primaryColor(icon))
        assertThat(ColorAnalysis.hueDistance(found.hue, OkColor.toLch(green).hue)).isLessThan(4f)
    }

    @Test
    fun `unbuntes Icon bleibt unbunt`() {
        val icon = canvas { x, _ -> if (x < 128) 0xFF111111.toInt() else -1 }
        assertThat(OkColor.toLch(ColorAnalysis.primaryColor(icon)).chroma).isLessThan(OkColor.NEUTRAL)
    }

    @Test
    fun `Farben überstehen den Weg durch OKLCH`() {
        for (color in listOf(green, -1, 0xFF000000.toInt(), 0xFFE5322D.toInt(), 0xFF2F6BD8.toInt())) {
            val result = OkColor.toLch(color).toArgb()
            for (shift in listOf(16, 8, 0)) {
                assertThat(abs((color shr shift and 0xFF) - (result shr shift and 0xFF))).isAtMost(1)
            }
        }
    }

    @Test
    fun `jeder Stil hebt das Symbol sichtbar von der Platte ab`() {
        val renderer = IconRenderer()
        val brands = listOf(green, 0xFF111111.toInt(), 0xFFF4C430.toInt(), 0xFFE5322D.toInt(), 0xFFFAFAFA.toInt())
        for (finish in Finish.entries) {
            for (brand in brands) {
                val glyph = checkNotNull(Glyph.prepare(disc(128, 128, 90, brand)))
                val look = Look(finish, Material(), brand, 0xFF3E7C8A.toInt())
                val icon = renderer.render(glyph, look, 192)
                val symbol = OkColor.toLch(icon.pixels[96 * 192 + 96])
                val plate = OkColor.toLch(icon.pixels[96 * 192 + 22])
                val contrast = abs(symbol.lightness - plate.lightness)
                assertWithMessage("$finish mit ${ColorAnalysis.hex(brand)}").that(contrast).isAtLeast(0.18f)
            }
        }
    }

    @Test
    fun `Originalstil behält die Farben von Grund und Symbol`() {
        val renderer = IconRenderer()
        val center = 96 * 192 + 96
        val edge = 96 * 192 + 22

        val white = checkNotNull(Glyph.prepare(disc(128, 128, 90, -1)))
        val onGreen = renderer.render(white, Look(Finish.ORIGINAL, Material(), green, green, ground = Ground(green, green)), 192)
        assertThat(OkColor.toLch(onGreen.pixels[center]).chroma).isLessThan(0.05f)
        assertThat(ColorAnalysis.hueDistance(OkColor.toLch(onGreen.pixels[edge]).hue, OkColor.toLch(green).hue)).isLessThan(10f)

        val colored = checkNotNull(Glyph.prepare(disc(128, 128, 90)))
        val onWhite = renderer.render(colored, Look(Finish.ORIGINAL, Material(), green, green, ground = Ground.WHITE), 192)
        assertThat(ColorAnalysis.hueDistance(OkColor.toLch(onWhite.pixels[center]).hue, OkColor.toLch(green).hue)).isLessThan(10f)
        assertThat(OkColor.toLch(onWhite.pixels[edge]).lightness).isGreaterThan(0.85f)
    }

    @Test
    fun `helles Symbol auf Weiß behält seine Farben, die Platte bekommt einen Ton`() {
        val amber = 0xFFF2B01E.toInt()
        val sheet = canvas { x, y ->
            if (x !in 60..196 || y !in 40..216) 0 else if (x in 100..150 && y in 130..180) amber else 0xFFF4F4F4.toInt()
        }
        val glyph = checkNotNull(Glyph.prepare(sheet))
        val icon = IconRenderer().render(glyph, Look(Finish.ORIGINAL, Material(), amber, amber, ground = Ground.WHITE), 192)

        assertThat(OkColor.toLch(icon.pixels[70 * 192 + 96]).lightness).isGreaterThan(0.88f)
        val plate = OkColor.toLch(icon.pixels[96 * 192 + 20])
        assertThat(plate.lightness).isLessThan(0.86f)
        assertThat(ColorAnalysis.hueDistance(plate.hue, OkColor.toLch(amber).hue)).isLessThan(15f)
    }

    @Test
    fun `helles Symbol mit farbigen Teilen liegt auf Weiß und behält jede Farbe`() {
        val sheet = canvas { x, y -> if (x !in 40..216 || y !in 40..216) 0 else if (y < 120) green else 0xFFE0E0E0.toInt() }
        val glyph = checkNotNull(Glyph.prepare(sheet))
        val icon = IconRenderer().render(glyph, Look(Finish.ORIGINAL, Material(), green, green, ground = Ground.WHITE), 192)

        assertThat(OkColor.toLch(icon.pixels[96 * 192 + 20]).lightness).isGreaterThan(0.85f)
        assertThat(ColorAnalysis.hueDistance(OkColor.toLch(icon.pixels[60 * 192 + 96]).hue, OkColor.toLch(green).hue)).isLessThan(10f)
        val pale = OkColor.toLch(icon.pixels[120 * 192 + 96])
        assertThat(pale.chroma).isLessThan(0.03f)
        assertThat(pale.lightness).isGreaterThan(0.80f)
    }

    @Test
    fun `Grundfläche kommt vom Rand, Icons ohne Platte liegen auf Weiß`() {
        val framed = canvas { x, y -> if (x in 90..166 && y in 90..166) -1 else if (y < 128) green else 0xFF0B4A28.toInt() }
        val ground = Ground.of(framed, null)
        assertThat(ground.top).isEqualTo(green)
        assertThat(ground.bottom).isEqualTo(0xFF0B4A28.toInt())
        assertThat(Ground.of(disc(128, 128, 110), null)).isEqualTo(Ground.WHITE)
        // Hintergrundebenen haben immer eine Fläche.
        assertThat(Ground.of(disc(128, 128, 60), canvas { _, _ -> green })).isEqualTo(Ground(green, green))
    }

    @Test
    fun `Ecken bleiben durchsichtig und Regler verändern das Bild`() {
        val renderer = IconRenderer()
        val glyph = checkNotNull(Glyph.prepare(disc(128, 128, 80)))
        val base = Look(Finish.ORIGINAL, Material(), green, green)
        val icon = renderer.render(glyph, base, 128)
        assertThat(icon.alphaAt(0, 0)).isLessThan(8)
        assertThat(icon.alphaAt(64, 64)).isEqualTo(255)

        val variants = listOf(
            Material(glass = 1f),
            Material(hue = 90f),
            Material(brightness = 0.8f),
            Material(roundness = 1f),
            Material(symbolSize = 1.25f),
        )
        for (material in variants) {
            val other = renderer.render(glyph, base.copy(material = material), 128)
            assertThat(other.pixels).isNotEqualTo(icon.pixels)
        }
    }

    @Test
    fun `durchsichtiges Glas lässt den Hintergrund durch, das Symbol bleibt lesbar`() {
        val glyph = checkNotNull(Glyph.prepare(disc(128, 128, 60, -1)))
        fun alphas(material: Material): Pair<Int, Int> {
            val icon = IconRenderer().render(glyph, Look(Finish.NIGHT, material, green, green), 192)
            return icon.alphaAt(96, 36) to icon.alphaAt(96, 96)
        }
        val (solidPlate, solidSymbol) = alphas(Material())
        assertThat(solidPlate).isEqualTo(255)
        assertThat(solidSymbol).isEqualTo(255)
        val (halfPlate, _) = alphas(Material(transparency = 0.5f))
        val (clearPlate, clearSymbol) = alphas(Material(transparency = 0.9f))
        assertThat(halfPlate).isIn(Range.closed(110, 190))
        assertThat(clearPlate).isLessThan(90)
        assertThat(clearSymbol).isAtLeast(240)
        val (_, glassSymbol) = alphas(Material(transparency = 0.9f, symbolGlass = 1f))
        assertThat(glassSymbol).isIn(Range.closed(70, 200))
    }

    @Test
    fun `dunkles durchsichtiges Glas nimmt den Ton des Hintergrunds an`() {
        val glyph = checkNotNull(Glyph.prepare(disc(128, 128, 60, -1)))
        val icon = IconRenderer().render(glyph, Look(Finish.NIGHT, Material(transparency = 0.5f), -1, green), 192)
        for (wall in listOf(0xFFE4572E.toInt(), 0xFF2B58C4.toInt())) {
            val pixel = icon.pixels[36 * 192 + 96]
            val alpha = (pixel ushr 24) / 255f
            fun mix(shift: Int) = ((pixel shr shift and 0xFF) * alpha + (wall shr shift and 0xFF) * (1f - alpha)).toInt() shl shift
            val seen = OkColor.toLch((0xFF shl 24) or mix(16) or mix(8) or mix(0))
            assertThat(ColorAnalysis.hueDistance(seen.hue, OkColor.toLch(wall).hue)).isLessThan(20f)
            assertThat(seen.lightness).isLessThan(OkColor.toLch(wall).lightness)
        }
    }

    @Test
    fun `gestapelte Scheiben zeigen eine zweite Kante`() {
        val glyph = checkNotNull(Glyph.prepare(disc(128, 128, 60, -1)))
        val pictures = Stack.entries.map { stack ->
            IconRenderer().render(glyph, Look(Finish.TINTED, Material(stack = stack), green, green), 192)
        }
        assertThat(pictures.map { it.pixels.contentHashCode() }.toSet()).hasSize(3)
        // Versetzt bleibt links oben frei, weil dort nur die hintere Scheibe fehlt.
        assertThat(pictures[Stack.OFFSET.ordinal].alphaAt(16, 24)).isLessThan(40)
        assertThat(pictures[Stack.SINGLE.ordinal].alphaAt(24, 40)).isGreaterThan(60)
    }

    private fun extent(glyph: Glyph): Int {
        val columns = (0 until glyph.size).filter { x ->
            (0 until glyph.size).any { y -> glyph.alpha[y * glyph.size + x] > 0.5f }
        }
        return columns.last() - columns.first()
    }
}

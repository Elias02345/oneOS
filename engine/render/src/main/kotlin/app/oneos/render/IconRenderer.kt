package app.oneos.render

import app.oneos.model.Finish
import app.oneos.model.PixelImage
import app.oneos.model.Stack
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Zeichnet aus einem Symbol das fertige Icon: Platte, Verlauf, Schatten, Lichtbrechung und Kantenlicht.
 *
 * Alle Icons bekommen dasselbe Licht von links oben. Vorschau und Pack nutzen denselben Code,
 * nur die Kantenlänge unterscheidet sich. Die Klasse ist threadsicher.
 */
class IconRenderer {
    private data class ShapeKey(val size: Int, val roundness: Int, val place: Place)

    private val shapes = object : LinkedHashMap<ShapeKey, PlateShape>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<ShapeKey, PlateShape>) = size > 10
    }

    fun render(glyph: Glyph, look: Look, size: Int): PixelImage {
        require(size >= 32) { "Icon ist zu klein: $size" }
        val visible = look.withVisibleGround(glyph)
        return when (look.material.stack) {
            Stack.SINGLE -> draw(glyph, visible, size, Place.FULL)
            // Die obere Scheibe ist heller und immer durchsichtig, sonst wäre sie nur ein Fleck.
            Stack.INSET -> stack(
                back = draw(null, visible, size, Place.FULL),
                front = draw(glyph, visible.adjusted(brightness = 0.40f, minTransparency = 0.50f), size, Place.INSET),
                shape = shape(size, look.material.roundness, Place.INSET),
                glass = look.material.glass,
            )
            Stack.OFFSET -> stack(
                back = draw(null, visible.adjusted(brightness = 0.28f, turn = 26f), size, Place.BACK),
                front = draw(glyph, visible, size, Place.FRONT),
                shape = shape(size, look.material.roundness, Place.FRONT),
                glass = look.material.glass,
            )
        }
    }

    /** Verwandter Ton für eine weitere Scheibe. */
    private fun Look.adjusted(brightness: Float, minTransparency: Float = 0f, turn: Float = 0f) = copy(
        material = material.copy(
            brightness = (material.brightness + brightness).coerceAtMost(1f),
            hue = material.hue + turn,
            transparency = max(transparency, minTransparency),
        ),
    )

    private fun draw(glyph: Glyph?, look: Look, size: Int, place: Place): PixelImage {
        val palette = Palette.of(look)
        val scene = Scene(size, place)
        paintPlate(scene, palette, look)
        if (glyph != null) paintGlyph(scene, glyph, look, palette)
        return light(scene, shape(size, look.material.roundness, place), palette, look)
    }

    /**
     * Legt [front] auf [back]. Durch die vordere Scheibe erscheint die hintere unscharf und am Rand verschoben,
     * so wie echtes Glas es täte. Das Hintergrundbild des Handys kennt ein Icon nicht, es scheint nur durch.
     */
    private fun stack(back: PixelImage, front: PixelImage, shape: PlateShape, glass: Float): PixelImage {
        val size = back.width
        val alpha = FloatArray(size * size) { (back.pixels[it] ushr 24) / 255f }
        val channels = listOf(16, 8, 0).map { shift ->
            FloatArray(size * size) { (back.pixels[it] shr shift and 0xFF) / 255f * alpha[it] }
        } + alpha
        val frost = size * (0.012f + 0.030f * glass)
        val frosted = channels.map { blur(it, size, frost) }
        val band = size * (0.05f + 0.10f * glass)
        val bend = size * 0.12f * glass
        val result = PixelImage(size, size)
        val under = FloatArray(4)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val index = y * size + x
                val mask = (shape.distance[index] + 0.5f).coerceIn(0f, 1f)
                val near = (1f - shape.distance[index] / band).coerceIn(0f, 1f)
                val shift = near * near * bend
                for (channel in 0..3) {
                    val sharp = channels[channel][index]
                    under[channel] = if (mask == 0f) sharp else {
                        val through = refract(frosted[channel], size, x, y, shape.normalX[index], shape.normalY[index], shift)
                        sharp + (through - sharp) * mask
                    }
                }
                val top = front.pixels[index]
                val cover = (top ushr 24) / 255f
                val total = cover + under[3] * (1f - cover)
                if (total <= 0.002f) continue
                var pixel = (total * 255f).roundToInt().coerceAtMost(255) shl 24
                for (channel in 0..2) {
                    val shiftBits = 16 - 8 * channel
                    val value = ((top shr shiftBits and 0xFF) / 255f * cover + under[channel] * (1f - cover)) / total
                    pixel = pixel or (channel(value, DITHER[(y and 3) * 4 + (x and 3)]) shl shiftBits)
                }
                result.pixels[index] = pixel
            }
        }
        return result
    }

    private fun shape(size: Int, roundness: Float, place: Place): PlateShape {
        val key = ShapeKey(size, (roundness * 1000).roundToInt(), place)
        synchronized(shapes) { shapes[key]?.let { return it } }
        val created = PlateShape(size, roundness, place)
        synchronized(shapes) { shapes[key] = created }
        return created
    }

    /** Zwei Ebenen: die Platte samt Schatten und darüber das Symbol. Gebrochen wird später nur die Platte. */
    private class Scene(val size: Int, val place: Place) {
        val red = FloatArray(size * size)
        val green = FloatArray(size * size)
        val blue = FloatArray(size * size)
        val symbolRed = FloatArray(size * size)
        val symbolGreen = FloatArray(size * size)
        val symbolBlue = FloatArray(size * size)

        /** Deckung des Symbols. */
        val cover = FloatArray(size * size)

        /** Durchsichtiges Glas zeigt Schatten nur, wenn es dort dichter wird. */
        val shade = FloatArray(size * size)

        /** Verschiebung, mit der ein Symbol aus Glas die Platte darunter zeigt. */
        val bendX = FloatArray(size * size)
        val bendY = FloatArray(size * size)

        /** Position auf der Scheibe von 0 bis 1. */
        fun u(x: Int) = ((x + 0.5f) / size - 0.5f - place.shiftX) / place.scale + 0.5f

        fun v(y: Int) = ((y + 0.5f) / size - 0.5f - place.shiftY) / place.scale + 0.5f

        fun mix(index: Int, r: Float, g: Float, b: Float, amount: Float) {
            red[index] += (r - red[index]) * amount
            green[index] += (g - green[index]) * amount
            blue[index] += (b - blue[index]) * amount
        }

        fun symbol(index: Int, r: Float, g: Float, b: Float, amount: Float) {
            symbolRed[index] = r
            symbolGreen[index] = g
            symbolBlue[index] = b
            cover[index] = amount
        }
    }

    private class Rgb(color: Lch) {
        private val channels = OkColor.toRgb(color)
        val r get() = channels[0]
        val g get() = channels[1]
        val b get() = channels[2]
    }

    private fun paintPlate(scene: Scene, palette: Palette, look: Look) {
        val size = scene.size
        val ramp = Array(RAMP) { Rgb(OkColor.mix(palette.top, palette.bottom, it / (RAMP - 1f))) }
        val glow = Rgb(palette.top.copy(lightness = min(1f, palette.top.lightness + 0.16f)))
        val bounce = Rgb(palette.bounce)
        val glass = look.material.glass
        if (palette.corners != null) return paintCorners(scene, palette.corners)
        for (y in 0 until size) {
            val v = scene.v(y)
            for (x in 0 until size) {
                val u = scene.u(x)
                val index = y * size + x
                val base = ramp[((0.2f * u + 0.8f * v) * (RAMP - 1)).toInt().coerceIn(0, RAMP - 1)]
                scene.red[index] = base.r
                scene.green[index] = base.g
                scene.blue[index] = base.b
                val lamp = falloff(u - 0.26f, v - 0.08f, 0.85f)
                scene.mix(index, glow.r, glow.g, glow.b, lamp * (0.25f + 0.45f * glass))
                val floor = falloff(u - 0.64f, v - 1.08f, 0.72f)
                scene.mix(index, bounce.r, bounce.g, bounce.b, floor * (0.40f + 0.45f * glass))
            }
        }
    }

    /** Vier Farben, die weich ineinander laufen. Weiche Übergänge verhindern sichtbare Diagonalen. */
    private fun paintCorners(scene: Scene, corners: List<Lch>) {
        val size = scene.size
        val (topLeft, topRight, bottomRight, bottomLeft) = corners.map(::Rgb)
        for (y in 0 until size) {
            val v = smooth(scene.v(y).coerceIn(0f, 1f))
            for (x in 0 until size) {
                val u = smooth(scene.u(x).coerceIn(0f, 1f))
                val a = (1f - u) * (1f - v)
                val b = u * (1f - v)
                val c = u * v
                val d = (1f - u) * v
                val index = y * size + x
                scene.red[index] = topLeft.r * a + topRight.r * b + bottomRight.r * c + bottomLeft.r * d
                scene.green[index] = topLeft.g * a + topRight.g * b + bottomRight.g * c + bottomLeft.g * d
                scene.blue[index] = topLeft.b * a + topRight.b * b + bottomRight.b * c + bottomLeft.b * d
            }
        }
    }

    private fun smooth(value: Float) = value * value * (3f - 2f * value)

    private fun falloff(dx: Float, dy: Float, radius: Float): Float {
        val near = (1f - sqrt(dx * dx + dy * dy) / radius).coerceAtLeast(0f)
        return near * near
    }

    private fun paintGlyph(scene: Scene, glyph: Glyph, look: Look, palette: Palette) {
        val size = scene.size
        val count = size * size
        val place = scene.place
        val scale = look.material.symbolSize * palette.symbolScale * place.scale
        val level = glyph.levelFor((size * scale).roundToInt())
        val red = FloatArray(count)
        val green = FloatArray(count)
        val blue = FloatArray(count)
        val alpha = FloatArray(count)
        val tone = SymbolTone(look, glyph.average, glyph.dominant)
        val tones = HashMap<Int, Rgb>()
        val step = level.size / (size * scale)
        val lift = size * PlateShape.LIFT
        for (y in 0 until size) {
            val sourceY = (y + 0.5f + lift - size * (0.5f + place.shiftY)) * step + level.size / 2f - 0.5f
            for (x in 0 until size) {
                val sourceX = (x + 0.5f - size * (0.5f + place.shiftX)) * step + level.size / 2f - 0.5f
                val a = bilinear(level.alpha, level.size, sourceX, sourceY)
                if (a < 0.004f) continue
                val index = y * size + x
                // Auf 6 Bit gerundet, damit gleiche Farben nur einmal umgerechnet werden.
                val key = quantize(bilinear(level.red, level.size, sourceX, sourceY) / a) shl 16 or
                    (quantize(bilinear(level.green, level.size, sourceX, sourceY) / a) shl 8) or
                    quantize(bilinear(level.blue, level.size, sourceX, sourceY) / a)
                val color = tones.getOrPut(key) { Rgb(tone.apply(key)) }
                alpha[index] = a.coerceAtMost(1f)
                red[index] = color.r
                green[index] = color.g
                blue[index] = color.b
            }
        }

        softShadow(scene, alpha, palette, look)

        val glass = look.material.glass
        val soft = look.finish == Finish.SOFT
        val clearness = look.material.symbolGlass
        // Ein breites Relief lässt das Symbol aufgeblasen wirken, ein schmales deutet nur eine weiche Kante an.
        val relief = blur(alpha, size, size * if (soft) 0.036f else 0.017f)
        val reliefGain = size * if (soft) 0.050f else 0.026f
        // Licht, das durch die Platte ins Symbol fällt: heller als die Platte selbst, sonst wirkt Weiß schmutzig.
        val through = Rgb(palette.top.copy(lightness = min(0.97f, palette.top.lightness + 0.14f)))
        val seeThrough = glass * if (look.finish == Finish.ORIGINAL) 0.46f else 0.12f
        // Für die Glanzkante zählt nur der äußerste Rand des Symbols.
        val edge = blur(alpha, size, max(1.7f, size * 0.0095f))
        for (y in 0 until size) {
            // Sanfter Verlauf von hell nach dunkel über die Höhe des Symbols.
            val slope = 0.5f - scene.v(y)
            for (x in 0 until size) {
                val index = y * size + x
                val a = alpha[index]
                if (a == 0f) continue
                var r = red[index]
                var g = green[index]
                var b = blue[index]
                val luma = 0.30f * r + 0.59f * g + 0.11f * b
                val right = min(x + 1, size - 1)
                val left = max(x - 1, 0)
                val down = min(y + 1, size - 1) * size
                val up = max(y - 1, 0) * size
                val facing = -((relief[y * size + right] - relief[y * size + left]) * LIGHT_X +
                    (relief[down + x] - relief[up + x]) * LIGHT_Y) * reliefGain
                // Nach innen wird das Glas dünner und damit klarer, am Rand sammelt es Farbe und Licht.
                val opacity = 1f - clearness * (0.16f + 0.44f * (edge[index] * relief[index]).pow(2))
                if (clearness > 0f) {
                    scene.bendX[index] = (relief[y * size + right] - relief[y * size + left]) * clearness * size * size * 0.018f
                    scene.bendY[index] = (relief[down + x] - relief[up + x]) * clearness * size * size * 0.018f
                }
                if (soft) {
                    val dark = (max(0f, -facing) * 0.30f + max(0f, -slope) * 0.05f).coerceAtMost(0.34f)
                    // Schatten auf Weiß nehmen etwas vom Grund an.
                    r *= 1f - dark * (1.1f - 0.5f * scene.red[index])
                    g *= 1f - dark * (1.1f - 0.5f * scene.green[index])
                    b *= 1f - dark * (1.1f - 0.5f * scene.blue[index])
                    scene.symbol(index, r, g, b, a * opacity)
                    continue
                }
                // Helle Symbole zeigen Tiefe über Schatten, farbige über Licht.
                val lit = (max(0f, facing) * 0.20f * glass + max(0f, slope) * 0.14f).coerceAtMost(0.5f)
                val shade = (max(0f, -facing) * (0.04f + 0.10f * glass) + max(0f, -slope) * 0.12f).coerceAtMost(0.3f)
                r = (r + (1f - r) * lit) * (1f - shade)
                g = (g + (1f - g) * lit) * (1f - shade)
                b = (b + (1f - b) * lit) * (1f - shade)

                // Schmale Glanzkante oben links, schwächer gegenüber, wie bei geschliffenem Glas.
                val rim = (1f - edge[index]).coerceIn(0f, 1f)
                // Glas leitet Licht nach unten durch und sammelt es dort als hellen Saum.
                val pool = clearness * max(0f, -facing) * 0.55f
                r += (1f - r) * pool
                g += (1f - g) * pool
                b += (1f - b) * pool
                val towards = -((edge[y * size + right] - edge[y * size + left]) * LIGHT_X +
                    (edge[down + x] - edge[up + x]) * LIGHT_Y) * size * 0.016f
                val spark = ((max(0f, towards) * 1.25f + max(0f, -towards) * 0.70f + 0.16f + 0.20f * clearness) * rim * 2f *
                    max(glass, clearness)).coerceIn(0f, 1f)
                r += (1f - r) * spark
                g += (1f - g) * spark
                b += (1f - b) * spark
                // Zur Mitte hin nimmt das Glas Farbe vom Grund an, die Kante bleibt klar.
                val tint = seeThrough * (0.35f + 0.65f * luma) * edge[index] * edge[index] * (0.55f - 0.9f * slope) * (1f - spark)
                r += (through.r - r) * tint
                g += (through.g - g) * tint
                b += (through.b - b) * tint
                scene.symbol(index, r, g, b, a * (opacity + (1f - opacity) * spark))
            }
        }
    }

    private fun softShadow(scene: Scene, alpha: FloatArray, palette: Palette, look: Look) {
        val size = scene.size
        val soft = look.finish == Finish.SOFT
        val shadow = blur(alpha, size, size * if (soft) 0.045f else 0.032f)
        val halo = blur(alpha, size, size * 0.11f)
        val offsetX = (size * if (soft) 0.026f else 0.010f).roundToInt()
        val offsetY = (size * if (soft) 0.036f else 0.026f).roundToInt()
        val halation = Rgb(palette.bounce)
        val dark = Rgb(palette.bottom.copy(lightness = palette.bottom.lightness * if (soft) 0.52f else 0.35f))
        val haloAmount = when (look.finish) {
            Finish.NIGHT, Finish.TONAL, Finish.TINTED -> 0.34f * look.material.glass
            Finish.CLEAR -> 0.10f
            Finish.ORIGINAL -> 0.10f * look.material.glass
            Finish.SOFT -> 0f
        }
        for (y in 0 until size) {
            for (x in 0 until size) {
                val index = y * size + x
                scene.mix(index, halation.r, halation.g, halation.b, halo[index] * haloAmount)
                if (x < offsetX || y < offsetY) continue
                val amount = shadow[(y - offsetY) * size + x - offsetX] * palette.shadow *
                    // Unter einem Symbol aus Glas bleibt es hell, sonst sähe man durch es nur seinen eigenen Schatten.
                    (1f - 0.75f * look.material.symbolGlass * alpha[index])
                scene.mix(index, dark.r, dark.g, dark.b, amount)
                scene.shade[index] = amount
            }
        }
    }

    private fun light(scene: Scene, shape: PlateShape, palette: Palette, look: Look): PixelImage {
        val size = scene.size
        val glass = look.material.glass
        val image = PixelImage(size, size)
        val rim = Rgb(palette.rim)
        val band = size * (0.05f + 0.12f * glass)
        val bend = size * 0.17f * glass
        val line = max(0.8f, size * 0.0058f)
        val clear = look.finish == Finish.CLEAR
        val transparency = look.transparency * 0.97f
        // Oben fängt die Scheibe mehr Licht und wirkt dort dichter.
        val spread = 0.12f * min(1f, transparency / 0.4f)
        // Durchsichtiges Glas hat keinen Rahmen. Man erkennt es an Lichtbögen und an der Wölbung zum Rand.
        val fluid = min(1f, transparency / 0.35f)
        val bright = clear || palette.top.lightness > 0.93f
        val soft = look.finish == Finish.SOFT
        // Helle Platten brauchen nur eine angedeutete Kante, sonst wirken sie wie Knöpfe.
        val calm = bright || soft
        val cushion = size * 0.13f
        val shadowOffset = (size * 0.014f).roundToInt()
        val shadowReach = size * 0.016f
        val shadowAmount = if (bright) 0.16f else 0.30f

        for (y in 0 until size) {
            for (x in 0 until size) {
                val index = y * size + x
                val distance = shape.distance[index]
                val mask = (distance + 0.5f).coerceIn(0f, 1f)
                val below = if (y >= shadowOffset) shape.distance[index - shadowOffset * size] else -size.toFloat()
                val shadow = if (mask < 1f) shadowAmount * exp(min(0f, below) / shadowReach) else 0f
                if (mask == 0f) {
                    if (shadow > 0.004f) image.pixels[index] = (shadow * 255f).roundToInt() shl 24
                    continue
                }

                val normalX = shape.normalX[index]
                val normalY = shape.normalY[index]
                val near = (1f - distance / band).coerceIn(0f, 1f)
                var r: Float
                var g: Float
                var b: Float
                val lensX = scene.bendX[index]
                val lensY = scene.bendY[index]
                if (near > 0f && bend > 0f || lensX != 0f || lensY != 0f) {
                    // Zum Rand hin holt das Glas Licht von weiter innen, Rot etwas weniger als Blau.
                    val shift = near * near * bend
                    r = bilinear(scene.red, size, x - normalX * shift * 0.90f + lensX, y - normalY * shift * 0.90f + lensY)
                    g = bilinear(scene.green, size, x - normalX * shift + lensX, y - normalY * shift + lensY)
                    b = bilinear(scene.blue, size, x - normalX * shift * 1.10f + lensX, y - normalY * shift * 1.10f + lensY)
                } else {
                    r = scene.red[index]
                    g = scene.green[index]
                    b = scene.blue[index]
                }

                val facing = normalX * LIGHT_X + normalY * LIGHT_Y
                val towards = max(0f, facing)
                val away = max(0f, -facing)

                // Dunkler Saum innen trennt die Kante von der Fläche.
                val seam = bump(distance, line * 3.2f, line * 2.4f) * (0.04f + 0.17f * glass) * (1f - 0.45f * abs(facing))
                val seamAmount = seam * (if (calm) 0.40f else 1f) * (1f - 0.8f * fluid)
                r *= 1f - seamAmount
                g *= 1f - seamAmount
                b *= 1f - seamAmount

                if (soft) {
                    // Gepolsterter Rand: oben links fängt er Licht, unten rechts liegt er im eigenen Schatten.
                    val roll = (1f - distance / cushion).coerceIn(0f, 1f).pow(2) * (0.35f + 0.65f * glass)
                    val lift = roll * towards * 0.34f
                    val fall = roll * away * 0.30f
                    r = (r + (1f - r) * lift) * (1f - fall)
                    g = (g + (1f - g) * lift) * (1f - fall)
                    b = (b + (1f - b) * lift) * (1f - fall)
                }

                val wash = near.pow(3) * glass * (0.30f * towards + 0.20f * away)
                r += (1f - r) * wash
                g += (1f - g) * wash
                b += (1f - b) * wash

                val arc = 0.14f + 0.86f * towards * sqrt(towards) + 0.60f * away * sqrt(away)
                // Bögen an zwei gegenüberliegenden Ecken, dazwischen läuft die Kante aus.
                val swing = 1.10f * towards.pow(3) + 0.75f * away.pow(4)
                val spark = arc + (swing - arc) * fluid
                val edge = (bump(distance, line * (0.9f + 0.5f * fluid), line * (1f + 0.7f * fluid)) * spark * (0.25f + 0.85f * glass) * if (calm) 0.62f else 1f).coerceAtMost(1f)
                r += (rim.r - r) * edge
                g += (rim.g - g) * edge
                b += (rim.b - b) * edge

                // Das Symbol liegt auf der Scheibe. Beide lassen Licht durch, darum zählt jede mit ihrer eigenen Dichte.
                val cover = scene.cover[index] * (1f - edge)
                val plate = if (transparency <= 0f) 1f else {
                    val base = (1f - transparency + spread * (1f - 2f * scene.v(y))).coerceIn(0.02f, 1f)
                    val denser = 1f - (1f - max(edge, wash * 0.9f)) * (1f - near * near * (0.30f - 0.16f * fluid)) * (1f - scene.shade[index] * 0.55f)
                    base + (1f - base) * denser
                }
                val body = cover + plate * (1f - cover)
                r = (scene.symbolRed[index] * cover + r * plate * (1f - cover)) / body
                g = (scene.symbolGreen[index] * cover + g * plate * (1f - cover)) / body
                b = (scene.symbolBlue[index] * cover + b * plate * (1f - cover)) / body
                image.pixels[index] = compose(r, g, b, body * mask, shadow, DITHER[(y and 3) * 4 + (x and 3)])
            }
        }
        return image
    }

    private fun compose(r: Float, g: Float, b: Float, alpha: Float, shadow: Float, dither: Float): Int {
        val total = alpha + shadow * (1f - alpha)
        if (total <= 0.002f) return 0
        val share = alpha / total
        return (total * 255f).roundToInt().coerceAtMost(255) shl 24 or
            (channel(r * share, dither) shl 16) or (channel(g * share, dither) shl 8) or channel(b * share, dither)
    }

    private fun channel(value: Float, dither: Float) = (value * 255f + dither).roundToInt().coerceIn(0, 255)

    private fun quantize(value: Float) = (value * 63f).roundToInt().coerceIn(0, 63) * 255 / 63

    private fun bump(distance: Float, center: Float, width: Float): Float {
        val offset = (distance - center) / width
        return if (abs(offset) > 3f) 0f else exp(-offset * offset)
    }

    private fun refract(
        channel: FloatArray,
        size: Int,
        x: Int,
        y: Int,
        normalX: Float,
        normalY: Float,
        shift: Float,
    ): Float = bilinear(channel, size, x - normalX * shift, y - normalY * shift)

    private fun bilinear(channel: FloatArray, size: Int, x: Float, y: Float): Float {
        val limit = size - 1f
        val cx = x.coerceIn(0f, limit)
        val cy = y.coerceIn(0f, limit)
        val x0 = cx.toInt()
        val y0 = cy.toInt()
        val x1 = min(x0 + 1, size - 1)
        val y1 = min(y0 + 1, size - 1)
        val fx = cx - x0
        val fy = cy - y0
        val top = channel[y0 * size + x0] * (1f - fx) + channel[y0 * size + x1] * fx
        val bottom = channel[y1 * size + x0] * (1f - fx) + channel[y1 * size + x1] * fx
        return top * (1f - fy) + bottom * fy
    }

    private companion object {
        const val RAMP = 1024

        /** Richtung zum Licht, links oben. */
        const val LIGHT_X = -0.5f
        const val LIGHT_Y = -0.866f

        /** Verteilt Rundungsfehler als feines Muster, sonst zeigen dunkle Verläufe Streifen. */
        val DITHER = FloatArray(16) { index ->
            (intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)[index] + 0.5f) / 16f - 0.5f
        }
    }
}

package app.oneos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import app.oneos.data.IconEntity
import app.oneos.device.toBitmap
import app.oneos.device.toPixelImage
import app.oneos.icons.Artwork
import app.oneos.model.IconStyle
import app.oneos.render.ColorAnalysis
import app.oneos.render.Glyph
import app.oneos.render.Ground
import app.oneos.render.IconRenderer
import app.oneos.render.Look

/** Erfundene Apps mit selbst gezeichneten Symbolen. */
internal object SampleApps {
    private const val SIZE = 512
    private const val WHITE = Color.WHITE

    private class Sketch(val label: String, val ground: Int, val draw: Pen.(main: Int) -> Unit)

    private class Pen(private val canvas: Canvas) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun circle(color: Int, x: Float, y: Float, radius: Float) = canvas.drawCircle(x, y, radius, fill(color))

        fun box(color: Int, left: Float, top: Float, right: Float, bottom: Float, radius: Float) =
            canvas.drawRoundRect(left, top, right, bottom, radius, radius, fill(color))

        fun shape(color: Int, vararg points: Float) = canvas.drawPath(path(points).apply { close() }, fill(color))

        fun line(color: Int, width: Float, vararg points: Float) = canvas.drawPath(path(points), stroke(color, width))

        fun arc(color: Int, width: Float, x: Float, y: Float, radius: Float, start: Float, sweep: Float) =
            canvas.drawArc(x - radius, y - radius, x + radius, y + radius, start, sweep, false, stroke(color, width))

        private fun path(points: FloatArray) = Path().apply {
            moveTo(points[0], points[1])
            for (index in 2 until points.size step 2) lineTo(points[index], points[index + 1])
        }

        private fun fill(color: Int) = paint.apply {
            this.color = color
            style = Paint.Style.FILL
        }

        private fun stroke(color: Int, width: Float) = paint.apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }

    private fun rgb(value: Int) = 0xFF000000.toInt() or value

    private val sketches = listOf(
        Sketch("Plausch", rgb(0x23B35A)) { main ->
            shape(main, 130f, 330f, 100f, 430f, 230f, 370f)
            box(main, 90f, 100f, 422f, 380f, 140f)
            for (index in 0..2) circle(if (main == WHITE) rgb(0x23B35A) else WHITE, 176f + 80 * index, 240f, 22f)
        },
        Sketch("Kinoband", rgb(0xE0352F)) { main ->
            box(main, 70f, 130f, 442f, 382f, 80f)
            shape(if (main == WHITE) rgb(0xE0352F) else WHITE, 220f, 190f, 220f, 322f, 326f, 256f)
        },
        Sketch("Kamera", rgb(0x2F6BD8)) { main ->
            box(main, 190f, 100f, 322f, 200f, 36f)
            box(main, 70f, 150f, 442f, 402f, 70f)
            circle(if (main == WHITE) rgb(0x2F6BD8) else WHITE, 256f, 276f, 82f)
            circle(main, 256f, 276f, 44f)
        },
        Sketch("Wegweiser", rgb(0x2C9C57)) { main ->
            shape(main, 146f, 260f, 366f, 260f, 256f, 450f)
            circle(main, 256f, 190f, 126f)
            circle(if (main == WHITE) rgb(0x2C9C57) else WHITE, 256f, 190f, 48f)
        },
        Sketch("Tonspur", rgb(0xEE8322)) { main ->
            circle(main, 160f, 370f, 62f)
            circle(main, 350f, 330f, 62f)
            line(main, 40f, 202f, 366f, 202f, 130f, 392f, 92f, 392f, 326f)
        },
        Sketch("Notiz", rgb(0x1B1B1D)) { main -> line(main, 66f, 140f, 390f, 140f, 122f, 372f, 390f, 372f, 122f) },
        Sketch("Kalender", rgb(0x6C50C9)) { main ->
            box(main, 86f, 96f, 426f, 416f, 84f)
            box(if (main == WHITE) rgb(0x6C50C9) else WHITE, 126f, 200f, 386f, 378f, 48f)
            for (x in 0..2) for (y in 0..1) circle(main, 180f + 76 * x, 254f + 70 * y, 20f)
        },
        Sketch("Fotos", WHITE) { _ ->
            val colors = listOf(0x2F6BD8, 0xE0352F, 0xF2BE2C, 0x2C9C57)
            listOf(330f to 182f, 330f to 330f, 182f to 330f, 182f to 182f).forEachIndexed { index, (x, y) ->
                circle(rgb(colors[index]), x, y, 104f)
            }
            circle(WHITE, 256f, 256f, 42f)
        },
        Sketch("Wetter", rgb(0x3E9BE8)) { main ->
            circle(if (main == WHITE) rgb(0xFFD34A) else rgb(0xF4B92A), 206f, 190f, 104f)
            box(if (main == WHITE) main else rgb(0x8CC4F2), 150f, 262f, 436f, 404f, 72f)
            circle(if (main == WHITE) main else rgb(0x8CC4F2), 306f, 266f, 86f)
        },
        Sketch("Post", rgb(0xD8453B)) { main ->
            box(main, 66f, 126f, 446f, 386f, 56f)
            line(if (main == WHITE) rgb(0xD8453B) else WHITE, 30f, 110f, 180f, 256f, 286f, 402f, 180f)
        },
        Sketch("Uhr", rgb(0x26282C)) { main ->
            arc(main, 44f, 256f, 256f, 158f, 0f, 360f)
            line(main, 40f, 256f, 160f, 256f, 262f, 326f, 310f)
        },
        Sketch("Merkzettel", rgb(0xF2B01E)) { main ->
            box(main, 110f, 76f, 402f, 436f, 64f)
            for (index in 0..2) line(if (main == WHITE) rgb(0xD99A10) else WHITE, 26f, 170f, 176f + 80 * index, 342f, 176f + 80 * index)
        },
        Sketch("Einkauf", rgb(0x0F9C94)) { main ->
            line(main, 40f, 80f, 120f, 140f, 120f, 190f, 310f, 380f, 310f, 420f, 176f, 160f, 176f)
            circle(main, 216f, 390f, 36f)
            circle(main, 354f, 390f, 36f)
        },
        Sketch("Lesezeit", rgb(0x8A5A3C)) { main ->
            shape(main, 256f, 150f, 96f, 110f, 96f, 370f, 256f, 410f)
            shape(main, 280f, 150f, 420f, 110f, 420f, 370f, 280f, 410f)
        },
        Sketch("Herzschlag", rgb(0xE84B7A)) { main ->
            circle(main, 184f, 200f, 90f)
            circle(main, 328f, 200f, 90f)
            shape(main, 102f, 236f, 410f, 236f, 256f, 420f)
        },
        Sketch("Tresor", rgb(0x4A6076)) { main ->
            arc(main, 44f, 256f, 200f, 84f, 180f, 180f)
            box(main, 126f, 210f, 386f, 420f, 60f)
            circle(if (main == WHITE) rgb(0x4A6076) else WHITE, 256f, 312f, 34f)
        },
        Sketch("Funkgerät", rgb(0x7B4FD0)) { main ->
            arc(main, 40f, 256f, 330f, 200f, 215f, 110f)
            arc(main, 40f, 256f, 330f, 120f, 215f, 110f)
            circle(main, 256f, 340f, 40f)
        },
        Sketch("Rechner", rgb(0x3C7D4B)) { main ->
            line(main, 46f, 130f, 170f, 230f, 170f)
            line(main, 46f, 180f, 120f, 180f, 220f)
            line(main, 46f, 290f, 170f, 390f, 170f)
            line(main, 46f, 140f, 300f, 220f, 380f)
            line(main, 46f, 220f, 300f, 140f, 380f)
            line(main, 46f, 290f, 310f, 390f, 310f)
            line(main, 46f, 290f, 380f, 390f, 380f)
        },
        Sketch("Fahrplan", rgb(0xC23B3B)) { main ->
            box(main, 130f, 80f, 382f, 390f, 80f)
            box(if (main == WHITE) rgb(0xC23B3B) else WHITE, 170f, 130f, 342f, 250f, 30f)
            circle(if (main == WHITE) rgb(0xC23B3B) else WHITE, 200f, 320f, 24f)
            circle(if (main == WHITE) rgb(0xC23B3B) else WHITE, 312f, 320f, 24f)
            line(main, 34f, 180f, 400f, 150f, 440f)
            line(main, 34f, 332f, 400f, 362f, 440f)
        },
        Sketch("Aufnahme", rgb(0xDD4A3A)) { main ->
            box(main, 190f, 70f, 322f, 300f, 66f)
            arc(main, 40f, 256f, 230f, 130f, 20f, 140f)
            line(main, 40f, 256f, 370f, 256f, 430f)
        },
    )

    private val glyphs = HashMap<String, Glyph>()
    private val originals = HashMap<String, Bitmap>()

    /** Die ersten [drawn] Apps haben bereits ein neues Symbol. */
    fun icons(drawn: Int = 0, count: Int = sketches.size): List<IconEntity> = sketches.take(count).mapIndexed { index, sketch ->
        val palette = ColorAnalysis.palette(original(sketch.label).toPixelImage())
        IconEntity(
            id = "com.example.app$index/com.example.app$index.Main",
            label = sketch.label,
            brandColor = palette.first(),
            accents = palette.joinToString(",") { ColorAnalysis.hex(it) },
            groundTop = sketch.ground,
            groundBottom = sketch.ground,
            sourceUpdatedAt = 1,
            activeVersion = if (index < drawn) index + 1L else null,
        )
    }

    private fun sketch(label: String) = sketches.first { it.label == label }

    private fun original(label: String): Bitmap = originals.getOrPut(label) {
        val sketch = sketch(label)
        createBitmap(SIZE, SIZE).also { bitmap ->
            val canvas = Canvas(bitmap)
            Pen(canvas).box(sketch.ground, 16f, 16f, 496f, 496f, 170f)
            canvas.translate(SIZE * 0.2f, SIZE * 0.2f)
            canvas.scale(0.6f, 0.6f)
            sketch.draw(Pen(canvas), WHITE)
        }
    }

    private fun glyph(label: String): Glyph = glyphs.getOrPut(label) {
        val sketch = sketch(label)
        val bitmap = createBitmap(SIZE, SIZE)
        sketch.draw(Pen(Canvas(bitmap)), WHITE)
        checkNotNull(Glyph.prepare(bitmap.toPixelImage()))
    }

    object SampleArtwork : Artwork {
        private val renderer = IconRenderer()

        override suspend fun original(icon: IconEntity): ImageBitmap = original(icon.label).asImageBitmap()

        override suspend fun styled(icon: IconEntity, versionId: Long?, style: IconStyle, wallpaperColor: Int, size: Int): ImageBitmap {
            val accents = icon.accents.split(',').map { Color.parseColor(it) }
            val look = Look(style.finish, style.material, icon.brandColor, wallpaperColor, accents, Ground(icon.groundTop, icon.groundBottom))
            return renderer.render(glyph(icon.label), look, size).toBitmap().asImageBitmap()
        }

        /** Verlauf anstelle eines Fotos. */
        override suspend fun reference(id: Long): ImageBitmap = createBitmap(128, 128).also { bitmap ->
            val pen = Pen(Canvas(bitmap))
            pen.box(if (id % 2 == 0L) rgb(0x2D86E0) else rgb(0xF0624B), 0f, 0f, 128f, 128f, 0f)
            pen.arc(WHITE, 18f, 64f, 64f, 32f, 0f, 360f)
        }.asImageBitmap()
    }
}

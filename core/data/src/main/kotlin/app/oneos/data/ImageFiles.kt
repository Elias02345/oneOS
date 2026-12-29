package app.oneos.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import app.oneos.device.toBitmap
import app.oneos.device.toPixelImage
import app.oneos.model.PixelImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

/** Ebenen, die von einem Originalicon aufgehoben werden. */
enum class SourceLayer { ORIGINAL, FOREGROUND, BACKGROUND, MONOCHROME }

/** Legt Originale und erzeugte Symbole als PNG im privaten Speicher der App ab. */
class ImageFiles(context: Context) {
    private val sources = File(context.filesDir, "sources").apply { mkdirs() }
    private val versions = File(context.filesDir, "versions").apply { mkdirs() }
    private val references = File(context.filesDir, "references").apply { mkdirs() }
    private val scenery = File(context.filesDir, "scenery.png")

    fun saveSource(iconId: String, layer: SourceLayer, image: PixelImage?) {
        val file = sourceFile(iconId, layer)
        if (image == null) file.delete() else file.writeAtomically(encode(image))
    }

    fun sourceBytes(iconId: String): ByteArray? = sourceFile(iconId, SourceLayer.ORIGINAL).takeIf { it.exists() }?.readBytes()

    fun source(iconId: String, layer: SourceLayer): PixelImage? = read(sourceFile(iconId, layer))

    fun saveVersion(versionId: Long, image: PixelImage) =
        versionFile(versionId).writeAtomically(encode(image.croppedToContent().limitedTo(MAX_VERSION_SIZE)))

    fun version(versionId: Long): PixelImage? = read(versionFile(versionId))

    fun deleteVersion(versionId: Long) {
        versionFile(versionId).delete()
    }

    /** Entfernt Bilder, zu denen es keine Version mehr gibt. */
    fun deleteVersionsExcept(ids: Set<Long>) {
        versions.listFiles()?.filter { it.nameWithoutExtension.toLongOrNull() !in ids }?.forEach { it.delete() }
    }

    /**
     * Speichert ein Referenzbild verkleinert und neu kodiert. Aufnahmeort und andere Metadaten gehen dabei verloren,
     * bevor das Bild an einen Anbieter geht.
     */
    fun saveReference(id: Long, image: Bitmap) {
        val opaque = createBitmap(image.width, image.height)
        Canvas(opaque).apply {
            drawColor(Color.WHITE)
            drawBitmap(image, 0f, 0f, null)
        }
        val output = ByteArrayOutputStream()
        opaque.compress(Bitmap.CompressFormat.JPEG, 90, output)
        referenceFile(id).writeAtomically(output.toByteArray())
    }

    fun reference(id: Long): ByteArray? = referenceFile(id).takeIf { it.exists() }?.readBytes()

    fun deleteReference(id: Long) {
        referenceFile(id).delete()
    }

    private fun referenceFile(id: Long) = File(references, "$id.jpg")

    fun saveScenery(image: Bitmap) = scenery.writeAtomically(ByteArrayOutputStream().also {
        image.compress(Bitmap.CompressFormat.JPEG, 92, it)
    }.toByteArray())

    fun scenery(): Bitmap? = if (scenery.exists()) BitmapFactory.decodeFile(scenery.path) else null

    private fun sourceFile(iconId: String, layer: SourceLayer) = File(sources, "${hash(iconId)}-${layer.name.lowercase()}.png")

    private fun versionFile(versionId: Long) = File(versions, "$versionId.png")

    private fun read(file: File): PixelImage? = if (file.exists()) decode(file.readBytes()) else null

    private fun File.writeAtomically(bytes: ByteArray) {
        val temporary = File(parentFile, "$name.tmp")
        temporary.writeBytes(bytes)
        check(temporary.renameTo(this)) { "Datei ließ sich nicht ersetzen" }
    }

    private fun hash(value: String) =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).take(12).joinToString("") { "%02x".format(it) }

    /** Der leere Rand steckt keine Information, kostet aber Speicher. Zwei Pixel bleiben für weiche Kanten. */
    private fun PixelImage.croppedToContent(): PixelImage {
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (alphaAt(x, y) < 8) continue
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                bottom = y
            }
        }
        if (right < 0) return this
        left = (left - 2).coerceAtLeast(0)
        top = (top - 2).coerceAtLeast(0)
        right = (right + 2).coerceAtMost(width - 1)
        bottom = (bottom + 2).coerceAtMost(height - 1)
        val result = PixelImage(right - left + 1, bottom - top + 1)
        for (y in 0 until result.height) {
            pixels.copyInto(result.pixels, y * result.width, (top + y) * width + left, (top + y) * width + right + 1)
        }
        return result
    }

    private fun PixelImage.limitedTo(size: Int): PixelImage {
        val factor = size / max(width, height).toFloat()
        if (factor >= 1f) return this
        return toBitmap().scale((width * factor).roundToInt().coerceAtLeast(1), (height * factor).roundToInt().coerceAtLeast(1)).toPixelImage()
    }

    companion object {
        private const val MAX_VERSION_SIZE = 640
        private const val MAX_DECODED_PIXELS = 4096 * 4096

        fun encode(image: PixelImage): ByteArray = ByteArrayOutputStream().use {
            image.toBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            it.toByteArray()
        }

        /** Liefert `null` für alles, was kein lesbares Bild in vernünftiger Größe ist. */
        fun decode(bytes: ByteArray): PixelImage? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outWidth.toLong() * bounds.outHeight > MAX_DECODED_PIXELS) return null
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.toPixelImage()
        }
    }
}

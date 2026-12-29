package app.oneos.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** Referenzbilder für Stile und einzelne Apps. */
class ReferenceRepository(
    private val dao: ReferenceDao,
    private val files: ImageFiles,
    private val resolver: ContentResolver,
) {
    fun observe(owner: String): Flow<List<ReferenceEntity>> = dao.observe(owner)

    suspend fun count(owner: String): Int = dao.of(owner).size

    internal suspend fun ids(owner: String): List<Long> = dao.of(owner).map { it.id }

    /** Übernimmt Bilder aus der Fotoauswahl, soweit noch Plätze frei sind. Liefert `false`, wenn eines unlesbar war. */
    suspend fun add(owner: String, images: List<Uri>): Boolean = withContext(Dispatchers.IO) {
        val free = MAX_PER_OWNER - dao.of(owner).size
        images.take(free.coerceAtLeast(0)).map { uri -> decode(uri)?.let { save(owner, it) } != null }.all { it }
    }

    suspend fun remove(reference: ReferenceEntity) = withContext(Dispatchers.IO) {
        dao.delete(reference.id)
        files.deleteReference(reference.id)
    }

    suspend fun removeAll(owner: String) = dao.of(owner).forEach { remove(it) }

    suspend fun copy(from: String, to: String) = addEncoded(to, bytes(from))

    suspend fun addEncoded(owner: String, images: List<ByteArray>) = withContext(Dispatchers.IO) {
        images.take(MAX_PER_OWNER).forEach { bytes ->
            decode(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes)))?.let { save(owner, it) }
        }
    }

    suspend fun bytes(owner: String): List<ByteArray> = withContext(Dispatchers.IO) {
        dao.of(owner).mapNotNull { files.reference(it.id) }
    }

    suspend fun preview(id: Long): Bitmap? = withContext(Dispatchers.IO) {
        files.reference(id)?.let { decode(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(it))) }
    }

    /** Zuerst die Bilder der App, dann die des Stils. */
    internal suspend fun forIcon(iconId: String, styleId: String): List<ByteArray> =
        (bytes(iconId) + bytes(styleId)).take(MAX_PER_REQUEST)

    private suspend fun save(owner: String, image: Bitmap) =
        files.saveReference(dao.insert(ReferenceEntity(owner = owner)), image)

    private fun decode(uri: Uri): Bitmap? = decode(ImageDecoder.createSource(resolver, uri))

    private fun decode(source: ImageDecoder.Source): Bitmap? = try {
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val factor = MAX_EDGE / max(info.size.width, info.size.height).toFloat()
            if (factor < 1f) {
                decoder.setTargetSize(
                    (info.size.width * factor).roundToInt().coerceAtLeast(1),
                    (info.size.height * factor).roundToInt().coerceAtLeast(1),
                )
            }
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    companion object {
        const val MAX_PER_OWNER = 4
        private const val MAX_PER_REQUEST = 6
        private const val MAX_EDGE = 1024
    }
}

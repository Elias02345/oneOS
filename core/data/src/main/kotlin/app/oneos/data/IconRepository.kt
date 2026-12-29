package app.oneos.data

import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.toColorInt
import app.oneos.device.LauncherAppSource
import app.oneos.device.toBitmap
import app.oneos.generation.LocalSymbol
import app.oneos.model.Ground
import app.oneos.model.IconStyle
import app.oneos.model.LauncherKey
import app.oneos.model.PixelImage
import app.oneos.render.ColorAnalysis
import app.oneos.render.Glyph
import app.oneos.render.IconRenderer
import app.oneos.render.Look
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Installierte Apps, ihre Originalicons und die daraus entstandenen Versionen. */
class IconRepository(
    private val icons: IconDao,
    private val versions: VersionDao,
    private val files: ImageFiles,
    private val source: LauncherAppSource,
) {
    private val renderer = IconRenderer()
    private val glyphs = LruCache<String, Glyph>(12)
    private val rendered = object : LruCache<String, Bitmap>(CACHE_KILOBYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount / 1024
    }
    private val glyphLocks = Array(16) { Any() }
    private val syncLock = Mutex()

    val installed: Flow<List<IconEntity>> = icons.installed()

    fun observe(iconId: String): Flow<IconEntity?> = icons.observe(iconId)

    fun versions(iconId: String): Flow<List<VersionEntity>> = versions.observe(iconId)

    /** Gleicht die Datenbank mit den installierten Apps ab und liest neue oder aktualisierte Icons ein. */
    suspend fun sync() = syncLock.withLock {
        withContext(Dispatchers.IO) {
            val apps = source.apps()
            val known = icons.all().associateBy { it.id }
            icons.markRemoved((known.keys - apps.map { it.key.id }.toSet()).toList())
            val slots = Semaphore(READERS)
            coroutineScope {
                apps.map { app ->
                    async {
                        val before = known[app.key.id]
                        val current = before?.sourceUpdatedAt == app.updatedAt && files.sourceBytes(app.key.id) != null
                        when {
                            !current -> slots.withPermit { read(app.key, app.label, app.updatedAt, before) }
                            !before!!.installed || before.label != app.label ->
                                icons.upsert(before.copy(installed = true, label = app.label))
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private suspend fun read(key: LauncherKey, label: String, updatedAt: Long, before: IconEntity?) {
        val images = source.icon(key) ?: return
        files.saveSource(key.id, SourceLayer.ORIGINAL, images.original)
        files.saveSource(key.id, SourceLayer.FOREGROUND, images.foreground)
        files.saveSource(key.id, SourceLayer.BACKGROUND, images.background)
        files.saveSource(key.id, SourceLayer.MONOCHROME, images.monochrome)
        val entry = before ?: IconEntity(id = key.id, label = label, brandColor = 0, sourceUpdatedAt = 0)
        val palette = ColorAnalysis.palette(images.original)
        val ground = Ground.of(images.original, images.background)
        icons.upsert(
            entry.copy(
                label = label,
                brandColor = palette.first(),
                accents = palette.joinToString(",") { ColorAnalysis.hex(it) },
                groundTop = ground.top,
                groundBottom = ground.bottom,
                sourceUpdatedAt = updatedAt,
                installed = true,
            ),
        )
        rendered.remove(originalKey(key.id))
    }

    suspend fun setIncluded(iconId: String, included: Boolean) = icons.setIncluded(iconId, included)

    suspend fun setNote(iconId: String, note: String) = icons.setNote(iconId, note.take(MAX_NOTE))

    /** `null` stellt das Originalicon wieder her. */
    suspend fun activate(iconId: String, versionId: Long?) = icons.setActiveVersion(iconId, versionId)

    suspend fun find(iconId: String): IconEntity? = icons.find(iconId)

    suspend fun original(iconId: String): Bitmap? = withContext(Dispatchers.IO) {
        rendered[originalKey(iconId)] ?: files.source(iconId, SourceLayer.ORIGINAL)?.toBitmap()
            ?.also { rendered.put(originalKey(iconId), it) }
    }

    /** Fertiges Icon in der gewünschten Kantenlänge. `null`, wenn die Version kein Bild mehr hat. */
    suspend fun render(icon: IconEntity, versionId: Long, style: IconStyle, wallpaperColor: Int, size: Int): Bitmap? {
        val look = look(icon, style, wallpaperColor)
        val key = "$versionId|$size|${look.hashCode()}"
        rendered[key]?.let { return it }
        return withContext(Dispatchers.Default) {
            val glyph = glyph(versionId) ?: return@withContext null
            renderer.render(glyph, look, size).toBitmap().also { rendered.put(key, it) }
        }
    }

    /** Vorschau eines Stils. Ohne aktive Version entsteht das Symbol auf dem Gerät aus dem Original. */
    suspend fun preview(icon: IconEntity, style: IconStyle, wallpaperColor: Int, size: Int): Bitmap? {
        icon.activeVersion?.let { version -> render(icon, version, style, wallpaperColor, size)?.let { return it } }
        val look = look(icon, style, wallpaperColor)
        val key = "local|${icon.id}|$size|${look.hashCode()}"
        rendered[key]?.let { return it }
        return withContext(Dispatchers.Default) {
            val glyph = localGlyph(icon) ?: return@withContext null
            renderer.render(glyph, look, size).toBitmap().also { rendered.put(key, it) }
        }
    }

    private fun look(icon: IconEntity, style: IconStyle, wallpaperColor: Int): Look {
        val accents = icon.accents.split(',').filter { it.isNotEmpty() }.map(String::toColorInt)
        return Look(style.finish, style.material, icon.brandColor, wallpaperColor, accents, Ground(icon.groundTop, icon.groundBottom))
    }

    private fun glyph(versionId: Long): Glyph? = cached("version|$versionId") { files.version(versionId) }

    private fun localGlyph(icon: IconEntity): Glyph? = cached("local|${icon.id}|${icon.sourceUpdatedAt}") {
        files.source(icon.id, SourceLayer.ORIGINAL)?.let { LocalSymbol.extract(it, localLayer(icon)) }
    }

    /** Mehrere Ansichten fragen oft gleichzeitig nach demselben Symbol, berechnet wird es nur einmal. */
    private fun cached(key: String, load: () -> PixelImage?): Glyph? =
        glyphs[key] ?: synchronized(glyphLocks[(key.hashCode() and Int.MAX_VALUE) % glyphLocks.size]) {
            glyphs[key] ?: load()?.let(Glyph::prepare)?.also { glyphs.put(key, it) }
        }

    /**
     * Ebene, aus der sich ohne Bildmodell ein Symbol ableiten lässt: der Vordergrund mit seinen Farben,
     * sonst die monochrome Ebene in der Markenfarbe.
     */
    internal fun localLayer(icon: IconEntity): PixelImage? {
        val foreground = files.source(icon.id, SourceLayer.FOREGROUND)
        if (foreground != null && foreground.coverage() in USABLE_COVERAGE) return foreground
        val monochrome = files.source(icon.id, SourceLayer.MONOCHROME) ?: return null
        val tinted = IntArray(monochrome.pixels.size) { index ->
            (monochrome.pixels[index] and ALPHA_MASK) or (icon.brandColor and ALPHA_MASK.inv())
        }
        return PixelImage(monochrome.width, monochrome.height, tinted)
    }

    private fun PixelImage.coverage() = pixels.count { it ushr 24 > 96 } / pixels.size.toFloat()

    private fun originalKey(iconId: String) = "original|$iconId"

    private companion object {
        const val READERS = 4
        const val CACHE_KILOBYTES = 72 * 1024
        const val MAX_NOTE = 2_000
        const val ALPHA_MASK = 0xFF000000.toInt()
        val USABLE_COVERAGE = 0.01f..0.60f
    }
}

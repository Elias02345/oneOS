package app.oneos.data

import app.oneos.model.BuiltInStyle
import app.oneos.model.IconStyle
import app.oneos.model.StyleFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.util.UUID

/** Stile samt Prompts. Mitgelieferte Stile lassen sich ändern und zurücksetzen, aber nicht löschen. */
class StyleRepository(
    private val dao: StyleDao,
    private val settings: SettingsRepository,
    private val references: ReferenceRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val styles: Flow<List<IconStyle>> = dao.observe().map { rows -> rows.map(::decode) }

    val active: Flow<IconStyle> = combine(styles, settings.settings) { styles, settings ->
        styles.firstOrNull { it.id == settings.activeStyle } ?: styles.firstOrNull() ?: BuiltInStyle.ORIGINAL.create()
    }

    suspend fun addMissingBuiltIns() = dao.insertMissing(
        BuiltInStyle.entries.mapIndexed { index, builtIn -> encode(builtIn.create(), index) },
    )

    suspend fun find(id: String): IconStyle? = dao.find(id)?.let(::decode)

    suspend fun save(style: IconStyle) {
        val position = dao.find(style.id)?.position ?: ((dao.all().maxOfOrNull { it.position } ?: 0) + 1)
        dao.upsert(encode(style, position))
    }

    suspend fun activate(id: String) = settings.update { it.copy(activeStyle = id) }

    /** [name] ist der Name der Kopie in der Sprache des Nutzers. */
    suspend fun duplicate(style: IconStyle, name: String): IconStyle =
        style.copy(id = newId(), name = name, builtIn = null).also {
            save(it)
            references.copy(style.id, it.id)
        }

    suspend fun reset(style: IconStyle): IconStyle {
        val original = style.builtIn?.create() ?: return style
        references.removeAll(style.id)
        save(original)
        return original
    }

    suspend fun delete(style: IconStyle) {
        if (style.builtIn != null) return
        if (settings.current().activeStyle == style.id) activate(BuiltInStyle.ORIGINAL.create().id)
        references.removeAll(style.id)
        dao.delete(style.id)
    }

    /** Liefert `null`, wenn der Text kein Stil ist. */
    suspend fun import(text: String): IconStyle? = StyleFile.decode(text, newId())?.let { imported ->
        save(imported.style)
        references.addEncoded(imported.style.id, imported.references)
        imported.style
    }

    suspend fun export(style: IconStyle, name: String): String = StyleFile.encode(style, name, references.bytes(style.id))

    suspend fun current(): IconStyle = active.first()

    private fun newId() = UUID.randomUUID().toString()

    private fun encode(style: IconStyle, position: Int) =
        StyleEntity(style.id, position, json.encodeToString(IconStyle.serializer(), style))

    private fun decode(row: StyleEntity) = json.decodeFromString(IconStyle.serializer(), row.content)
}

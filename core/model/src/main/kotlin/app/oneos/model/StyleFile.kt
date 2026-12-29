package app.oneos.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.util.Base64

/** Austauschformat für Stile. */
object StyleFile {
    const val MIME_TYPE = "application/json"
    private const val FORMAT = "oneos-style"
    private const val VERSION = 1
    private const val MAX_TEXT = 8_000
    private const val MAX_NAME = 60
    const val MAX_REFERENCES = 4

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    private data class Content(
        val format: String,
        val version: Int,
        val name: String,
        val finish: Finish,
        val material: Material,
        val prompt: String,
        @SerialName("style_notes") val notes: String,
        @SerialName("reference_notes") val referenceNotes: String = PromptTemplate.REFERENCE_NOTES_DEFAULT,
        /** Referenzbilder als Base64. */
        val references: List<String> = emptyList(),
    )

    class Imported(val style: IconStyle, val references: List<ByteArray>)

    fun encode(style: IconStyle, name: String, references: List<ByteArray> = emptyList()): String = json.encodeToString(
        Content.serializer(),
        Content(
            FORMAT, VERSION, name, style.finish, style.material, style.prompt, style.notes, style.referenceNotes,
            references.map { Base64.getEncoder().encodeToString(it) },
        ),
    )

    /** Liefert `null`, wenn der Text kein lesbarer Stil ist. */
    fun decode(text: String, newId: String): Imported? {
        val content = try {
            json.decodeFromString(Content.serializer(), text)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (content.format != FORMAT || content.version > VERSION || content.prompt.isBlank()) return null
        val style = IconStyle(
            id = newId,
            finish = content.finish,
            material = content.material.coerced(),
            prompt = content.prompt.take(MAX_TEXT),
            notes = content.notes.take(MAX_TEXT),
            referenceNotes = content.referenceNotes.take(MAX_TEXT),
            name = content.name.trim().take(MAX_NAME).ifEmpty { "Import" },
        )
        return Imported(style, content.references.take(MAX_REFERENCES).mapNotNull(::decodeImage))
    }

    private fun decodeImage(value: String): ByteArray? = try {
        Base64.getDecoder().decode(value)
    } catch (_: IllegalArgumentException) {
        null
    }
}

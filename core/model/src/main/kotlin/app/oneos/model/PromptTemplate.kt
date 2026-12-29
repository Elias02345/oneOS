package app.oneos.model

/** Werte, die in einen Prompt eingesetzt werden. */
data class PromptValues(
    val appName: String,
    val primaryColor: String,
    val styleNotes: String,
    /** Zusatz des Nutzers für diese eine App. */
    val appNotes: String = "",
    /** Leer, wenn keine Referenzbilder mitgeschickt werden. */
    val referenceNotes: String = "",
)

/** Vorlage mit Platzhaltern in geschweiften Klammern. */
object PromptTemplate {
    const val APP_NAME = "app_name"
    const val PRIMARY_COLOR = "primary_color"
    const val STYLE_NOTES = "style_notes"
    const val APP_NOTES = "app_notes"
    const val REFERENCE_NOTES = "reference_notes"

    val placeholders = listOf(APP_NAME, PRIMARY_COLOR, STYLE_NOTES, APP_NOTES, REFERENCE_NOTES)

    val DEFAULT = """
        Remaster the core symbol of the attached app icon for "{app_name}". Do not redesign it.
        Keep the same subject, silhouette, proportions and arrangement, so everyone still sees the same logo.
        Keep the exact colors the symbol has in the icon. If it is white, it stays white. The leading color of the icon is {primary_color}.
        Clean up the edges and turn small details into a few bold, softly rounded shapes that stay readable at 48 px.
        Give the shapes gentle depth, with smooth tonal gradients and soft light from the top left.
        Center the symbol with even padding on a fully transparent background.
        Draw only the symbol: no background tile, no app icon frame, no drop shadow, no mockup, no added text.
        Keep letters only if they are part of the original symbol.
        {style_notes}
    """.trimIndent()

    val REFERENCE_NOTES_DEFAULT = """
        The first image is the app icon to redraw. The other images only show the look I want.
        Match their material, softness, lighting and line weight.
        Do not copy their symbols, letters, watermarks, colors or background tiles.
    """.trimIndent()

    private val pattern = Regex("\\{([a-z_]+)\\}")
    private const val MAX_APP_NAME = 60

    /** Fundstelle eines Platzhalters. Unbekannte Namen bleiben im Prompt stehen und werden im Editor markiert. */
    data class Placeholder(val range: IntRange, val name: String) {
        val known: Boolean get() = name in placeholders
    }

    fun find(template: String): List<Placeholder> =
        pattern.findAll(template).map { Placeholder(it.range, it.groupValues[1]) }.toList()

    fun render(template: String, values: PromptValues): String {
        val used = find(template).map { it.name }
        val filled = pattern.replace(template) { match ->
            when (match.groupValues[1]) {
                APP_NAME -> cleanName(values.appName)
                PRIMARY_COLOR -> values.primaryColor
                STYLE_NOTES -> values.styleNotes.trim()
                APP_NOTES -> values.appNotes.trim()
                REFERENCE_NOTES -> values.referenceNotes.trim()
                else -> match.value
            }
        }
        // Beides wirkt auch dann, wenn die Vorlage den Platzhalter nicht enthält.
        val appended = listOfNotNull(
            values.appNotes.takeIf { APP_NOTES !in used },
            values.referenceNotes.takeIf { REFERENCE_NOTES !in used },
        ).map { it.trim() }.filter { it.isNotEmpty() }
        return (listOf(filled.trimEnd()) + appended).joinToString("\n").lines().joinToString("\n") { it.trimEnd() }.trim()
    }

    /** App-Namen stammen von fremden Apps. Zeilenumbrüche und Anführungszeichen könnten den Prompt umbauen. */
    private fun cleanName(name: String): String =
        name.map { if (it.isISOControl() || it == '"' || it == '{' || it == '}') ' ' else it }
            .joinToString("")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_APP_NAME)
}

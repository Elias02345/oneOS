package app.oneos.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Grundcharakter des Materials. Bestimmt, wie Platte und Symbol eingefärbt werden. */
@Serializable
enum class Finish {
    /** Das Icon, wie es ist, nur in Glas: Grundfarbe und Symbolfarben stammen aus dem Original. */
    @SerialName("original")
    ORIGINAL,

    /** Fast schwarzes Glas mit farbigem Symbol und getönter Kante. */
    @SerialName("night")
    NIGHT,

    /** Helles, durchscheinendes Glas. */
    @SerialName("clear")
    CLEAR,

    /** Ein Farbton für alle Icons, abgeleitet vom Hintergrundbild. */
    @SerialName("tonal")
    TONAL,

    /** Leuchtender Verlauf aus den Farben des Originals mit weichem, weißem Symbol. */
    @SerialName("soft")
    SOFT,

    /** Dieselbe frei gewählte Farbe für alle Icons, mit hellem Symbol. */
    @SerialName("tinted")
    TINTED,
    ;

    /** Durchsichtigkeit der Scheibe, solange der Nutzer keine eigene gewählt hat. */
    val transparency: Float
        get() = when (this) {
            CLEAR -> 0.4f
            TINTED -> 0.45f
            else -> 0f
        }
}

/** Aufbau aus mehreren Glasscheiben. */
@Serializable
enum class Stack {
    /** Eine Scheibe. */
    @SerialName("single")
    SINGLE,

    /** Eine kleinere Scheibe liegt auf der großen, darauf das Symbol. */
    @SerialName("inset")
    INSET,

    /** Zwei gleich große Scheiben liegen versetzt übereinander. */
    @SerialName("offset")
    OFFSET,
}

/** Regler, die der Nutzer ohne neue Generierung ändern kann. */
@Serializable
data class Material(
    /** 0 = matte Fläche, 1 = dickes Glas. */
    val glass: Float = 0.75f,
    /** Drehung des Farbtons in Grad, -180 bis 180. Bei [Finish.TINTED] ausgehend von [TINT_HUE]. */
    val hue: Float = 0f,
    /** -1 = sehr dunkel, 1 = sehr hell. */
    val brightness: Float = 0f,
    /** 0 = fast quadratisch, 1 = Kreis. Der Standard entspricht der Icon-Form von One UI. */
    val roundness: Float = ONE_UI_ROUNDNESS,
    /** Größe des Symbols relativ zur ausgeglichenen Standardgröße. */
    val symbolSize: Float = 1f,
    /** 0 = deckend, 1 = fast unsichtbar. Leer gilt der Wert des Grundtons. */
    val transparency: Float? = null,
    /** 0 = deckendes Symbol, 1 = Symbol ganz aus klarem Glas. */
    val symbolGlass: Float = 0f,
    val stack: Stack = Stack.SINGLE,
) {
    fun coerced() = Material(
        glass = glass.coerceIn(0f, 1f),
        hue = hue.coerceIn(-180f, 180f),
        brightness = brightness.coerceIn(-1f, 1f),
        roundness = roundness.coerceIn(0f, 1f),
        symbolSize = symbolSize.coerceIn(0.75f, 1.25f),
        transparency = transparency?.coerceIn(0f, 1f),
        symbolGlass = symbolGlass.coerceIn(0f, 1f),
        stack = stack,
    )

    companion object {
        const val ONE_UI_ROUNDNESS = 0.64f

        /** Farbton von [Finish.TINTED] in der Mittelstellung des Reglers, ein kühles Blau. */
        const val TINT_HUE = 250f
    }
}

/** Ein Stil besteht aus Material und Prompt. [name] ist leer, solange ein mitgelieferter Stil seinen Namen behält. */
@Serializable
data class IconStyle(
    val id: String,
    val finish: Finish,
    val material: Material,
    val prompt: String,
    /** Füllt den Platzhalter `{style_notes}`. */
    val notes: String,
    /** Erklärt dem Bildmodell die Referenzbilder. Nur im Prompt, wenn es welche gibt. */
    val referenceNotes: String = PromptTemplate.REFERENCE_NOTES_DEFAULT,
    val name: String? = null,
    /** Gesetzt bei mitgelieferten Stilen, erlaubt das Zurücksetzen. */
    val builtIn: BuiltInStyle? = null,
)

@Serializable
enum class BuiltInStyle {
    @SerialName("original")
    ORIGINAL,

    @SerialName("night")
    NIGHT,

    @SerialName("clear")
    CLEAR,

    @SerialName("tonal")
    TONAL,

    @SerialName("soft")
    SOFT,

    @SerialName("smoke")
    SMOKE,

    @SerialName("pure")
    PURE,

    @SerialName("tinted")
    TINTED,

    @SerialName("stacked")
    STACKED,
    ;

    /** Auslieferungszustand des Stils. */
    fun create(): IconStyle = when (this) {
        ORIGINAL -> style(
            Finish.ORIGINAL,
            Material(),
            "Think of a system app icon on a current Samsung Galaxy phone: large, simple, friendly and evenly weighted.",
        )

        NIGHT -> style(
            Finish.NIGHT,
            Material(glass = 0.7f),
            "The glyph sits on near-black glass. Keep its colors luminous and avoid black or very dark areas.",
        )

        CLEAR -> style(
            Finish.CLEAR,
            Material(glass = 0.85f),
            "The glyph sits on clear, bright glass. Use full, medium-dark colors and avoid white outer edges.",
        )

        TONAL -> style(
            Finish.TONAL,
            Material(glass = 0.5f),
            "The glyph will be tinted in a single color. Separate its parts by brightness instead of by hue.",
        )

        SOFT -> style(
            Finish.SOFT,
            Material(glass = 0.55f),
            "Model it like a soft, inflated 3D object in matte white with thick, tube-like strokes and full round ends. " +
                "Where parts cross, let one pass clearly over the other. White replaces the brand colors here.",
        )

        SMOKE -> style(
            Finish.NIGHT,
            Material(glass = 0.85f, transparency = 0.5f, symbolGlass = 0.45f),
            GLASS_NOTES,
        )

        PURE -> style(
            Finish.CLEAR,
            Material(glass = 0.9f, transparency = 0.85f, symbolGlass = 0.35f),
            GLASS_NOTES,
        )

        TINTED -> style(
            Finish.TINTED,
            Material(glass = 0.85f, symbolGlass = 0.55f),
            GLASS_NOTES,
        )

        STACKED -> style(
            Finish.ORIGINAL,
            Material(glass = 0.85f, transparency = 0.4f, symbolGlass = 0.4f, stack = Stack.OFFSET),
            GLASS_NOTES,
        )
    }

    private fun style(finish: Finish, material: Material, notes: String) = IconStyle(
        id = "builtin-${name.lowercase()}",
        finish = finish,
        material = material,
        prompt = PromptTemplate.DEFAULT,
        notes = notes,
        builtIn = this,
    )

    private companion object {
        /** Durch Glas fallen feine Teile kaum auf, darum zählen große Formen. */
        const val GLASS_NOTES = "The glyph will be cast in translucent glass. Use one bold, simple silhouette with generous " +
            "openings, separate its parts by clear gaps, and avoid thin lines and tiny details."
    }
}

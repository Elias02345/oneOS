package app.oneos.generation

import app.oneos.model.PixelImage

/** Auftrag für ein einzelnes Symbol. */
class GenerationRequest(
    val prompt: String,
    /** Originalicon als PNG, Vorlage für das Bildmodell. */
    val original: ByteArray,
    /** Bilder, die nur den gewünschten Look zeigen. */
    val references: List<ByteArray> = emptyList(),
    /** Vorhandene Ebene des Icons mit Transparenz. Verlässt das Gerät nicht. */
    val localLayer: PixelImage? = null,
)

/** Ergebnis eines Anbieters, kodiert oder bereits als Pixel. */
sealed interface GeneratedImage {
    class Encoded(val bytes: ByteArray) : GeneratedImage

    class Pixels(val image: PixelImage) : GeneratedImage
}

class GenerationResult(
    val image: GeneratedImage,
    /** Tatsächliche Kosten in Millionstel US-Dollar, `null` wenn der Anbieter keine nennt. */
    val costMicros: Long? = null,
)

/** Voraussichtliche Kosten eines Symbols in Millionstel US-Dollar. */
@JvmInline
value class CostMicros(val value: Long)

/** Erzeugt Symbole. Jede Umsetzung meldet Probleme ausschließlich als [GenerationException]. */
interface ImageProvider {
    val id: ProviderId

    /** Bezeichnung des Modells, wie sie bei einer Version gespeichert wird. */
    val model: String

    /** So viele Aufträge dürfen gleichzeitig laufen. */
    val parallelism: Int

    /** `null`, wenn der Anbieter nicht pro Bild abrechnet. */
    val estimatedCost: CostMicros?

    /** Aufpreis je mitgeschicktem Referenzbild. */
    val costPerReference: CostMicros get() = CostMicros(0)

    suspend fun generate(request: GenerationRequest): GenerationResult

    /** Prüft Zugang und Erreichbarkeit, ohne ein Bild zu erzeugen. */
    suspend fun check()
}

enum class ProviderId { CODEX, OPENAI, BRIDGE, TEST }

/** Ursachen, zu denen die Oberfläche einen nächsten Schritt nennen kann. */
enum class GenerationProblem(
    /** Weitere Aufträge würden an derselben Ursache scheitern, der Batch hält an. */
    val stopsBatch: Boolean = false,
    /** Ein weiterer Versuch kurz danach kann gelingen. */
    val transient: Boolean = false,
) {
    OFFLINE(stopsBatch = true),
    NOT_CONFIGURED(stopsBatch = true),
    INVALID_KEY(stopsBatch = true),
    QUOTA_EXHAUSTED(stopsBatch = true),
    MODEL_UNAVAILABLE(stopsBatch = true),
    SIGN_IN_REQUIRED(stopsBatch = true),
    BRIDGE_UNREACHABLE(stopsBatch = true),
    BRIDGE_LOGIN_REQUIRED(stopsBatch = true),
    BRIDGE_UNTRUSTED(stopsBatch = true),
    COST_LIMIT(stopsBatch = true),
    RATE_LIMITED(transient = true),
    SERVER_ERROR(transient = true),
    TIMEOUT(transient = true),
    REJECTED,
    EMPTY_IMAGE,
    NO_TRANSPARENCY,
    CLIPPED_SYMBOL,
    UNREADABLE_IMAGE,
}

/**
 * Fehler eines Anbieters. Enthält bewusst keinen Text der Gegenstelle,
 * weil Antworten Teile des Schlüssels wiederholen können.
 */
class GenerationException(val problem: GenerationProblem, val retryAfterMillis: Long? = null) :
    Exception(problem.name)

/** Zugangsdaten, die sich nicht versehentlich in Text verwandeln lassen. */
class Secret(private val value: String) {
    fun reveal(): String = value

    override fun toString(): String = "Secret(***)"
}

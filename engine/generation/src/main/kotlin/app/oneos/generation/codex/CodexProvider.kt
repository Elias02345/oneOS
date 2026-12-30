package app.oneos.generation.codex

import app.oneos.generation.CostMicros
import app.oneos.generation.GeneratedImage
import app.oneos.generation.GenerationException
import app.oneos.generation.GenerationProblem
import app.oneos.generation.GenerationRequest
import app.oneos.generation.GenerationResult
import app.oneos.generation.ImageProvider
import app.oneos.generation.ProviderId
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/** Zeichnet mit dem ChatGPT-Konto des Nutzers über die Codex CLI auf dem Handy. */
class CodexProvider(private val client: CodexClient, private val timeoutMillis: Long = 8 * 60_000) : ImageProvider {
    override val id = ProviderId.CODEX
    override val model = MODEL
    override val parallelism = 2
    override val estimatedCost: CostMicros? = null

    override suspend fun check() = client.check()

    override suspend fun generate(request: GenerationRequest): GenerationResult = try {
        withTimeout(timeoutMillis) {
            GenerationResult(GeneratedImage.Encoded(client.draw(request.prompt, request.original, request.references.take(MAX_REFERENCES))))
        }
    } catch (_: TimeoutCancellationException) {
        throw GenerationException(GenerationProblem.TIMEOUT)
    }

    companion object {
        /** Das Bildmodell legt Codex fest, es lässt sich nicht wählen. */
        const val MODEL = "gpt-image-2"

        /** Das Bildwerkzeug von Codex nimmt höchstens fünf Bilder an, eines davon ist das Icon. */
        const val MAX_REFERENCES = 4
    }
}

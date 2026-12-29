package app.oneos.generation

import app.oneos.model.PixelImage
import kotlinx.coroutines.delay

/** Zeichnet nichts neu, sondern löst das vorhandene Symbol auf dem Gerät heraus. Braucht kein Netzwerk. */
class TestProvider(
    private val decode: (ByteArray) -> PixelImage?,
    private val delayMillis: Long = 700,
) : ImageProvider {
    override val id = ProviderId.TEST
    override val model = "local"
    override val parallelism = 4
    override val estimatedCost = CostMicros(0)

    override suspend fun generate(request: GenerationRequest): GenerationResult {
        delay(delayMillis)
        val original = decode(request.original) ?: throw GenerationException(GenerationProblem.UNREADABLE_IMAGE)
        return GenerationResult(GeneratedImage.Pixels(LocalSymbol.extract(original, request.localLayer)), costMicros = 0)
    }

    override suspend fun check() = Unit
}

package app.oneos.generation

import app.oneos.model.PixelImage
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Dauerhafte Warteschlange eines Batches. Sie überlebt das Ende des Prozesses. */
interface JobQueue<J : Any> {
    /** Nimmt den nächsten offenen Auftrag, oder `null`, wenn keiner da ist oder der Batch pausiert. */
    suspend fun take(): J?

    suspend fun request(job: J): GenerationRequest

    suspend fun succeed(job: J, image: PixelImage, costMicros: Long?)

    /** [costMicros] zählt auch verworfene Bilder. */
    suspend fun fail(job: J, problem: GenerationProblem, costMicros: Long?)

    /** Legt den Auftrag zurück, ohne ihn als Fehler zu zählen. */
    suspend fun release(job: J)

    /** Bisherige Kosten dieses Batches in Millionstel US-Dollar. */
    suspend fun spentMicros(): Long
}

sealed interface BatchOutcome {
    /** Die Warteschlange gibt nichts mehr her, weil alles erledigt oder der Batch pausiert ist. */
    data object Drained : BatchOutcome

    /** Der Batch kann ohne Eingriff des Nutzers nicht weiterlaufen. */
    data class Stopped(val problem: GenerationProblem) : BatchOutcome
}

/** Arbeitet eine Warteschlange parallel ab und behandelt Drosselung, Wiederholung und Kostenlimit. */
class BatchRunner<J : Any>(
    private val provider: ImageProvider,
    private val queue: JobQueue<J>,
    private val decode: (ByteArray) -> PixelImage?,
    private val inspect: (PixelImage) -> GenerationProblem?,
    private val limitMicros: Long? = null,
    /** Reserve je Auftrag, bis die echten Kosten bekannt sind. */
    private val estimateMicros: Long = provider.estimatedCost?.value ?: 0,
) {
    private val stop = MutableStateFlow<GenerationProblem?>(null)
    private val activePauses = MutableStateFlow(0)
    private val budget = Mutex()
    private var reservedMicros = 0L

    suspend fun run(): BatchOutcome {
        coroutineScope {
            repeat(provider.parallelism.coerceAtLeast(1)) { launch { work() } }
        }
        return stop.value?.let(BatchOutcome::Stopped) ?: BatchOutcome.Drained
    }

    private suspend fun work() {
        while (stop.value == null) {
            activePauses.first { it == 0 }
            if (stop.value != null) return
            val job = queue.take() ?: return
            var finished = false
            try {
                process(job)
                finished = true
            } finally {
                if (!finished) withContext(NonCancellable) { queue.release(job) }
            }
        }
    }

    private suspend fun process(job: J) {
        if (!reserve(estimateMicros)) {
            stop.value = GenerationProblem.COST_LIMIT
            queue.release(job)
            return
        }
        try {
            generate(job)
        } finally {
            withContext(NonCancellable) { budget.withLock { reservedMicros -= estimateMicros } }
        }
    }

    private suspend fun reserve(amount: Long): Boolean = budget.withLock {
        val fits = limitMicros == null || queue.spentMicros() + reservedMicros + amount <= limitMicros
        if (fits) reservedMicros += amount
        fits
    }

    private suspend fun generate(job: J) {
        val request = queue.request(job)
        var transientFailures = 0
        var throttles = 0
        var unusable = 0
        var cost: Long? = null
        while (true) {
            val problem = try {
                val result = provider.generate(request)
                // Auch ein verworfenes Bild kostet Geld und muss gegen das Limit zählen.
                result.costMicros?.let { cost = (cost ?: 0) + it }
                val image = pixels(result.image)
                val defect = if (image == null) GenerationProblem.UNREADABLE_IMAGE else inspect(image)
                if (image != null && defect == null) {
                    queue.succeed(job, image, cost)
                    return
                }
                if (unusable++ < MAX_REGENERATIONS) continue
                defect ?: GenerationProblem.UNREADABLE_IMAGE
            } catch (error: GenerationException) {
                if (error.problem == GenerationProblem.RATE_LIMITED && throttles++ < MAX_THROTTLES) {
                    pauseAll(error.retryAfterMillis ?: (THROTTLE_MILLIS * throttles))
                    continue
                }
                if (error.problem.transient && transientFailures < BACKOFF_MILLIS.size) {
                    delay(BACKOFF_MILLIS[transientFailures++])
                    continue
                }
                error.problem
            }
            if (problem.stopsBatch) {
                stop.value = problem
                queue.release(job)
            } else {
                queue.fail(job, problem, cost)
            }
            return
        }
    }

    private fun pixels(image: GeneratedImage): PixelImage? = when (image) {
        is GeneratedImage.Encoded -> decode(image.bytes)
        is GeneratedImage.Pixels -> image.image
    }

    /** Ein Rate-Limit gilt für das ganze Konto, darum warten alle Aufträge. */
    private suspend fun pauseAll(millis: Long) {
        activePauses.update { it + 1 }
        try {
            delay(millis.coerceIn(MIN_PAUSE_MILLIS, MAX_PAUSE_MILLIS))
        } finally {
            activePauses.update { it - 1 }
        }
    }

    private companion object {
        const val MAX_REGENERATIONS = 1
        const val MAX_THROTTLES = 8
        const val THROTTLE_MILLIS = 5_000L
        const val MIN_PAUSE_MILLIS = 500L
        const val MAX_PAUSE_MILLIS = 120_000L
        val BACKOFF_MILLIS = longArrayOf(2_000, 6_000, 18_000)
    }
}

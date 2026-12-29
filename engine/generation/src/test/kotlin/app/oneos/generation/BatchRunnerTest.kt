package app.oneos.generation

import app.oneos.model.PixelImage
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

class BatchRunnerTest {
    private class MemoryQueue(names: List<String>) : JobQueue<String> {
        val open = ArrayDeque(names)
        val done = LinkedHashMap<String, Long?>()
        val failed = LinkedHashMap<String, GenerationProblem>()
        var paused = false
        var failedCost = 0L

        override suspend fun take() = if (paused) null else open.removeFirstOrNull()
        override suspend fun request(job: String) = GenerationRequest(job, ByteArray(0))
        override suspend fun succeed(job: String, image: PixelImage, costMicros: Long?) {
            done[job] = costMicros
        }

        override suspend fun fail(job: String, problem: GenerationProblem, costMicros: Long?) {
            failed[job] = problem
            failedCost += costMicros ?: 0
        }

        override suspend fun release(job: String) {
            open.addFirst(job)
        }

        override suspend fun spentMicros() = done.values.sumOf { it ?: 0 } + failedCost
    }

    private class FakeProvider(
        override val parallelism: Int = 2,
        cost: Long? = null,
        private val answer: suspend FakeProvider.(String) -> GenerationResult,
    ) : ImageProvider {
        override val id = ProviderId.TEST
        override val model = "fake"
        override val estimatedCost = cost?.let(::CostMicros)
        val calls = ArrayList<String>()
        var running = 0
        var peak = 0

        override suspend fun generate(request: GenerationRequest): GenerationResult {
            calls += request.prompt
            running++
            peak = maxOf(peak, running)
            try {
                return answer(request.prompt)
            } finally {
                running--
            }
        }

        override suspend fun check() = Unit
    }

    private val good = PixelImage(2, 2, IntArray(4) { -1 })
    private val empty = PixelImage(2, 2)

    private fun result(image: PixelImage = good, cost: Long? = null) =
        GenerationResult(GeneratedImage.Pixels(image), cost)

    private fun runner(provider: ImageProvider, queue: MemoryQueue, limit: Long? = null) = BatchRunner(
        provider = provider,
        queue = queue,
        decode = { null },
        inspect = { if (it === empty) GenerationProblem.EMPTY_IMAGE else null },
        limitMicros = limit,
    )

    @Test
    fun `verarbeitet parallel und wird fertig`() = runTest {
        val queue = MemoryQueue(List(9) { "app$it" })
        val provider = FakeProvider(parallelism = 3) { delay(100); result() }

        assertThat(runner(provider, queue).run()).isEqualTo(BatchOutcome.Drained)

        assertThat(queue.done).hasSize(9)
        assertThat(provider.peak).isEqualTo(3)
        assertThat(currentTime).isEqualTo(300)
    }

    @Test
    fun `Rate-Limit hält alle Aufträge an und verliert keinen`() = runTest {
        val queue = MemoryQueue(List(6) { "app$it" })
        var limited = false
        val provider = FakeProvider {
            if (!limited) {
                limited = true
                throw GenerationException(GenerationProblem.RATE_LIMITED, retryAfterMillis = 10_000)
            }
            delay(100)
            result()
        }

        assertThat(runner(provider, queue).run()).isEqualTo(BatchOutcome.Drained)

        assertThat(queue.done).hasSize(6)
        assertThat(currentTime).isAtLeast(10_000)
        assertThat(provider.calls).hasSize(7)
    }

    @Test
    fun `unbrauchbares Bild wird genau einmal neu erzeugt`() = runTest {
        val queue = MemoryQueue(listOf("einmal", "immer"))
        val provider = FakeProvider { name ->
            val first = calls.count { it == name } == 1
            result(if (name == "immer" || first) empty else good, cost = 10)
        }

        runner(provider, queue).run()

        assertThat(queue.done).containsExactly("einmal", 20L)
        assertThat(queue.failed).containsExactly("immer", GenerationProblem.EMPTY_IMAGE)
        assertThat(queue.failedCost).isEqualTo(20)
        assertThat(provider.calls).hasSize(4)
    }

    @Test
    fun `vorübergehender Fehler wird wiederholt, einzelne Ablehnung nicht`() = runTest {
        val queue = MemoryQueue(listOf("wackelig", "abgelehnt", "gut"))
        val provider = FakeProvider { name ->
            when {
                name == "abgelehnt" -> throw GenerationException(GenerationProblem.REJECTED)
                name == "wackelig" && calls.count { it == name } < 3 ->
                    throw GenerationException(GenerationProblem.SERVER_ERROR)
                else -> result()
            }
        }

        assertThat(runner(provider, queue).run()).isEqualTo(BatchOutcome.Drained)

        assertThat(queue.done.keys).containsExactly("wackelig", "gut")
        assertThat(queue.failed).containsExactly("abgelehnt", GenerationProblem.REJECTED)
        assertThat(provider.calls.count { it == "abgelehnt" }).isEqualTo(1)
    }

    @Test
    fun `falscher Schlüssel hält den Batch an und legt Aufträge zurück`() = runTest {
        val queue = MemoryQueue(List(5) { "app$it" })
        val provider = FakeProvider { throw GenerationException(GenerationProblem.INVALID_KEY) }

        val outcome = runner(provider, queue).run()

        assertThat(outcome).isEqualTo(BatchOutcome.Stopped(GenerationProblem.INVALID_KEY))
        assertThat(queue.open).hasSize(5)
        assertThat(queue.failed).isEmpty()
        assertThat(provider.calls.size).isAtMost(2)
    }

    @Test
    fun `Kostenlimit wird auch bei parallelen Aufträgen nicht überschritten`() = runTest {
        val queue = MemoryQueue(List(10) { "app$it" })
        val provider = FakeProvider(parallelism = 4, cost = 100) { delay(50); result(cost = 100) }

        val outcome = runner(provider, queue, limit = 350).run()

        assertThat(outcome).isEqualTo(BatchOutcome.Stopped(GenerationProblem.COST_LIMIT))
        assertThat(queue.spentMicros()).isEqualTo(300)
        assertThat(queue.open).hasSize(7)
    }

    @Test
    fun `Pause lässt laufende Aufträge fertig werden`() = runTest {
        val queue = MemoryQueue(List(6) { "app$it" })
        val provider = FakeProvider { delay(100); result() }
        val job = launch { runner(provider, queue).run() }
        runCurrent()
        queue.paused = true
        job.join()

        assertThat(queue.done).hasSize(2)
        assertThat(queue.open).hasSize(4)
    }

    @Test
    fun `Abbruch legt laufende Aufträge zurück`() = runTest {
        val queue = MemoryQueue(List(3) { "app$it" })
        val started = CompletableDeferred<Unit>()
        val provider = FakeProvider { started.complete(Unit); awaitCancellation() }
        val job = launch { runner(provider, queue).run() }
        started.await()
        runCurrent()
        job.cancel()
        job.join()

        assertThat(queue.open).hasSize(3)
        assertThat(queue.done).isEmpty()
    }
}

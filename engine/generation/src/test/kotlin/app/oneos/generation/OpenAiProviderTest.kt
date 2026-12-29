package app.oneos.generation

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.util.Base64

class OpenAiProviderTest {
    private val server = MockWebServer()
    private val key = "sk-test-geheim"

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun provider(key: String? = this.key) = OpenAiProvider(
        key = key?.let(::Secret),
        imageModel = OpenAiModel.FLARE,
        quality = OpenAiQuality.MEDIUM,
        baseUrl = server.url("/v1/"),
    )

    private fun respond(code: Int, body: String, vararg headers: Pair<String, String>) {
        val builder = MockResponse.Builder().code(code).body(body)
        headers.forEach { (name, value) -> builder.setHeader(name, value) }
        server.enqueue(builder.build())
    }

    private fun failure(provider: OpenAiProvider = provider()) = assertThrows(GenerationException::class.java) {
        runBlocking { provider.generate(GenerationRequest("prompt", byteArrayOf(1))) }
    }

    private fun error(code: String, type: String = "invalid_request_error") =
        """{"error":{"message":"Incorrect API key provided: $key","type":"$type","param":null,"code":"$code"}}"""

    @Test
    fun `schickt Vorlage und Einstellungen und liest Bild und Kosten`() = runBlocking {
        val image = Base64.getEncoder().encodeToString(byteArrayOf(7, 8, 9))
        respond(
            200,
            """{"created":1,"data":[{"b64_json":"$image"}],"usage":{"input_tokens":1300,"output_tokens":1449,
               "total_tokens":2749,"input_tokens_details":{"text_tokens":300,"image_tokens":1000}}}""",
        )

        val result = provider().generate(GenerationRequest("Zeichne", byteArrayOf(1, 2, 3)))

        assertThat((result.image as GeneratedImage.Encoded).bytes).isEqualTo(byteArrayOf(7, 8, 9))
        assertThat(result.costMicros).isEqualTo(300 * 5 + 1000 * 8 + 1449 * 30)
        val request = server.takeRequest()
        val body = checkNotNull(request.body).utf8()
        assertThat(request.url.encodedPath).isEqualTo("/v1/images/edits")
        assertThat(request.headers["Authorization"]).isEqualTo("Bearer $key")
        assertThat(body).contains("gpt-image-2.6-flare")
        assertThat(body).contains("name=\"background\"")
        assertThat(body).contains("transparent")
        assertThat(body).contains("name=\"image[]\"; filename=\"icon.png\"")
        assertThat(body).doesNotContain("input_fidelity")
    }

    @Test
    fun `Referenzbilder folgen auf die Vorlage`() = runBlocking {
        respond(200, """{"data":[{"b64_json":"AQ=="}]}""")

        provider().generate(GenerationRequest("Zeichne", byteArrayOf(1), listOf(byteArrayOf(2), byteArrayOf(3))))

        val body = checkNotNull(server.takeRequest().body).utf8()
        val names = Regex("name=\"image\\[]\"; filename=\"([^\"]+)\"").findAll(body).map { it.groupValues[1] }.toList()
        assertThat(names).containsExactly("icon.png", "reference-1.jpg", "reference-2.jpg").inOrder()
    }

    @Test
    fun `falscher Schlüssel wird erkannt und nirgends wiederholt`() {
        respond(401, error("invalid_api_key"))
        val failure = failure()
        assertThat(failure.problem).isEqualTo(GenerationProblem.INVALID_KEY)
        assertThat(failure.stackTraceToString()).doesNotContain(key)
        assertThat(Secret(key).toString()).doesNotContain(key)
    }

    @Test
    fun `Schlüssel mit ungültigen Zeichen verrät sich nicht`() {
        val broken = "sk-ä\nzeile"
        val failure = failure(provider(broken))
        assertThat(failure.problem).isEqualTo(GenerationProblem.INVALID_KEY)
        assertThat(failure.stackTraceToString()).doesNotContain("zeile")
    }

    @Test
    fun `leeres Guthaben und Rate-Limit sind unterscheidbar`() {
        respond(429, error("insufficient_quota", type = "insufficient_quota"))
        assertThat(failure().problem).isEqualTo(GenerationProblem.QUOTA_EXHAUSTED)

        respond(429, error("rate_limit_exceeded", type = "requests"), "retry-after" to "12")
        val limited = failure()
        assertThat(limited.problem).isEqualTo(GenerationProblem.RATE_LIMITED)
        assertThat(limited.retryAfterMillis).isEqualTo(12_000)
    }

    @Test
    fun `weitere Fehler bekommen eine eigene Ursache`() {
        respond(400, error("moderation_blocked"))
        assertThat(failure().problem).isEqualTo(GenerationProblem.REJECTED)
        respond(404, error("model_not_found"))
        assertThat(failure().problem).isEqualTo(GenerationProblem.MODEL_UNAVAILABLE)
        respond(503, "nicht erreichbar")
        assertThat(failure().problem).isEqualTo(GenerationProblem.SERVER_ERROR)
        respond(200, "<html>")
        assertThat(failure().problem).isEqualTo(GenerationProblem.SERVER_ERROR)
        assertThat(failure(provider(key = null)).problem).isEqualTo(GenerationProblem.NOT_CONFIGURED)
    }

    @Test
    fun `fehlende Verbindung wird erkannt`() {
        val offline = provider()
        server.close()
        assertThat(failure(offline).problem).isEqualTo(GenerationProblem.OFFLINE)
    }
}

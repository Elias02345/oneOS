package app.oneos.generation

import app.oneos.generation.codex.CodexProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.X509TrustManager

/** Schickt Bildaufträge an die selbst gehostete Codex-Bridge und holt die Ergebnisse ab. */
class BridgeProvider(
    private val pairing: BridgePairing?,
    private val pollMillis: Long = 2_000,
    private val timeoutMillis: Long = 8 * 60_000,
) : ImageProvider {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .apply { pairing?.fingerprint?.let { trustOnly(it) } }
        .build()

    override val id = ProviderId.BRIDGE
    override val model = "codex"
    override val parallelism = 2
    override val estimatedCost: CostMicros? = null

    override suspend fun check() {
        val status = parse(Status.serializer(), text(request("v1/status").get().build()))
        if (status.codex != "ready") throw GenerationException(GenerationProblem.BRIDGE_LOGIN_REQUIRED)
    }

    override suspend fun generate(request: GenerationRequest): GenerationResult {
        val encoder = Base64.getEncoder()
        val order = Order(
            prompt = request.prompt,
            image = encoder.encodeToString(request.original),
            references = request.references.take(CodexProvider.MAX_REFERENCES).map(encoder::encodeToString),
        )
        val body = json.encodeToString(Order.serializer(), order).toRequestBody(JSON)
        val job = parse(Job.serializer(), text(request("v1/jobs").post(body).build()))
        var collected = false
        try {
            awaitJob(job.id)
            val image = send(request("v1/jobs/${job.id}/image").get().build()) { it.body.bytes() }
            collected = true
            return GenerationResult(GeneratedImage.Encoded(image))
        } finally {
            // Verwaiste Aufträge würden weiter Kontingent verbrauchen.
            if (!collected) withContext(NonCancellable) { cancelQuietly(job.id) }
        }
    }

    private suspend fun awaitJob(id: String) {
        var waited = 0L
        while (true) {
            val job = parse(Job.serializer(), text(request("v1/jobs/$id").get().build()))
            when (job.state) {
                "done" -> return
                "failed" -> throw GenerationException(problem(job.problem))
            }
            if (waited >= timeoutMillis) throw GenerationException(GenerationProblem.TIMEOUT)
            delay(pollMillis)
            waited += pollMillis
        }
    }

    private suspend fun cancelQuietly(id: String) {
        try {
            text(request("v1/jobs/$id").delete().build())
        } catch (_: GenerationException) {
            // Die Bridge räumt Aufträge nach Ablauf selbst auf.
        }
    }

    private fun request(path: String): Request.Builder {
        val target = pairing ?: throw GenerationException(GenerationProblem.NOT_CONFIGURED)
        return Request.Builder()
            .url("${target.address}/$path".toHttpUrl())
            .header("Authorization", "Bearer ${target.token.reveal()}")
    }

    private suspend fun text(request: Request): String = send(request) { it.body.string() }

    private suspend fun <T> send(request: Request, read: (Response) -> T): T = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).await().use { response ->
                if (!response.isSuccessful) {
                    throw GenerationException(problem(response), response.retryAfterMillis())
                }
                read(response)
            }
        } catch (error: IOException) {
            // Bei mehreren Adressen steckt der Zertifikatsfehler unter Umständen hinter einem Verbindungsfehler.
            throw GenerationException(
                if (error.involves<SSLException>()) GenerationProblem.BRIDGE_UNTRUSTED else error.toProblem(GenerationProblem.BRIDGE_UNREACHABLE),
            )
        }
    }

    private fun problem(response: Response): GenerationProblem = when (response.code) {
        401 -> GenerationProblem.INVALID_KEY
        429 -> GenerationProblem.RATE_LIMITED
        400, 413 -> GenerationProblem.REJECTED
        404 -> GenerationProblem.SERVER_ERROR
        else -> GenerationProblem.SERVER_ERROR
    }

    private fun problem(name: String?): GenerationProblem = when (name) {
        "login_required" -> GenerationProblem.BRIDGE_LOGIN_REQUIRED
        "usage_limit" -> GenerationProblem.QUOTA_EXHAUSTED
        "no_image" -> GenerationProblem.EMPTY_IMAGE
        "timeout" -> GenerationProblem.TIMEOUT
        else -> GenerationProblem.SERVER_ERROR
    }

    private fun <T> parse(serializer: kotlinx.serialization.KSerializer<T>, content: String): T = try {
        json.decodeFromString(serializer, content)
    } catch (_: SerializationException) {
        throw GenerationException(GenerationProblem.SERVER_ERROR)
    }

    @Serializable
    private class Status(val codex: String)

    @Serializable
    private class Order(val prompt: String, val image: String, val references: List<String>)

    @Serializable
    private class Job(val id: String, val state: String, val problem: String? = null)

    private companion object {
        val JSON = "application/json".toMediaType()
        val json = Json { ignoreUnknownKeys = true }

        /**
         * Die Bridge stellt sich ihr Zertifikat selbst aus. Vertraut wird deshalb genau dem Zertifikat,
         * dessen Fingerabdruck beim Koppeln übertragen wurde, der Hostname sagt darüber nichts aus.
         */
        fun OkHttpClient.Builder.trustOnly(fingerprint: String) {
            val manager = PinnedTrustManager(fingerprint)
            val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(manager), null) }
            sslSocketFactory(context.socketFactory, manager)
            hostnameVerifier { _, _ -> true }
        }
    }
}

private class PinnedTrustManager(private val fingerprint: String) : X509TrustManager {
    override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
        val leaf = chain.firstOrNull() ?: throw CertificateException("Kein Zertifikat")
        val digest = MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
        val actual = digest.joinToString("") { "%02x".format(it) }
        if (actual != fingerprint) throw CertificateException("Unbekanntes Zertifikat")
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) =
        throw CertificateException("Client-Zertifikate werden nicht genutzt")

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

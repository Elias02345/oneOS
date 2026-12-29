package app.oneos.generation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit

enum class OpenAiModel(val apiName: String) {
    FLARE("gpt-image-2.6-flare"),
    SUNBURST("gpt-image-2.6-sunburst"),
}

/** [outputTokens] gilt für ein Bild mit 1024 × 1024 Pixeln und dient nur der Schätzung. */
enum class OpenAiQuality(val apiName: String, internal val outputTokens: Long) {
    LOW("low", 824),
    MEDIUM("medium", 1_449),
    HIGH("high", 1_756),
}

/** Preise in US-Dollar je Million Tokens, das entspricht Millionstel Dollar je Token. */
internal object OpenAiPricing {
    private const val TEXT_INPUT = 5L
    private const val IMAGE_INPUT = 8L
    private const val IMAGE_OUTPUT = 30L

    /** Reserve für Prompt und Vorlage. Nach den ersten Bildern zählt der gemessene Durchschnitt. */
    private const val TYPICAL_TEXT_TOKENS = 300L
    private const val TYPICAL_IMAGE_TOKENS = 1_100L

    fun cost(textTokens: Long, imageTokens: Long, outputTokens: Long): Long =
        textTokens * TEXT_INPUT + imageTokens * IMAGE_INPUT + outputTokens * IMAGE_OUTPUT

    val reference = CostMicros(TYPICAL_IMAGE_TOKENS * IMAGE_INPUT)

    fun estimate(quality: OpenAiQuality) = CostMicros(cost(TYPICAL_TEXT_TOKENS, TYPICAL_IMAGE_TOKENS, quality.outputTokens))
}

/** Zeichnet Symbole über den Bildbearbeitungs-Endpunkt der OpenAI-API. */
class OpenAiProvider(
    private val key: Secret?,
    private val imageModel: OpenAiModel,
    private val quality: OpenAiQuality,
    client: OkHttpClient = OkHttpClient(),
    private val baseUrl: HttpUrl = "https://api.openai.com/v1/".toHttpUrl(),
) : ImageProvider {
    private val client = client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.MINUTES)
        .writeTimeout(1, TimeUnit.MINUTES)
        .callTimeout(5, TimeUnit.MINUTES)
        .build()

    override val id = ProviderId.OPENAI
    override val model: String get() = "${imageModel.apiName} (${quality.apiName})"
    override val parallelism = 4
    override val estimatedCost = OpenAiPricing.estimate(quality)
    override val costPerReference = OpenAiPricing.reference

    override suspend fun generate(request: GenerationRequest): GenerationResult {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", imageModel.apiName)
            .addFormDataPart("prompt", request.prompt)
            .addFormDataPart("image[]", "icon.png", request.original.toRequestBody(PNG))
            .apply {
                request.references.forEachIndexed { index, image ->
                    addFormDataPart("image[]", "reference-${index + 1}.jpg", image.toRequestBody(JPEG))
                }
            }
            .addFormDataPart("background", "transparent")
            .addFormDataPart("output_format", "png")
            .addFormDataPart("quality", quality.apiName)
            .addFormDataPart("size", "1024x1024")
            .addFormDataPart("n", "1")
            .build()
        val content = send(authorized("images/edits").post(body).build())
        val response = try {
            json.decodeFromString(ImagesResponse.serializer(), content)
        } catch (_: SerializationException) {
            throw GenerationException(GenerationProblem.SERVER_ERROR)
        }
        val image = response.data.firstOrNull()?.image?.let(::decode)
            ?: throw GenerationException(GenerationProblem.EMPTY_IMAGE)
        return GenerationResult(GeneratedImage.Encoded(image), response.usage?.cost())
    }

    override suspend fun check() {
        send(authorized("models/${imageModel.apiName}").get().build())
    }

    private fun authorized(path: String): Request.Builder {
        val secret = key ?: throw GenerationException(GenerationProblem.NOT_CONFIGURED)
        return try {
            Request.Builder().url(checkNotNull(baseUrl.resolve(path))).header("Authorization", "Bearer ${secret.reveal()}")
        } catch (_: IllegalArgumentException) {
            // OkHttp nennt ungültige Header im Fehlertext, darum hier ohne Ursache weiterreichen.
            throw GenerationException(GenerationProblem.INVALID_KEY)
        }
    }

    private suspend fun send(request: Request): String = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).await().use { response ->
                val content = response.body.string()
                if (!response.isSuccessful) {
                    throw GenerationException(problem(response, content), response.retryAfterMillis())
                }
                content
            }
        } catch (error: IOException) {
            throw GenerationException(error.toProblem(unreachable = GenerationProblem.OFFLINE))
        }
    }

    private fun problem(response: Response, content: String): GenerationProblem {
        val error = try {
            json.decodeFromString(ErrorResponse.serializer(), content).error
        } catch (_: SerializationException) {
            null
        }
        val code = error?.code.orEmpty()
        return when {
            code in quotaCodes || error?.type == "insufficient_quota" -> GenerationProblem.QUOTA_EXHAUSTED
            code == "moderation_blocked" || code == "content_policy_violation" -> GenerationProblem.REJECTED
            code == "model_not_found" -> GenerationProblem.MODEL_UNAVAILABLE
            response.code == 401 -> GenerationProblem.INVALID_KEY
            response.code == 402 -> GenerationProblem.QUOTA_EXHAUSTED
            response.code == 403 || response.code == 404 -> GenerationProblem.MODEL_UNAVAILABLE
            response.code == 429 -> GenerationProblem.RATE_LIMITED
            response.code == 408 || response.code == 504 -> GenerationProblem.TIMEOUT
            response.code >= 500 -> GenerationProblem.SERVER_ERROR
            else -> GenerationProblem.REJECTED
        }
    }

    private fun decode(value: String): ByteArray? = try {
        Base64.getDecoder().decode(value).takeIf { it.isNotEmpty() }
    } catch (_: IllegalArgumentException) {
        null
    }

    @Serializable
    private class ImagesResponse(val data: List<Image> = emptyList(), val usage: Usage? = null)

    @Serializable
    private class Image(@SerialName("b64_json") val image: String? = null)

    @Serializable
    private class Usage(
        @SerialName("input_tokens") val inputTokens: Long = 0,
        @SerialName("output_tokens") val outputTokens: Long = 0,
        @SerialName("input_tokens_details") val details: InputDetails? = null,
    ) {
        fun cost(): Long = OpenAiPricing.cost(
            textTokens = details?.textTokens ?: 0,
            // Ohne Aufschlüsselung zählt alles zum höheren Bildpreis.
            imageTokens = details?.imageTokens ?: inputTokens,
            outputTokens = outputTokens,
        )
    }

    @Serializable
    private class InputDetails(
        @SerialName("text_tokens") val textTokens: Long = 0,
        @SerialName("image_tokens") val imageTokens: Long = 0,
    )

    @Serializable
    private class ErrorResponse(val error: ApiError? = null)

    @Serializable
    private class ApiError(val code: String? = null, val type: String? = null)

    private companion object {
        val PNG = "image/png".toMediaType()
        val JPEG = "image/jpeg".toMediaType()
        val json = Json { ignoreUnknownKeys = true }
        val quotaCodes = setOf("insufficient_quota", "billing_hard_limit_reached", "billing_not_active")
    }
}

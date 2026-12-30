package app.oneos.generation.codex

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.net.InetAddress
import java.net.Socket
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/** Bildauftrag, wie er bei OpenAI angekommen ist. */
class ReceivedImageRequest(val prompt: String, val images: Int, val model: String, val background: String)

/**
 * Stellt die Server nach, mit denen die Codex CLI spricht: Anmeldung, Modell und Bildwerkzeug.
 * So läuft das echte Programm ohne Konto und ohne Netz.
 */
class FakeOpenAi(private val picture: ByteArray) : AutoCloseable {
    private val authority = HeldCertificate.Builder().certificateAuthority(0).commonName("oneOS Test").build()
    private val certificate = HeldCertificate.Builder().signedBy(authority)
        .addSubjectAlternativeName("chatgpt.com").addSubjectAlternativeName("auth.openai.com").build()
    private val server = MockWebServer().apply {
        val certificates = HandshakeCertificates.Builder().heldCertificate(certificate, authority.certificate).build()
        useHttps(certificates.sslSocketFactory())
        dispatcher = Answers()
        start(InetAddress.getByName("127.0.0.1"), 0)
    }

    val trusted get() = authority.certificate
    val imageRequests = CopyOnWriteArrayList<ReceivedImageRequest>()

    /** Der Nutzer hat den Code im Browser bestätigt. */
    @Volatile
    var isConfirmed = false

    /** Das Kontingent des Kontos ist aufgebraucht. */
    @Volatile
    var isExhausted = false

    /** Leitet jede Adresse auf diesen Server um. */
    fun proxy() = LoopbackProxy { _, _ -> Socket("127.0.0.1", server.port) }

    override fun close() = server.close()

    private inner class Answers : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.url.encodedPath
            return when {
                path.endsWith("/deviceauth/usercode") -> json("""{"device_auth_id":"device","user_code":"$CODE","interval":"1"}""")
                path.endsWith("/deviceauth/token") -> if (isConfirmed) {
                    json("""{"authorization_code":"code","code_challenge":"challenge","code_verifier":"verifier"}""")
                } else {
                    json("{}", 403)
                }
                path.endsWith("/oauth/token") -> token().let { json("""{"id_token":"$it","access_token":"$it","refresh_token":"refresh"}""") }
                path.endsWith("/accounts/check") -> json(
                    """{"accounts":[{"id":"account","workspace_backend_origin":"https://chatgpt.com","account_routing_override":"NO_CONSTRAINT"}]}""",
                )
                path.endsWith("/responses") -> if (request.method == "POST") respond(request) else json("{}", 426)
                path.endsWith("/images/edits") -> edit(request)
                else -> json("{}", 404)
            }
        }
    }

    /** Verhält sich wie das Sprachmodell: ruft einmal das Bildwerkzeug auf und antwortet danach. */
    private fun respond(request: RecordedRequest): MockResponse {
        if (isExhausted) return json("""{"error":{"type":"usage_limit_reached","message":"limit","plan_type":"plus","resets_in_seconds":3600}}""", 429)
        val input = parse(request)["input"] as JsonArray
        val content = input.map { it as JsonObject }.filter { it.string("role") == "user" }.flatMap { it["content"] as? JsonArray ?: emptyList() }
            .map { it as JsonObject }
        val item = if (input.any { (it as JsonObject).string("type") == "custom_tool_call_output" }) {
            """{"type":"message","role":"assistant","id":"message","content":[{"type":"output_text","text":"DONE"}]}"""
        } else {
            val prompt = content.mapNotNull { it.string("text") }.first { "<<<DESCRIPTION" in it }
                .substringAfter("<<<DESCRIPTION\n").substringBefore("\nDESCRIPTION>>>")
            val images = content.count { it.string("type") == "input_image" }
            val arguments = """{"prompt":${JsonPrimitive(prompt)},"transparent_background":true,"num_last_images_to_include":$images}"""
            val script = JsonPrimitive("const result = await tools.image_gen__imagegen($arguments); generatedImage(result);")
            """{"type":"custom_tool_call","call_id":"call","name":"exec","input":$script}"""
        }
        val events = listOf(
            "response.created" to """{"type":"response.created","response":{"id":"response"}}""",
            "response.output_item.done" to """{"type":"response.output_item.done","item":$item}""",
            "response.completed" to """{"type":"response.completed","response":{"id":"response","usage":{"input_tokens":0,"output_tokens":0,"total_tokens":0}}}""",
        )
        return MockResponse.Builder().addHeader("Content-Type", "text/event-stream")
            .body(events.joinToString("") { (name, data) -> "event: $name\ndata: $data\n\n" }).build()
    }

    private fun edit(request: RecordedRequest): MockResponse {
        val order = parse(request)
        imageRequests += ReceivedImageRequest(
            order.string("prompt").orEmpty(), (order["images"] as JsonArray).size, order.string("model").orEmpty(), order.string("background").orEmpty(),
        )
        return json("""{"created":1,"data":[{"b64_json":"${Base64.getEncoder().encodeToString(picture)}"}],"background":"transparent"}""")
    }

    private fun token(): String {
        fun part(content: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(content.toByteArray())
        val now = System.currentTimeMillis() / 1000
        val claims = """{"email":"$EMAIL","iat":$now,"exp":${now + 86_400},""" +
            """"https://api.openai.com/auth":{"chatgpt_plan_type":"plus","chatgpt_account_id":"account","chatgpt_user_id":"user"}}"""
        return listOf("""{"alg":"none","typ":"JWT"}""", claims, "signature").joinToString(".", transform = ::part)
    }

    private fun parse(request: RecordedRequest) = Json.parseToJsonElement(checkNotNull(request.body).utf8()) as JsonObject

    private fun json(content: String, status: Int = 200) =
        MockResponse.Builder().code(status).addHeader("Content-Type", "application/json").body(content).build()

    private fun JsonObject.string(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull

    companion object {
        const val CODE = "ABCD-12345"
        const val EMAIL = "test@example.com"

        /** Der Testserver liest nur unkomprimierte Anfragen. */
        val ARGUMENTS = listOf("--disable", "enable_request_compression")
    }
}

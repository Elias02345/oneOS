package app.oneos.generation

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.security.MessageDigest

class BridgeProviderTest {
    private val server = MockWebServer()
    private val certificate = HeldCertificate.Builder().commonName("oneos-bridge").build()
    private val token = "t".repeat(43)

    @Before
    fun start() {
        val certificates = HandshakeCertificates.Builder().heldCertificate(certificate).build()
        server.useHttps(certificates.sslSocketFactory())
        server.start()
    }

    @After
    fun stop() = server.close()

    private fun pairing(fingerprint: String = fingerprint(), host: String = server.hostName) =
        checkNotNull(BridgePairing.create("https://$host:${server.port}", token, fingerprint))

    private fun fingerprint() = MessageDigest.getInstance("SHA-256").digest(certificate.certificate.encoded)
        .joinToString("") { "%02x".format(it) }

    private fun respond(code: Int, body: String) =
        server.enqueue(MockResponse.Builder().code(code).body(body).build())

    private fun provider(pairing: BridgePairing? = pairing()) = BridgeProvider(pairing, pollMillis = 5, timeoutMillis = 50)

    private fun failure(provider: BridgeProvider = provider()) = assertThrows(GenerationException::class.java) {
        runBlocking { provider.generate(GenerationRequest("prompt", byteArrayOf(1))) }
    }

    @Test
    fun `wartet auf den Auftrag und holt das Bild`() = runBlocking {
        respond(202, """{"id":"a1","state":"queued"}""")
        respond(200, """{"id":"a1","state":"running"}""")
        respond(200, """{"id":"a1","state":"done"}""")
        respond(200, "PNG")

        val result = provider().generate(GenerationRequest("prompt", byteArrayOf(1), listOf(byteArrayOf(2))))

        assertThat((result.image as GeneratedImage.Encoded).bytes.decodeToString()).isEqualTo("PNG")
        assertThat(result.costMicros).isNull()
        val order = server.takeRequest()
        assertThat(order.headers["Authorization"]).isEqualTo("Bearer $token")
        assertThat(checkNotNull(order.body).utf8()).isEqualTo("""{"prompt":"prompt","image":"AQ==","references":["Ag=="]}""")
    }

    @Test
    fun `gescheiterter Auftrag nennt die Ursache und wird aufgeräumt`() {
        respond(202, """{"id":"a1","state":"queued"}""")
        respond(200, """{"id":"a1","state":"failed","problem":"usage_limit"}""")
        respond(200, "{}")

        assertThat(failure().problem).isEqualTo(GenerationProblem.QUOTA_EXHAUSTED)
        repeat(2) { server.takeRequest() }
        assertThat(server.takeRequest().method).isEqualTo("DELETE")
    }

    @Test
    fun `fremdes Zertifikat wird abgelehnt`() {
        for (host in listOf(server.hostName, "127.0.0.1")) {
            val failure = failure(provider(pairing("0".repeat(64), host)))
            assertThat(failure.problem).isEqualTo(GenerationProblem.BRIDGE_UNTRUSTED)
        }
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun `falsches Token, fehlende Anmeldung und fehlende Bridge sind unterscheidbar`() {
        respond(401, "{}")
        assertThat(failure().problem).isEqualTo(GenerationProblem.INVALID_KEY)
        respond(200, """{"codex":"login_required"}""")
        val login = assertThrows(GenerationException::class.java) { runBlocking { provider().check() } }
        assertThat(login.problem).isEqualTo(GenerationProblem.BRIDGE_LOGIN_REQUIRED)
        assertThat(failure(provider(null)).problem).isEqualTo(GenerationProblem.NOT_CONFIGURED)
        val offline = provider()
        server.close()
        assertThat(failure(offline).problem).isEqualTo(GenerationProblem.BRIDGE_UNREACHABLE)
    }

    @Test
    fun `Kopplung übersteht den Weg durch den QR-Code`() {
        val original = pairing()
        val copy = checkNotNull(BridgePairing.parse(original.toUri()))
        assertThat(copy.address).isEqualTo(original.address)
        assertThat(copy.token.reveal()).isEqualTo(token)
        assertThat(copy.fingerprint).isEqualTo(original.fingerprint)
        assertThat(copy.toString()).doesNotContain(token)
    }

    @Test
    fun `ungültige Kopplungen werden abgelehnt`() {
        assertThat(BridgePairing.parse("https://example.com")).isNull()
        assertThat(BridgePairing.create("http://192.168.1.5:8787", token, "")).isNull()
        assertThat(BridgePairing.create("https://192.168.1.5:8787", "kurz", "")).isNull()
        assertThat(BridgePairing.create("https://192.168.1.5:8787", token, "abc")).isNull()
    }
}

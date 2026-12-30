package app.oneos.generation.codex

import app.oneos.generation.GeneratedImage
import app.oneos.generation.GenerationException
import app.oneos.generation.GenerationProblem
import app.oneos.generation.GenerationRequest
import app.oneos.generation.Secret
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.Base64

/**
 * Lässt die echte Codex CLI gegen nachgestellte Server laufen. `CODEX_BIN` nennt den Ordner mit den Programmen,
 * ohne ihn werden die Tests übersprungen. Auf Android läuft derselbe Ablauf in jedem CI-Lauf.
 */
class CodexClientTest {
    @get:Rule
    val folder = TemporaryFolder(File(System.getProperty("user.home")))

    private val picture = byteArrayOf(1, 2, 3, 4)
    private val scope = CoroutineScope(Dispatchers.Default)
    private val accounts = MemoryAccounts()
    private lateinit var server: FakeOpenAi
    private lateinit var home: File

    @Before
    fun prepare() {
        assumeTrue(System.getenv("CODEX_BIN") != null)
        server = FakeOpenAi(picture)
        home = folder.newFolder("home")
    }

    @After
    fun close() {
        scope.cancel()
        if (::server.isInitialized) server.close()
    }

    private fun client(home: File = this.home, proxy: () -> LoopbackProxy = server::proxy) =
        CodexClient(DesktopCodex(home, server), accounts, scope, "test", proxy, idleMillis = 300)

    private fun request(references: Int = 0) =
        GenerationRequest("Symbol für „Uhr“\nmit Glas", ICON, List(references) { ICON })

    @Test
    fun `meldet an, zeichnet und lässt keine Anmeldung im Klartext zurück`() = runBlocking {
        val client = client()
        var shown: DeviceCode? = null
        client.signIn { code ->
            shown = code
            server.isConfirmed = true
        }
        assertThat(shown?.code).isEqualTo(FakeOpenAi.CODE)
        assertThat(shown?.url).isEqualTo("https://auth.openai.com/codex/device")
        assertThat(accounts.read()?.email).isEqualTo(FakeOpenAi.EMAIL)
        assertThat(accounts.read()?.plan).isEqualTo("plus")

        val results = listOf(async { CodexProvider(client).generate(request()) }, async { CodexProvider(client).generate(request(references = 6)) }).awaitAll()
        results.forEach { assertThat((it.image as GeneratedImage.Encoded).bytes).isEqualTo(picture) }
        assertThat(server.imageRequests.map { it.images }).containsExactly(1, 5)
        assertThat(server.imageRequests.map { it.prompt }.toSet()).containsExactly(request().prompt)
        assertThat(server.imageRequests.map { it.model }.toSet()).containsExactly(CodexProvider.MODEL)
        assertThat(server.imageRequests.map { it.background }.toSet()).containsExactly("transparent")

        delay(1_500)
        assertThat(home.walk().filter(File::isFile).map(File::getName).toList()).containsExactly("installation_id")

        // Nach dem Neustart reicht die gespeicherte Anmeldung.
        assertThat(client().draw("x", ICON, emptyList())).isEqualTo(picture)
    }

    @Test
    fun `nennt aufgebrauchtes Kontingent`() = runBlocking {
        val client = client()
        client.signIn { server.isConfirmed = true }
        server.isExhausted = true
        assertThat(problem { client.draw("x", ICON, emptyList()) }).isEqualTo(GenerationProblem.QUOTA_EXHAUSTED)
    }

    @Test
    fun `erkennt fehlende Verbindung und fehlende Anmeldung`() = runBlocking {
        val offline = client(folder.newFolder()) { LoopbackProxy { _, _ -> throw IOException("aus") } }
        val online = client()
        assertThat(problem { online.draw("x", ICON, emptyList()) }).isEqualTo(GenerationProblem.SIGN_IN_REQUIRED)
        assertThat(problem { offline.signIn {} }).isEqualTo(GenerationProblem.OFFLINE)
        online.signIn { server.isConfirmed = true }
        delay(1_000)
        assertThat(problem { offline.draw("x", ICON, emptyList()) }).isEqualTo(GenerationProblem.OFFLINE)
        assertThat(problem { offline.check() }).isEqualTo(GenerationProblem.OFFLINE)
    }

    @Test
    fun `abmelden löscht die Anmeldung`() = runBlocking {
        val client = client()
        client.signIn { server.isConfirmed = true }
        client.signOut()
        assertThat(accounts.read()).isNull()
        assertThat(File(home, "auth.json").exists()).isFalse()
    }

    private suspend fun problem(block: suspend () -> Unit): GenerationProblem? = try {
        block()
        null
    } catch (error: GenerationException) {
        error.problem
    }

    private class MemoryAccounts : CodexAccountStore {
        private var stored: Secret? = null

        override fun read() = stored?.let(CodexAccount::parse)

        override fun write(account: CodexAccount?) {
            stored = account?.toSecret()
        }
    }

    private class DesktopCodex(override val home: File, private val server: FakeOpenAi) : CodexRuntime {
        private val programs = File(System.getenv("CODEX_BIN").orEmpty())
        override val isAvailable = true

        override fun start(proxy: LoopbackProxy): CodexProcess {
            val certificate = File(home, "ca.pem").apply {
                writeText("-----BEGIN CERTIFICATE-----\n${Base64.getMimeEncoder().encodeToString(server.trusted.encoded)}\n-----END CERTIFICATE-----\n")
            }
            val host = ProcessBuilder(listOf(File(programs, "codex-code-mode-host").path) + CodexArguments.scriptHost()).start()
            val address = checkNotNull(CodexArguments.scriptHostAddress(host.inputStream.bufferedReader().readLine()))
            val codex = ProcessBuilder(listOf(File(programs, "codex").path) + CodexArguments.appServer(address) + FakeOpenAi.ARGUMENTS)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .apply {
                    environment().clear()
                    environment() += mapOf("HOME" to home.path, "CODEX_HOME" to home.path, "HTTPS_PROXY" to proxy.address, "SSL_CERT_FILE" to certificate.path)
                }
                .start()
            return object : CodexProcess {
                override val input = codex.inputStream
                override val output = codex.outputStream

                override fun close() {
                    codex.destroyForcibly().waitFor()
                    host.destroyForcibly().waitFor()
                }
            }
        }
    }

    private companion object {
        val ICON: ByteArray = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
        )
    }
}

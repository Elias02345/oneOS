package app.oneos

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.oneos.data.CodexAccounts
import app.oneos.data.SecretStore
import app.oneos.device.BundledCodex
import app.oneos.generation.GeneratedImage
import app.oneos.generation.GenerationRequest
import app.oneos.generation.codex.CodexClient
import app.oneos.generation.codex.CodexProvider
import app.oneos.generation.codex.DeviceCode
import app.oneos.generation.codex.FakeOpenAi
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Base64

/**
 * Startet das echte Codex-Programm auf dem Gerät gegen nachgestellte Server von OpenAI.
 * Läuft nur auf ARM, der Emulator auf x86 bleibt außen vor.
 */
@RunWith(AndroidJUnit4::class)
class CodexTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val icon = Base64.getDecoder().decode(ICON)
    private val server = FakeOpenAi(icon)
    private val runtime = BundledCodex(context, { listOf(server.trusted) }, FakeOpenAi.ARGUMENTS)
    private val accounts = CodexAccounts(SecretStore(context))
    private val scope = CoroutineScope(Dispatchers.Default)

    @After
    fun close() {
        accounts.write(null)
        scope.cancel()
        server.close()
    }

    @Test
    fun signsInWithCodeAndDrawsThroughBundledCodex() = runBlocking {
        assertThat(runtime.isAvailable).isTrue()
        // Ohne den Aufruf-Filter für Apps wäre das Ergebnis nichts wert.
        assertThat(File("/proc/self/status").readLines()).contains("Seccomp:\t2")
        val client = CodexClient(runtime, accounts, scope, "test", server::proxy, idleMillis = 300)
        var shown: DeviceCode? = null
        client.signIn { code ->
            shown = code
            server.isConfirmed = true
        }
        assertThat(shown?.code).isEqualTo(FakeOpenAi.CODE)
        assertThat(accounts.read()?.email).isEqualTo(FakeOpenAi.EMAIL)

        val result = CodexProvider(client).generate(GenerationRequest("Uhr aus Glas", icon))
        assertThat((result.image as GeneratedImage.Encoded).bytes).isEqualTo(icon)
        assertThat(server.imageRequests.single().prompt).isEqualTo("Uhr aus Glas")

        delay(2_000)
        assertThat(File(runtime.home, "auth.json").exists()).isFalse()
    }

    private companion object {
        const val ICON = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg=="
    }
}

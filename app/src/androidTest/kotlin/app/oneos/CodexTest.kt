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

/** Startet das echte Codex-Programm auf dem Gerät gegen nachgestellte Server von OpenAI. */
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

    @Test
    fun tempDiagnose() {
        val folder = context.applicationInfo.nativeLibraryDir
        val report = StringBuilder(folder + " " + File(folder).list()?.toList() + "\n")
        runtime.home.mkdirs()
        for (command in listOf(listOf("$folder/libcodex.so", "--version"), listOf("$folder/libcodex_host.so", "--help"), listOf("$folder/libcodex_host.so", "--listen", "grpc://127.0.0.1:0"), listOf("$folder/libcodex.so", "app-server", "--stdio"))) {
            report.append("== ").append(command.joinToString(" ").substringAfterLast('/')).append('\n')
            try {
                val process = ProcessBuilder(command).directory(runtime.home).redirectErrorStream(true).apply { environment()["CODEX_HOME"] = runtime.home.path; environment()["HOME"] = runtime.home.path }.start()
                val output = StringBuilder()
                val reader = kotlin.concurrent.thread { try { process.inputStream.bufferedReader().forEachLine { if (output.length < 3000) output.append(it).append('\n') } } catch (_: Exception) {} }
                val ended = process.waitFor(4, java.util.concurrent.TimeUnit.SECONDS)
                val code = if (ended) process.exitValue() else null
                process.destroyForcibly()
                reader.join(1000)
                report.append("exit $code\n").append(output)
            } catch (error: Exception) {
                report.append(error.toString()).append('\n')
            }
        }
        val log = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "400")).inputStream.bufferedReader().readLines().filter { "avc" in it || "codex" in it || "SIGSYS" in it || "seccomp" in it || "DEBUG" in it }
        report.append(log.takeLast(60).joinToString("\n"))
        throw AssertionError(report.toString())
    }

    @Test
    fun tempRealServerAnswersWithCode() = runBlocking {
        val client = CodexClient(BundledCodex(context), accounts, scope, "test", idleMillis = 300)
        var shown: DeviceCode? = null
        kotlinx.coroutines.withTimeoutOrNull(25_000) { client.signIn { shown = it } }
        assertThat(shown?.url).isEqualTo("https://auth.openai.com/codex/device")
        assertThat(shown?.code).matches("[A-Z0-9]{4}-[A-Z0-9]{4,6}")
    }

    private companion object {
        const val ICON = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg=="
    }
}

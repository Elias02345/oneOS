package app.oneos.data

import app.oneos.generation.GenerationProblem
import app.oneos.generation.codex.CodexAccount
import app.oneos.generation.codex.CodexAccountStore
import app.oneos.generation.codex.CodexClient
import app.oneos.generation.codex.CodexProcess
import app.oneos.generation.codex.CodexRuntime
import app.oneos.generation.codex.LoopbackProxy
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.PipedInputStream
import java.io.PipedOutputStream
import kotlin.concurrent.thread

class ChatGptSignInTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.Default)

    @After
    fun close() = scope.cancel()

    @Test
    fun `nach Abbruch und Neustart zählt nur der neue Code`() = runBlocking {
        val signIn = ChatGptSignIn(client(ScriptedCodex(folder.root)), scope)
        signIn.start()
        assertThat(waiting(signIn).code).isEqualTo("CODE-1")
        repeat(20) { round ->
            signIn.cancel()
            assertThat(signIn.state.value).isEqualTo(SignInState.Idle)
            signIn.start()
            assertThat(waiting(signIn).code).isEqualTo("CODE-${round + 2}")
        }
    }

    @Test
    fun `meldet, wenn Codex nicht startet`() = runBlocking {
        val broken = object : CodexRuntime {
            override val isAvailable = true
            override val home: File = folder.root

            override fun start(proxy: LoopbackProxy): CodexProcess = throw IOException("fehlt")
        }
        val signIn = ChatGptSignIn(client(broken), scope)
        signIn.start()
        val failed = withTimeout(5_000) { signIn.state.first { it is SignInState.Failed } }
        assertThat(failed).isEqualTo(SignInState.Failed(GenerationProblem.SERVER_ERROR))
    }

    private suspend fun waiting(signIn: ChatGptSignIn) =
        withTimeout(5_000) { signIn.state.first { it is SignInState.Waiting } } as SignInState.Waiting

    private fun client(runtime: CodexRuntime) = CodexClient(runtime, NoAccounts, scope, "test")

    private object NoAccounts : CodexAccountStore {
        override fun read(): CodexAccount? = null

        override fun write(account: CodexAccount?) = Unit
    }

    /** Beantwortet Anfragen wie der App-Server und nummeriert die Codes. */
    private class ScriptedCodex(override val home: File) : CodexRuntime {
        override val isAvailable = true

        override fun start(proxy: LoopbackProxy): CodexProcess {
            val requests = PipedInputStream()
            val answers = PipedOutputStream()
            val process = object : CodexProcess {
                override val input = PipedInputStream(answers, 65_536)
                override val output = PipedOutputStream(requests)

                override fun close() = output.close()
            }
            thread(isDaemon = true) {
                var codes = 0
                requests.bufferedReader().forEachLine { line ->
                    val id = Regex("\"id\":(\\d+)").find(line)?.groupValues?.get(1) ?: return@forEachLine
                    val result = if ("account/login/start" in line) {
                        codes++
                        """{"loginId":"$codes","verificationUrl":"https://auth.openai.com/codex/device","userCode":"CODE-$codes"}"""
                    } else {
                        "{}"
                    }
                    answers.write("{\"id\":$id,\"result\":$result}\n".toByteArray())
                    answers.flush()
                }
            }
            return process
        }
    }
}

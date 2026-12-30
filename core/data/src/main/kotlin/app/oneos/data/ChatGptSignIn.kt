package app.oneos.data

import app.oneos.generation.GenerationException
import app.oneos.generation.GenerationProblem
import app.oneos.generation.codex.CodexAccount
import app.oneos.generation.codex.CodexAccountStore
import app.oneos.generation.codex.CodexClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Legt die Anmeldung von Codex verschlüsselt ab. */
class CodexAccounts(private val secrets: SecretStore) : CodexAccountStore {
    override fun read(): CodexAccount? = secrets.read(SecretStore.CODEX)?.let(CodexAccount::parse)

    override fun write(account: CodexAccount?) = secrets.write(SecretStore.CODEX, account?.toSecret())
}

sealed interface SignInState {
    data object Idle : SignInState

    /** Codex fordert einen Code an. */
    data object Preparing : SignInState

    /** Der Nutzer bestätigt [code] gerade im Browser unter [url]. */
    data class Waiting(val url: String, val code: String) : SignInState
    data class Failed(val problem: GenerationProblem) : SignInState
}

/** Führt die Anmeldung bei ChatGPT. Sie überlebt den Wechsel in den Browser und gehört deshalb keiner Ansicht. */
class ChatGptSignIn(private val codex: CodexClient, private val scope: CoroutineScope) {
    private val current = MutableStateFlow<SignInState>(SignInState.Idle)
    private var job: Job? = null

    val state: StateFlow<SignInState> = current

    /** Falsch auf Geräten, für deren Prozessor es Codex nicht gibt. */
    val isAvailable: Boolean get() = codex.isAvailable

    @Synchronized
    fun start() {
        if (job?.isActive == true) return
        current.value = SignInState.Preparing
        job = scope.launch {
            val result = try {
                codex.signIn { if (isActive) current.value = SignInState.Waiting(it.url, it.code) }
                SignInState.Idle
            } catch (error: GenerationException) {
                SignInState.Failed(error.problem)
            }
            // Ein abgebrochener Vorgang darf den Zustand eines neuen nicht überschreiben.
            if (isActive) current.value = result
        }
    }

    @Synchronized
    fun cancel() {
        job?.cancel()
        current.value = SignInState.Idle
    }

    fun signOut() {
        cancel()
        scope.launch { codex.signOut() }
    }
}

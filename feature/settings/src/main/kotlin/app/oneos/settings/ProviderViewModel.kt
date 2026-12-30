package app.oneos.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.oneos.data.AppGraph
import app.oneos.data.AppSettings
import app.oneos.data.SecretStore
import app.oneos.generation.BridgePairing
import app.oneos.generation.GenerationException
import app.oneos.generation.GenerationProblem
import app.oneos.generation.OpenAiModel
import app.oneos.generation.OpenAiQuality
import app.oneos.generation.ProviderId
import app.oneos.generation.Secret
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface CheckState {
    data object None : CheckState
    data object Running : CheckState
    data object Passed : CheckState
    data class Failed(val problem: GenerationProblem) : CheckState
}

data class ProviderState(
    val settings: AppSettings,
    val hasOpenAiKey: Boolean,
    val bridgeAddress: String?,
    val check: CheckState,
    val chatGpt: ChatGptState = ChatGptState(),
) {
    /** Der gewählte Anbieter kann sofort arbeiten. */
    val ready: Boolean
        get() = when (settings.provider) {
            ProviderId.CODEX -> chatGpt.signedIn
            ProviderId.OPENAI -> hasOpenAiKey
            ProviderId.BRIDGE -> bridgeAddress != null
            ProviderId.TEST -> true
            null -> false
        }

    val consented: Boolean get() = settings.provider == ProviderId.TEST || settings.provider in settings.consented
}

class ProviderViewModel(private val graph: AppGraph) : ViewModel() {
    private val check = MutableStateFlow<CheckState>(CheckState.None)
    private var checking: Job? = null

    val state: StateFlow<ProviderState?> = combine(
        graph.settings.settings, graph.secrets.revision, check, graph.chatGpt.state,
    ) { settings, _, check, signIn ->
        val account = graph.providers.codexAccount()
        ProviderState(
            settings = settings,
            hasOpenAiKey = graph.providers.isConfigured(ProviderId.OPENAI),
            bridgeAddress = graph.providers.bridgePairing()?.address,
            check = check,
            chatGpt = ChatGptState(graph.chatGpt.isAvailable, account != null, account?.email, account?.plan, signIn),
        )
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Auch der Scanner speichert Zugangsdaten. Geprüft wird immer hier, wo das Ergebnis zu sehen ist.
        viewModelScope.launch {
            graph.secrets.revision.drop(1).collect {
                checking?.cancel()
                check.value = CheckState.None
                val provider = graph.settings.current().provider
                if (provider != null && withContext(Dispatchers.IO) { graph.providers.isConfigured(provider) }) check(provider)
            }
        }
    }

    fun select(provider: ProviderId) {
        checking?.cancel()
        check.value = CheckState.None
        viewModelScope.launch { graph.settings.update { it.copy(provider = provider) } }
    }

    fun consent() = viewModelScope.launch {
        graph.settings.update { settings ->
            settings.copy(consented = settings.consented + listOfNotNull(settings.provider))
        }
    }

    fun selectModel(model: OpenAiModel) = viewModelScope.launch { graph.settings.update { it.copy(openAiModel = model) } }

    fun selectQuality(quality: OpenAiQuality) = viewModelScope.launch { graph.settings.update { it.copy(openAiQuality = quality) } }

    fun saveKey(key: String) = store(SecretStore.OPENAI_KEY, Secret(key.trim()))

    fun removeKey() = store(SecretStore.OPENAI_KEY, null)

    fun pair(pairing: BridgePairing) = store(SecretStore.BRIDGE, Secret(pairing.toUri()))

    fun removeBridge() = store(SecretStore.BRIDGE, null)

    fun signIn() = graph.chatGpt.start()

    fun cancelSignIn() = graph.chatGpt.cancel()

    fun signOut() = graph.chatGpt.signOut()

    fun check(provider: ProviderId) {
        checking?.cancel()
        checking = viewModelScope.launch {
            check.value = CheckState.Running
            check.value = try {
                graph.providers.create(provider).check()
                CheckState.Passed
            } catch (error: GenerationException) {
                CheckState.Failed(error.problem)
            }
        }
    }

    private fun store(name: String, secret: Secret?) = viewModelScope.launch(Dispatchers.IO) { graph.secrets.write(name, secret) }
}

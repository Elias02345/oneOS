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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
) {
    /** Der gewählte Anbieter kann sofort arbeiten. */
    val ready: Boolean
        get() = when (settings.provider) {
            ProviderId.OPENAI -> hasOpenAiKey
            ProviderId.BRIDGE -> bridgeAddress != null
            ProviderId.TEST -> true
            null -> false
        }

    val consented: Boolean get() = settings.provider == ProviderId.TEST || settings.provider in settings.consented
}

class ProviderViewModel(private val graph: AppGraph) : ViewModel() {
    private val check = MutableStateFlow<CheckState>(CheckState.None)

    /** Zählt hoch, wenn sich Zugangsdaten ändern. Die Daten selbst gelangen nie in den Zustand. */
    private val credentials = MutableStateFlow(0)
    private var checking: Job? = null

    val state: StateFlow<ProviderState?> = combine(graph.settings.settings, credentials, check) { settings, _, check ->
        ProviderState(
            settings = settings,
            hasOpenAiKey = graph.providers.isConfigured(ProviderId.OPENAI),
            bridgeAddress = graph.providers.bridgePairing()?.address,
            check = check,
        )
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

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

    fun saveKey(key: String) = store(SecretStore.OPENAI_KEY, Secret(key.trim()), ProviderId.OPENAI)

    fun removeKey() = clear(SecretStore.OPENAI_KEY)

    fun pair(pairing: BridgePairing) = store(SecretStore.BRIDGE, Secret(pairing.toUri()), ProviderId.BRIDGE)

    fun removeBridge() = clear(SecretStore.BRIDGE)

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

    private fun store(name: String, secret: Secret, provider: ProviderId) = viewModelScope.launch {
        withContext(Dispatchers.IO) { graph.secrets.write(name, secret) }
        credentials.update { it + 1 }
        check(provider)
    }

    private fun clear(name: String) = viewModelScope.launch {
        checking?.cancel()
        check.value = CheckState.None
        withContext(Dispatchers.IO) { graph.secrets.write(name, null) }
        credentials.update { it + 1 }
    }
}

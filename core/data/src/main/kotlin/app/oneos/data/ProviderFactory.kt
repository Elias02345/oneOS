package app.oneos.data

import app.oneos.generation.BridgePairing
import app.oneos.generation.BridgeProvider
import app.oneos.generation.ImageProvider
import app.oneos.generation.OpenAiProvider
import app.oneos.generation.ProviderId
import app.oneos.generation.TestProvider

/** Baut den eingestellten Anbieter mit seinen Zugangsdaten. */
class ProviderFactory(private val settings: SettingsRepository, private val secrets: SecretStore) {
    suspend fun create(id: ProviderId): ImageProvider {
        val current = settings.current()
        return when (id) {
            ProviderId.OPENAI -> OpenAiProvider(secrets.read(SecretStore.OPENAI_KEY), current.openAiModel, current.openAiQuality)
            ProviderId.BRIDGE -> BridgeProvider(bridgePairing())
            ProviderId.TEST -> TestProvider(ImageFiles::decode)
        }
    }

    /** Wahr, wenn ein Anbieter gewählt und eingerichtet ist und der Nutzer dem Senden seiner Daten zugestimmt hat. */
    suspend fun isReady(): Boolean {
        val current = settings.current()
        val provider = current.provider ?: return false
        return isConfigured(provider) && (provider == ProviderId.TEST || provider in current.consented)
    }

    fun bridgePairing(): BridgePairing? = secrets.read(SecretStore.BRIDGE)?.let { BridgePairing.parse(it.reveal()) }

    fun isConfigured(id: ProviderId): Boolean = when (id) {
        ProviderId.OPENAI -> secrets.read(SecretStore.OPENAI_KEY) != null
        ProviderId.BRIDGE -> bridgePairing() != null
        ProviderId.TEST -> true
    }
}

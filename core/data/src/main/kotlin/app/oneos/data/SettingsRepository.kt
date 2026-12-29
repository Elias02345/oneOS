package app.oneos.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.oneos.generation.OpenAiModel
import app.oneos.generation.OpenAiQuality
import app.oneos.generation.ProviderId
import app.oneos.model.BuiltInStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class Appearance { SYSTEM, LIGHT, DARK }

enum class SceneryKind {
    /** Verlauf aus den Farben des Hintergrundbilds. */
    TONES,

    /** Das Hintergrundbild des Handys scheint durch. */
    WALLPAPER,

    /** Eigenes Bild. */
    PICTURE,
}

data class AppSettings(
    val onboarded: Boolean = false,
    /** Anbieter, deren Datenhinweis der Nutzer bestätigt hat. */
    val consented: Set<ProviderId> = emptySet(),
    val provider: ProviderId? = null,
    val openAiModel: OpenAiModel = OpenAiModel.FLARE,
    val openAiQuality: OpenAiQuality = OpenAiQuality.MEDIUM,
    /** Obergrenze je Batch in Millionstel US-Dollar. */
    val limitMicros: Long = 5_000_000,
    val activeStyle: String = BuiltInStyle.ORIGINAL.create().id,
    val appearance: Appearance = Appearance.SYSTEM,
    val scenery: SceneryKind = SceneryKind.TONES,
    /** Ändert sich mit jedem neuen eigenen Bild. */
    val sceneryStamp: Long = 0,
    val glassTint: Float = 0.45f,
    val reduceTransparency: Boolean = false,
    /** Material und Prompt des Sets wurden mit Proben freigegeben. */
    val approvedStyle: String? = null,
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsRepository(context: Context) {
    private val store = context.settingsStore

    val settings: Flow<AppSettings> = store.data.map(::read)

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(change: (AppSettings) -> AppSettings) {
        store.edit { preferences -> write(preferences, change(read(preferences))) }
    }

    private fun read(preferences: Preferences): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            onboarded = preferences[ONBOARDED] ?: defaults.onboarded,
            consented = preferences[CONSENTED].orEmpty().split(',').mapNotNull { enumOrNull<ProviderId>(it) }.toSet(),
            provider = enumOrNull<ProviderId>(preferences[PROVIDER]),
            openAiModel = enumOrNull<OpenAiModel>(preferences[MODEL]) ?: defaults.openAiModel,
            openAiQuality = enumOrNull<OpenAiQuality>(preferences[QUALITY]) ?: defaults.openAiQuality,
            limitMicros = preferences[LIMIT] ?: defaults.limitMicros,
            activeStyle = preferences[STYLE] ?: defaults.activeStyle,
            appearance = enumOrNull<Appearance>(preferences[APPEARANCE]) ?: defaults.appearance,
            scenery = enumOrNull<SceneryKind>(preferences[SCENERY]) ?: defaults.scenery,
            sceneryStamp = preferences[SCENERY_STAMP] ?: defaults.sceneryStamp,
            glassTint = preferences[GLASS_TINT] ?: defaults.glassTint,
            reduceTransparency = preferences[REDUCE_TRANSPARENCY] ?: defaults.reduceTransparency,
            approvedStyle = preferences[APPROVED],
        )
    }

    private fun write(preferences: MutablePreferences, settings: AppSettings) {
        preferences[ONBOARDED] = settings.onboarded
        preferences[CONSENTED] = settings.consented.joinToString(",") { it.name }
        settings.provider?.let { preferences[PROVIDER] = it.name } ?: preferences.remove(PROVIDER)
        preferences[MODEL] = settings.openAiModel.name
        preferences[QUALITY] = settings.openAiQuality.name
        preferences[LIMIT] = settings.limitMicros
        preferences[STYLE] = settings.activeStyle
        preferences[APPEARANCE] = settings.appearance.name
        preferences[SCENERY] = settings.scenery.name
        preferences[SCENERY_STAMP] = settings.sceneryStamp
        preferences[GLASS_TINT] = settings.glassTint
        preferences[REDUCE_TRANSPARENCY] = settings.reduceTransparency
        settings.approvedStyle?.let { preferences[APPROVED] = it } ?: preferences.remove(APPROVED)
    }

    private companion object {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val CONSENTED = stringPreferencesKey("consented")
        val PROVIDER = stringPreferencesKey("provider")
        val MODEL = stringPreferencesKey("openai_model")
        val QUALITY = stringPreferencesKey("openai_quality")
        val LIMIT = longPreferencesKey("limit_micros")
        val STYLE = stringPreferencesKey("active_style")
        val APPEARANCE = stringPreferencesKey("appearance")
        val SCENERY = stringPreferencesKey("scenery")
        val SCENERY_STAMP = longPreferencesKey("scenery_stamp")
        val GLASS_TINT = floatPreferencesKey("glass_tint")
        val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
        val APPROVED = stringPreferencesKey("approved_style")
    }
}

internal inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? = enumValues<T>().firstOrNull { it.name == name }

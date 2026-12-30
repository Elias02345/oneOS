package app.oneos.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.oneos.data.AppSettings
import app.oneos.data.Appearance
import app.oneos.design.Divider
import app.oneos.design.GlassIconButton
import app.oneos.design.GlassStage
import app.oneos.design.Glyphs
import app.oneos.design.ListRow
import app.oneos.design.PrimaryButton
import app.oneos.design.Section
import app.oneos.design.Segmented
import app.oneos.design.Slider
import app.oneos.design.Switch
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.generation.ProviderId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class SettingsActions(
    val openProvider: () -> Unit = {},
    val openLicenses: () -> Unit = {},
    val update: ((AppSettings) -> AppSettings) -> Unit = {},
)

/** Titel und Inhalt einer ruhigen Seite ohne Hintergrundbild. */
@Composable
internal fun Page(
    title: String,
    modifier: Modifier = Modifier,
    bottomSpace: Int = 28,
    onBack: (() -> Unit)? = null,
    footer: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassStage(
        modifier = modifier.fillMaxSize(),
        content = {
            Column(Modifier.fillMaxSize().background(Theme.colors.ground).imePadding()) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).statusBarsPadding()
                        .padding(horizontal = 18.dp)
                        .padding(top = if (onBack == null) 14.dp else 68.dp, bottom = bottomSpace.dp)
                        .then(if (footer == null) Modifier.navigationBarsPadding() else Modifier),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Text(title, style = Theme.type.display, modifier = Modifier.semantics { heading() })
                    content()
                }
                if (footer != null) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp), content = footer)
                }
            }
        },
        overlay = {
            if (onBack != null) {
                GlassIconButton(
                    Glyphs.Back,
                    stringResource(R.string.back),
                    onBack,
                    Modifier.statusBarsPadding().padding(start = 14.dp, top = 8.dp),
                )
            }
        },
    )
}

@Composable
fun SettingsScreen(settings: AppSettings, version: String, actions: SettingsActions, modifier: Modifier = Modifier) {
    Page(stringResource(R.string.settings), modifier, bottomSpace = 108) {
        Section(stringResource(R.string.settings_drawing)) {
            ListRow(
                stringResource(R.string.provider),
                detail = stringResource(
                    when (settings.provider) {
                        ProviderId.CODEX -> R.string.chatgpt
                        ProviderId.OPENAI -> R.string.openai
                        ProviderId.BRIDGE -> R.string.bridge
                        ProviderId.TEST -> R.string.test
                        null -> R.string.provider_none
                    },
                ),
                onClick = actions.openProvider,
            )
        }
        Section(stringResource(R.string.settings_look)) {
            Column(Modifier.padding(18.dp), Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.appearance), style = Theme.type.label)
                Segmented(
                    listOf(
                        Appearance.SYSTEM to stringResource(R.string.appearance_system),
                        Appearance.LIGHT to stringResource(R.string.appearance_light),
                        Appearance.DARK to stringResource(R.string.appearance_dark),
                    ),
                    settings.appearance,
                    { value -> actions.update { it.copy(appearance = value) } },
                )
            }
            Divider()
            if (!settings.reduceTransparency) {
                var tint by remember(settings.glassTint) { mutableFloatStateOf(settings.glassTint) }
                Slider(
                    stringResource(R.string.glass_tint),
                    tint,
                    { tint = it },
                    stringResource(R.string.percent, (tint * 100).roundToInt()),
                    Modifier.padding(horizontal = 18.dp).padding(top = 16.dp, bottom = 4.dp),
                    onDone = { actions.update { it.copy(glassTint = tint) } },
                )
                Divider()
            }
            ListRow(
                stringResource(R.string.reduce_transparency),
                detail = stringResource(R.string.reduce_transparency_text),
                trailing = {
                    Switch(
                        settings.reduceTransparency,
                        { value -> actions.update { it.copy(reduceTransparency = value) } },
                        stringResource(R.string.reduce_transparency),
                    )
                },
            )
        }
        Section(stringResource(R.string.settings_about), footer = stringResource(R.string.version, version)) {
            ListRow(stringResource(R.string.licenses), onClick = actions.openLicenses)
        }
    }
}

@Composable
fun ProviderScreen(state: ProviderState, actions: ProviderActions, onConsent: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Page(
        stringResource(R.string.provider),
        modifier,
        onBack = onBack,
        footer = if (state.consented || state.settings.provider == null) null else {
            { PrimaryButton(stringResource(R.string.data_accept), onConsent, Modifier.fillMaxWidth()) }
        },
    ) { ProviderSetup(state, actions) }
}

/** Lizenztexte der mitgelieferten Schrift und Bibliotheken. */
@Composable
fun LicensesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val assets = LocalContext.current.assets
    val texts by produceState(emptyList<Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) {
            assets.list("licenses").orEmpty().sorted().map { name ->
                val content = assets.open("licenses/$name").bufferedReader().use { it.readText() }
                content.lineSequence().first() to content.lineSequence().drop(1).joinToString("\n").trim()
            }
        }
    }
    Page(stringResource(R.string.licenses), modifier, onBack = onBack) {
        texts.forEach { (title, text) ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = Theme.type.headline, modifier = Modifier.semantics { heading() })
                Text(text, style = Theme.type.caption, color = Theme.colors.inkSoft)
            }
        }
    }
}

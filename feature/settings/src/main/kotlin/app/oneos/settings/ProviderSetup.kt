package app.oneos.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.oneos.data.SignInState
import app.oneos.design.ChoiceRow
import app.oneos.design.Divider
import app.oneos.design.Glyphs
import app.oneos.design.ListRow
import app.oneos.design.Notice
import app.oneos.design.NoticeTone
import app.oneos.design.PrimaryButton
import app.oneos.design.QuietButton
import app.oneos.design.SecondaryButton
import app.oneos.design.Section
import app.oneos.design.Segmented
import app.oneos.design.Text
import app.oneos.design.TextInput
import app.oneos.design.Theme
import app.oneos.generation.BridgePairing
import app.oneos.generation.GenerationProblem
import app.oneos.generation.OpenAiModel
import app.oneos.generation.OpenAiQuality
import app.oneos.generation.ProviderId

class ProviderActions(
    val select: (ProviderId) -> Unit = {},
    val saveKey: (String) -> Unit = {},
    val removeKey: () -> Unit = {},
    val selectModel: (OpenAiModel) -> Unit = {},
    val selectQuality: (OpenAiQuality) -> Unit = {},
    val scan: () -> Unit = {},
    val pair: (BridgePairing) -> Unit = {},
    val removeBridge: () -> Unit = {},
    val check: (ProviderId) -> Unit = {},
    val signIn: () -> Unit = {},
    val cancelSignIn: () -> Unit = {},
    /** Kopiert den Code und öffnet die Anmeldeseite im Browser. */
    val openSignIn: (SignInState.Waiting) -> Unit = {},
    val signOut: () -> Unit = {},
)

/** Auswahl und Einrichtung des Anbieters. Dient dem ersten Start und den Einstellungen. */
@Composable
fun ProviderSetup(state: ProviderState, actions: ProviderActions, modifier: Modifier = Modifier) {
    val selected = state.settings.provider
    if (selected == ProviderId.CODEX && state.chatGpt.isSigningIn) {
        // Jetzt zählt nur der Code, die Auswahl würde ihn aus dem Bild schieben.
        ChatGptSetup(state.chatGpt, state.check, actions, modifier)
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Section(title = null) {
            if (state.chatGpt.available) {
                ChoiceRow(
                    stringResource(R.string.chatgpt), selected == ProviderId.CODEX, { actions.select(ProviderId.CODEX) },
                    detail = stringResource(R.string.chatgpt_text), icon = Glyphs.Account,
                )
                Divider()
            }
            ChoiceRow(
                stringResource(R.string.openai), selected == ProviderId.OPENAI, { actions.select(ProviderId.OPENAI) },
                detail = stringResource(R.string.openai_text), icon = Glyphs.Key,
            )
            Divider()
            ChoiceRow(
                stringResource(R.string.bridge), selected == ProviderId.BRIDGE, { actions.select(ProviderId.BRIDGE) },
                detail = stringResource(R.string.bridge_text), icon = Glyphs.Server,
            )
            Divider()
            ChoiceRow(
                stringResource(R.string.test), selected == ProviderId.TEST, { actions.select(ProviderId.TEST) },
                detail = stringResource(R.string.test_text), icon = Glyphs.Phone,
            )
        }
        if (selected != null) DataNotice(selected)
        when (selected) {
            ProviderId.CODEX -> ChatGptSetup(state.chatGpt, state.check, actions)
            ProviderId.OPENAI -> OpenAiSetup(state, actions)
            ProviderId.BRIDGE -> BridgeSetup(state, actions)
            ProviderId.TEST, null -> Unit
        }
    }
}

/** Sagt klar, welche Daten das Gerät verlassen. */
@Composable
private fun DataNotice(provider: ProviderId) {
    val text = when (provider) {
        ProviderId.CODEX -> R.string.data_chatgpt
        ProviderId.OPENAI -> R.string.data_openai
        ProviderId.BRIDGE -> R.string.data_bridge
        ProviderId.TEST -> R.string.data_test
    }
    Notice(
        stringResource(if (provider == ProviderId.TEST) R.string.data_title_local else R.string.data_title),
        stringResource(text),
        icon = if (provider == ProviderId.TEST) Glyphs.Phone else Glyphs.Export,
    )
}

@Composable
private fun OpenAiSetup(state: ProviderState, actions: ProviderActions) {
    // Bewusst nicht über einen Neustart hinweg gespeichert, sonst läge der Schlüssel im Zustand der Activity.
    var key by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.hasOpenAiKey) {
            Section(title = null) {
                ListRow(
                    stringResource(R.string.key_stored),
                    detail = stringResource(R.string.key_stored_text),
                    icon = Glyphs.Key,
                    trailing = { QuietButton(stringResource(R.string.remove), actions.removeKey, color = Theme.colors.danger) },
                )
            }
        } else {
            TextInput(
                key,
                { key = it.trim() },
                stringResource(R.string.key_label),
                placeholder = stringResource(R.string.key_hint),
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                transformation = PasswordVisualTransformation(),
            )
            SecondaryButton(
                stringResource(R.string.key_save),
                {
                    actions.saveKey(key)
                    key = ""
                },
                Modifier.fillMaxWidth(),
                enabled = key.length >= 20,
            )
            Text(stringResource(R.string.key_help), style = Theme.type.caption, color = Theme.colors.inkSoft)
        }
        CheckResult(state.check, ProviderId.OPENAI, onRetry = { actions.check(ProviderId.OPENAI) })
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.model), style = Theme.type.label)
        Segmented(
            listOf(
                OpenAiModel.FLARE to stringResource(R.string.model_fast),
                OpenAiModel.SUNBURST to stringResource(R.string.model_fine),
            ),
            state.settings.openAiModel,
            actions.selectModel,
        )
        Text(state.settings.openAiModel.apiName, style = Theme.type.caption, color = Theme.colors.inkSoft)
        Text(stringResource(R.string.quality), style = Theme.type.label)
        Segmented(
            listOf(
                OpenAiQuality.LOW to stringResource(R.string.quality_low),
                OpenAiQuality.MEDIUM to stringResource(R.string.quality_medium),
                OpenAiQuality.HIGH to stringResource(R.string.quality_high),
            ),
            state.settings.openAiQuality,
            actions.selectQuality,
        )
        Text(stringResource(R.string.quality_text), style = Theme.type.caption, color = Theme.colors.inkSoft)
    }
}

@Composable
private fun BridgeSetup(state: ProviderState, actions: ProviderActions) {
    var manual by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.bridgeAddress != null) {
            Section(title = null) {
                ListRow(
                    stringResource(R.string.bridge_paired),
                    detail = state.bridgeAddress,
                    icon = Glyphs.Server,
                    trailing = { QuietButton(stringResource(R.string.remove), actions.removeBridge, color = Theme.colors.danger) },
                )
            }
            CheckResult(state.check, ProviderId.BRIDGE, onRetry = { actions.check(ProviderId.BRIDGE) })
            if (state.check == CheckState.None) {
                SecondaryButton(stringResource(R.string.check), { actions.check(ProviderId.BRIDGE) }, Modifier.fillMaxWidth())
            }
        } else {
            SecondaryButton(stringResource(R.string.bridge_scan), actions.scan, Modifier.fillMaxWidth(), icon = Glyphs.Scan)
            if (manual) {
                ManualPairing(actions.pair)
            } else {
                QuietButton(stringResource(R.string.bridge_manual), { manual = true })
            }
            Text(stringResource(R.string.bridge_help), style = Theme.type.caption, color = Theme.colors.inkSoft)
        }
    }
}

@Composable
private fun ManualPairing(onPair: (BridgePairing) -> Unit) {
    var address by rememberSaveable { mutableStateOf("https://") }
    var token by remember { mutableStateOf("") }
    var fingerprint by rememberSaveable { mutableStateOf("") }
    val pairing = BridgePairing.create(address, token, fingerprint)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextInput(
            address, { address = it }, stringResource(R.string.bridge_address),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        )
        TextInput(
            token, { token = it }, stringResource(R.string.bridge_token), placeholder = stringResource(R.string.bridge_token),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            transformation = PasswordVisualTransformation(),
        )
        TextInput(
            fingerprint, { fingerprint = it }, stringResource(R.string.bridge_fingerprint),
            placeholder = stringResource(R.string.bridge_fingerprint),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
        )
        PrimaryButton(stringResource(R.string.bridge_connect), { pairing?.let(onPair) }, Modifier.fillMaxWidth(), enabled = pairing != null)
    }
}

@Composable
internal fun CheckResult(check: CheckState, provider: ProviderId, onRetry: () -> Unit) {
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when (check) {
        CheckState.None -> Unit
        CheckState.Running -> Text(
            stringResource(R.string.check_running),
            style = Theme.type.label,
            color = Theme.colors.ember,
            modifier = live.padding(horizontal = 6.dp),
        )
        CheckState.Passed -> Notice(stringResource(R.string.check_passed), stringResource(R.string.check_passed_text), live, icon = Glyphs.Check)
        is CheckState.Failed -> {
            val (title, text) = check.problem.checkText(provider)
            Notice(
                stringResource(title),
                stringResource(text),
                live,
                tone = NoticeTone.PROBLEM,
                icon = if (check.problem == GenerationProblem.OFFLINE) Glyphs.Offline else Glyphs.Alert,
                action = stringResource(R.string.check_again),
                onAction = onRetry,
            )
        }
    }
}

private fun GenerationProblem.checkText(provider: ProviderId): Pair<Int, Int> = when (this) {
    GenerationProblem.OFFLINE -> R.string.check_offline to R.string.check_offline_text
    GenerationProblem.INVALID_KEY -> R.string.check_key to R.string.check_key_text
    GenerationProblem.QUOTA_EXHAUSTED ->
        if (provider == ProviderId.OPENAI) R.string.check_quota to R.string.check_quota_text else R.string.check_plan to R.string.check_plan_text
    GenerationProblem.SIGN_IN_REQUIRED -> R.string.check_sign_in to R.string.check_sign_in_text
    GenerationProblem.MODEL_UNAVAILABLE -> R.string.check_model to R.string.check_model_text
    GenerationProblem.BRIDGE_UNREACHABLE, GenerationProblem.TIMEOUT -> R.string.check_bridge to R.string.check_bridge_text
    GenerationProblem.BRIDGE_LOGIN_REQUIRED -> R.string.check_login to R.string.check_login_text
    GenerationProblem.BRIDGE_UNTRUSTED -> R.string.check_trust to R.string.check_trust_text
    else -> R.string.check_failed to R.string.check_failed_text
}

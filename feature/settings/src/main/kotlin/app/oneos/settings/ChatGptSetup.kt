package app.oneos.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.oneos.data.SignInState
import app.oneos.design.Glyphs
import app.oneos.design.ListRow
import app.oneos.design.Notice
import app.oneos.design.NoticeTone
import app.oneos.design.PrimaryButton
import app.oneos.design.QuietButton
import app.oneos.design.SecondaryButton
import app.oneos.design.Section
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.generation.GenerationProblem
import app.oneos.generation.ProviderId
import app.oneos.generation.codex.CodexProvider
import java.util.Locale

data class ChatGptState(
    /** Codex liegt für den Prozessor dieses Handys bei. */
    val available: Boolean = true,
    val signedIn: Boolean = false,
    val email: String? = null,
    val plan: String? = null,
    val signIn: SignInState = SignInState.Idle,
) {
    val isSigningIn: Boolean get() = !signedIn && (signIn is SignInState.Preparing || signIn is SignInState.Waiting)
}

@Composable
internal fun ChatGptSetup(state: ChatGptState, check: CheckState, actions: ProviderActions, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val signIn = state.signIn
        when {
            state.signedIn -> {
                Section(title = null) {
                    ListRow(
                        state.email ?: stringResource(R.string.chatgpt),
                        detail = planName(state.plan),
                        icon = Glyphs.Account,
                        trailing = { QuietButton(stringResource(R.string.chatgpt_sign_out), actions.signOut, color = Theme.colors.danger) },
                    )
                }
                CheckResult(check, ProviderId.CODEX, onRetry = { actions.check(ProviderId.CODEX) })
            }
            signIn is SignInState.Preparing -> {
                Notice(
                    stringResource(R.string.chatgpt_preparing),
                    stringResource(R.string.chatgpt_preparing_text),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    tone = NoticeTone.WORKING,
                    icon = Glyphs.Account,
                )
                SecondaryButton(stringResource(R.string.cancel), actions.cancelSignIn, Modifier.fillMaxWidth())
            }
            signIn is SignInState.Waiting -> WaitingForBrowser(signIn, actions)
            else -> {
                if (signIn is SignInState.Failed) SignInProblem(signIn.problem)
                SecondaryButton(stringResource(R.string.chatgpt_sign_in), actions.signIn, Modifier.fillMaxWidth(), icon = Glyphs.Account)
                Text(stringResource(R.string.chatgpt_help), style = Theme.type.caption, color = Theme.colors.inkSoft)
            }
        }
        if (!state.isSigningIn) Text(stringResource(R.string.chatgpt_model, CodexProvider.MODEL), style = Theme.type.caption, color = Theme.colors.inkSoft)
    }
}

@Composable
private fun WaitingForBrowser(state: SignInState.Waiting, actions: ProviderActions) {
    Section(title = null) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.chatgpt_code), style = Theme.type.label, color = Theme.colors.inkSoft)
            SelectionContainer {
                Text(state.code, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Theme.type.display, maxLines = 1)
            }
            PrimaryButton(
                stringResource(R.string.chatgpt_open),
                { actions.openSignIn(state) },
                Modifier.fillMaxWidth().padding(top = 6.dp),
                icon = Glyphs.Copy,
            )
            Text(
                stringResource(R.string.chatgpt_other_device, state.url.removePrefix("https://")),
                style = Theme.type.caption,
                color = Theme.colors.inkSoft,
                align = TextAlign.Center,
            )
        }
    }
    Text(stringResource(R.string.chatgpt_code_help), style = Theme.type.caption, color = Theme.colors.inkSoft)
    SecondaryButton(stringResource(R.string.cancel), actions.cancelSignIn, Modifier.fillMaxWidth())
}

@Composable
private fun SignInProblem(problem: GenerationProblem) {
    val offline = problem == GenerationProblem.OFFLINE
    val (title, text) = when (problem) {
        GenerationProblem.OFFLINE -> R.string.check_offline to R.string.check_offline_text
        GenerationProblem.SIGN_IN_REQUIRED -> R.string.chatgpt_failed to R.string.chatgpt_failed_text
        else -> R.string.chatgpt_no_answer to R.string.chatgpt_no_answer_text
    }
    Notice(
        stringResource(title),
        stringResource(text),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        tone = NoticeTone.PROBLEM,
        icon = if (offline) Glyphs.Offline else Glyphs.Alert,
    )
}

/** Der Code landet in der Zwischenablage, damit er im Browser nur noch eingefügt werden muss. */
fun SignInState.Waiting.openInBrowser(context: Context) {
    val clip = ClipData.newPlainText(context.getString(R.string.chatgpt_code), code)
    // Der Code gehört nicht in die Vorschau der Zwischenablage.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        // Ohne Browser bleibt die Adresse in der Ansicht, sie lässt sich auf einem anderen Gerät öffnen.
    }
}

/** OpenAI nennt Tarife in Kleinbuchstaben, bekannte heißen für den Nutzer etwa „ChatGPT Plus“. */
@Composable
private fun planName(plan: String?): String {
    val known = plan?.takeIf { it in setOf("free", "go", "plus", "pro", "team", "business", "enterprise", "edu") } ?: return stringResource(R.string.chatgpt)
    return stringResource(R.string.chatgpt_plan, known.replaceFirstChar { it.titlecase(Locale.ROOT) })
}

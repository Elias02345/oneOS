package app.oneos.icons

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.oneos.generation.GenerationProblem
import app.oneos.model.BuiltInStyle
import app.oneos.model.Finish
import app.oneos.model.IconStyle
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

@get:StringRes
private val BuiltInStyle.nameRes: Int
    get() = when (this) {
        BuiltInStyle.ORIGINAL -> R.string.style_original
        BuiltInStyle.NIGHT -> R.string.style_night
        BuiltInStyle.CLEAR -> R.string.style_clear
        BuiltInStyle.TONAL -> R.string.style_tonal
        BuiltInStyle.SOFT -> R.string.style_soft
        BuiltInStyle.SMOKE -> R.string.style_smoke
        BuiltInStyle.PURE -> R.string.style_pure
        BuiltInStyle.TINTED -> R.string.style_tinted
        BuiltInStyle.STACKED -> R.string.style_stacked
    }

@get:StringRes
private val BuiltInStyle.descriptionRes: Int
    get() = when (this) {
        BuiltInStyle.ORIGINAL -> R.string.style_original_description
        BuiltInStyle.NIGHT -> R.string.style_night_description
        BuiltInStyle.CLEAR -> R.string.style_clear_description
        BuiltInStyle.TONAL -> R.string.style_tonal_description
        BuiltInStyle.SOFT -> R.string.style_soft_description
        BuiltInStyle.SMOKE -> R.string.style_smoke_description
        BuiltInStyle.PURE -> R.string.style_pure_description
        BuiltInStyle.TINTED -> R.string.style_tinted_description
        BuiltInStyle.STACKED -> R.string.style_stacked_description
    }

@get:StringRes
val Finish.nameRes: Int
    get() = when (this) {
        Finish.ORIGINAL -> R.string.finish_original
        Finish.NIGHT -> R.string.finish_night
        Finish.CLEAR -> R.string.finish_clear
        Finish.TONAL -> R.string.finish_tonal
        Finish.SOFT -> R.string.finish_soft
        Finish.TINTED -> R.string.finish_tinted
    }

val IconStyle.displayName: String
    @Composable get() = name ?: builtIn?.let { stringResource(it.nameRes) } ?: stringResource(R.string.style_unnamed)

val IconStyle.description: String
    @Composable get() = builtIn?.let { stringResource(it.descriptionRes) } ?: stringResource(finish.nameRes)

/** Titel, Erklärung und nächster Schritt zu einem Problem. */
class ProblemText(@param:StringRes val title: Int, @param:StringRes val text: Int, val step: ProblemStep)

enum class ProblemStep { NONE, OPEN_PROVIDER, RAISE_LIMIT, RESUME }

val GenerationProblem.text: ProblemText
    get() = when (this) {
        GenerationProblem.OFFLINE -> ProblemText(R.string.problem_offline, R.string.problem_offline_text, ProblemStep.NONE)
        GenerationProblem.NOT_CONFIGURED ->
            ProblemText(R.string.problem_setup, R.string.problem_setup_text, ProblemStep.OPEN_PROVIDER)
        GenerationProblem.INVALID_KEY -> ProblemText(R.string.problem_key, R.string.problem_key_text, ProblemStep.OPEN_PROVIDER)
        GenerationProblem.QUOTA_EXHAUSTED -> ProblemText(R.string.problem_quota, R.string.problem_quota_text, ProblemStep.RESUME)
        GenerationProblem.MODEL_UNAVAILABLE ->
            ProblemText(R.string.problem_model, R.string.problem_model_text, ProblemStep.OPEN_PROVIDER)
        GenerationProblem.SIGN_IN_REQUIRED ->
            ProblemText(R.string.problem_sign_in, R.string.problem_sign_in_text, ProblemStep.OPEN_PROVIDER)
        GenerationProblem.BRIDGE_UNREACHABLE ->
            ProblemText(R.string.problem_bridge, R.string.problem_bridge_text, ProblemStep.RESUME)
        GenerationProblem.BRIDGE_LOGIN_REQUIRED ->
            ProblemText(R.string.problem_bridge_login, R.string.problem_bridge_login_text, ProblemStep.RESUME)
        GenerationProblem.BRIDGE_UNTRUSTED ->
            ProblemText(R.string.problem_bridge_trust, R.string.problem_bridge_trust_text, ProblemStep.OPEN_PROVIDER)
        GenerationProblem.COST_LIMIT -> ProblemText(R.string.problem_limit, R.string.problem_limit_text, ProblemStep.RAISE_LIMIT)
        GenerationProblem.RATE_LIMITED -> ProblemText(R.string.problem_rate, R.string.problem_rate_text, ProblemStep.RESUME)
        GenerationProblem.SERVER_ERROR, GenerationProblem.TIMEOUT ->
            ProblemText(R.string.problem_server, R.string.problem_server_text, ProblemStep.RESUME)
        GenerationProblem.REJECTED -> ProblemText(R.string.problem_rejected, R.string.problem_rejected_text, ProblemStep.NONE)
        GenerationProblem.EMPTY_IMAGE,
        GenerationProblem.NO_TRANSPARENCY,
        GenerationProblem.CLIPPED_SYMBOL,
        GenerationProblem.UNREADABLE_IMAGE,
        -> ProblemText(R.string.problem_image, R.string.problem_image_text, ProblemStep.NONE)
    }

/** Beträge kommen in Millionstel US-Dollar. */
fun formatCost(micros: Long, locale: Locale = Locale.getDefault()): String {
    val format = NumberFormat.getCurrencyInstance(locale)
    format.currency = Currency.getInstance("USD")
    // Kleine Beträge brauchen eine Stelle mehr, sonst steht dort 0,00.
    format.maximumFractionDigits = if (micros in 1..99_999) 3 else 2
    return format.format(micros / 1_000_000.0)
}

/** Dauer in Sekunden, ab einer Minute in ganzen Minuten. */
@Composable
fun formatDuration(seconds: Int): String =
    if (seconds < 60) stringResource(R.string.duration_seconds, seconds) else stringResource(R.string.duration_minutes, (seconds + 30) / 60)

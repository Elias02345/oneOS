package app.oneos.icons.set

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.oneos.data.AppSettings
import app.oneos.data.BatchProgress
import app.oneos.data.BatchState
import app.oneos.data.IconEntity
import app.oneos.data.JobState
import app.oneos.data.SceneryKind
import app.oneos.design.ChoiceRow
import app.oneos.design.Divider
import app.oneos.design.Glyphs
import app.oneos.design.Notice
import app.oneos.design.NoticeTone
import app.oneos.design.PrimaryButton
import app.oneos.design.SecondaryButton
import app.oneos.design.Sheet
import app.oneos.design.Stepper
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.design.rememberElapsed
import app.oneos.generation.GenerationProblem
import app.oneos.generation.ProviderId
import app.oneos.generation.codex.CodexProvider
import app.oneos.icons.IconImage
import app.oneos.icons.LivingIcon
import app.oneos.icons.ProblemStep
import app.oneos.icons.R
import app.oneos.icons.formatCost
import app.oneos.icons.formatDuration
import app.oneos.icons.rememberOriginal
import app.oneos.icons.text
import kotlin.math.ceil

private const val DOLLAR = 1_000_000L

/** Schrittweite, die zur Höhe des Limits passt. */
private fun step(limit: Long, up: Boolean): Long = when {
    limit < 2 * DOLLAR || (!up && limit == 2 * DOLLAR) -> DOLLAR / 2
    limit < 20 * DOLLAR || (!up && limit == 20 * DOLLAR) -> DOLLAR
    else -> 5 * DOLLAR
}

@Composable
private fun LimitStepper(limit: Long, onChange: (Long) -> Unit) = Stepper(
    text = formatCost(limit),
    onDecrease = if (limit > DOLLAR / 2) { { onChange(limit - step(limit, up = false)) } } else null,
    onIncrease = if (limit < 500 * DOLLAR) { { onChange(limit + step(limit, up = true)) } } else null,
    decreaseLabel = stringResource(R.string.limit_decrease),
    increaseLabel = stringResource(R.string.limit_increase),
)

/** Kosten und Limit vor dem Start. */
@Composable
fun BoxScope.BatchStartSheet(plan: BatchPlan?, settings: AppSettings, onStart: (BatchPlan) -> Unit, onDismiss: () -> Unit) {
    // Der Inhalt bleibt während der Schließbewegung stehen.
    var shown by remember { mutableStateOf(plan) }
    if (plan != null) shown = plan
    val current = shown ?: return
    val count = current.iconIds.size
    var limit by remember(current) { mutableLongStateOf(current.limitMicros) }
    Sheet(plan != null, onDismiss, pluralStringResource(R.plurals.start_title, count, count)) {
        Text(providerLine(settings), style = Theme.type.label, color = Theme.colors.inkSoft)
        Spacer(Modifier.height(20.dp))
        val perIcon = current.perIconMicros
        if (perIcon == null || settings.provider == ProviderId.TEST) {
            Text(stringResource(if (perIcon == null) R.string.cost_subscription else R.string.cost_test))
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.cost_estimate), style = Theme.type.label)
                    Text(stringResource(R.string.cost_per_icon, formatCost(perIcon)), style = Theme.type.caption, color = Theme.colors.inkSoft)
                }
                Text(formatCost(perIcon * count), style = Theme.type.title)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.cost_limit), style = Theme.type.label)
                    val affordable = (limit / perIcon).toInt()
                    Text(
                        if (affordable >= count) {
                            stringResource(R.string.cost_limit_enough)
                        } else {
                            pluralStringResource(R.plurals.cost_limit_short, affordable, affordable)
                        },
                        style = Theme.type.caption,
                        color = Theme.colors.inkSoft,
                    )
                }
                LimitStepper(limit) { limit = it }
            }
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(
            stringResource(R.string.start_confirm),
            onClick = { onStart(current.copy(limitMicros = limit)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun providerLine(settings: AppSettings): String = when (settings.provider) {
    ProviderId.CODEX -> stringResource(R.string.provider_chatgpt_line, CodexProvider.MODEL)
    ProviderId.OPENAI -> stringResource(R.string.provider_openai_line, settings.openAiModel.apiName)
    ProviderId.BRIDGE -> stringResource(R.string.provider_bridge)
    ProviderId.TEST -> stringResource(R.string.provider_test)
    null -> stringResource(R.string.provider_none)
}

class ProgressActions(
    val dismiss: () -> Unit = {},
    val pause: () -> Unit = {},
    val resume: (Long?) -> Unit = {},
    val cancel: () -> Unit = {},
    val openIcon: (IconEntity) -> Unit = {},
    val openProvider: () -> Unit = {},
)

/** Stand eines laufenden Batches, seine Probleme und was sich dagegen tun lässt. */
@Composable
fun BoxScope.BatchProgressSheet(visible: Boolean, progress: BatchProgress?, icons: List<IconEntity>, actions: ProgressActions) {
    if (progress == null) return
    val batch = progress.batch
    val finished = progress.done + progress.failed
    Sheet(visible, actions.dismiss, stringResource(R.string.batch_running, finished, progress.jobs.size)) {
        if (progress.spentMicros > 0) {
            val limit = batch.limitMicros
            Text(
                if (limit != null) {
                    stringResource(R.string.batch_spent_of, formatCost(progress.spentMicros), formatCost(limit))
                } else {
                    stringResource(R.string.batch_spent, formatCost(progress.spentMicros))
                },
                style = Theme.type.label,
                color = Theme.colors.inkSoft,
            )
        }
        Spacer(Modifier.height(16.dp))
        val problem = progress.problem
        if (problem != null) {
            val text = problem.text
            Notice(
                stringResource(text.title),
                stringResource(if (problem == GenerationProblem.OFFLINE) R.string.batch_offline_text else text.text),
                tone = NoticeTone.PROBLEM,
                icon = if (problem == GenerationProblem.OFFLINE) Glyphs.Offline else Glyphs.Alert,
                action = if (text.step == ProblemStep.OPEN_PROVIDER) stringResource(R.string.open_provider) else null,
                onAction = actions.openProvider,
            )
            Spacer(Modifier.height(16.dp))
        }
        if (progress.running.isNotEmpty()) {
            Text(stringResource(R.string.batch_in_work), style = Theme.type.headline)
            progress.running.forEach { job ->
                val icon = icons.firstOrNull { it.id == job.iconId } ?: return@forEach
                val seconds = rememberElapsed(job.startedAt)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    LivingIcon(rememberOriginal(icon), null, null, working = true, Modifier.size(46.dp), seed = job.position)
                    Text(icon.label, Modifier.weight(1f), Theme.type.label, maxLines = 1)
                    if (seconds != null) {
                        Text(stringResource(R.string.working_since, formatDuration(seconds)), style = Theme.type.caption, color = Theme.colors.inkSoft)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        val failed = progress.jobs.filter { it.state == JobState.FAILED }
        if (failed.isNotEmpty()) {
            Text(pluralStringResource(R.plurals.footer_failed, failed.size, failed.size), style = Theme.type.headline)
            failed.take(6).forEach { job ->
                val icon = icons.firstOrNull { it.id == job.iconId } ?: return@forEach
                val reason = GenerationProblem.entries.firstOrNull { it.name == job.problem }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    IconImage(rememberOriginal(icon), Modifier.size(38.dp))
                    Column {
                        Text(icon.label, style = Theme.type.label, maxLines = 1)
                        if (reason != null) Text(stringResource(reason.text.title), style = Theme.type.caption, color = Theme.colors.inkSoft)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Controls(progress, actions)
    }
}

@Composable
private fun Controls(progress: BatchProgress, actions: ProgressActions) {
    val batch = progress.batch
    when {
        progress.problem == GenerationProblem.COST_LIMIT -> {
            val remaining = progress.jobs.size - progress.done - progress.failed
            val average = if (progress.done > 0) progress.spentMicros / progress.done else 0
            // Vorschlag: genug für den Rest, auf ganze Dollar gerundet.
            val needed = ceil((progress.spentMicros + average * remaining * 1.1) / DOLLAR).toLong() * DOLLAR
            var limit by remember(batch.id, batch.limitMicros) { mutableLongStateOf(maxOf(needed, (batch.limitMicros ?: 0) + DOLLAR)) }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(stringResource(R.string.limit_new), style = Theme.type.label)
                LimitStepper(limit) { limit = it }
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(stringResource(R.string.limit_raise), { actions.resume(limit) }, Modifier.fillMaxWidth())
        }
        batch.state == BatchState.RUNNING ->
            PrimaryButton(stringResource(R.string.batch_pause), actions.pause, Modifier.fillMaxWidth(), icon = Glyphs.Pause)
        else -> PrimaryButton(stringResource(R.string.batch_resume), { actions.resume(null) }, Modifier.fillMaxWidth(), icon = Glyphs.Play)
    }
    Spacer(Modifier.height(10.dp))
    SecondaryButton(stringResource(R.string.batch_cancel), actions.cancel, Modifier.fillMaxWidth(), danger = true)
    Text(
        stringResource(R.string.batch_cancel_text),
        style = Theme.type.caption,
        color = Theme.colors.inkSoft,
        modifier = Modifier.padding(top = 10.dp),
    )
}

/** Auswahl des Hintergrunds, auf dem die Icons liegen. */
@Composable
fun BoxScope.ScenerySheet(visible: Boolean, selected: SceneryKind, onSelect: (SceneryKind) -> Unit, onPick: () -> Unit, onDismiss: () -> Unit) {
    Sheet(visible, onDismiss, stringResource(R.string.scenery_title)) {
        Text(stringResource(R.string.scenery_text), style = Theme.type.caption, color = Theme.colors.inkSoft)
        Spacer(Modifier.height(8.dp))
        ChoiceRow(
            stringResource(R.string.scenery_tones), selected == SceneryKind.TONES, { onSelect(SceneryKind.TONES) }, Modifier,
            stringResource(R.string.scenery_tones_text), Glyphs.Styles,
        )
        Divider()
        ChoiceRow(
            stringResource(R.string.scenery_wallpaper), selected == SceneryKind.WALLPAPER, { onSelect(SceneryKind.WALLPAPER) }, Modifier,
            stringResource(R.string.scenery_wallpaper_text), Glyphs.Phone,
        )
        Divider()
        ChoiceRow(
            stringResource(R.string.scenery_picture), selected == SceneryKind.PICTURE, onPick, Modifier,
            stringResource(R.string.scenery_picture_text), Glyphs.Image,
        )
    }
}

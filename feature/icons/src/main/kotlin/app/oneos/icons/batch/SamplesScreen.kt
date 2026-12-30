package app.oneos.icons.batch

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.oneos.data.BatchState
import app.oneos.data.IconEntity
import app.oneos.data.JobEntity
import app.oneos.data.JobState
import app.oneos.design.GlassIconButton
import app.oneos.design.GlassStage
import app.oneos.design.GlassWeight
import app.oneos.design.Glyph
import app.oneos.design.Glyphs
import app.oneos.design.Motion
import app.oneos.design.PrimaryButton
import app.oneos.design.QuietButton
import app.oneos.design.SceneryBackground
import app.oneos.design.SecondaryButton
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.design.WorkingDrop
import app.oneos.design.glass
import app.oneos.design.motionSpec
import app.oneos.design.reducedMotion
import app.oneos.design.rememberElapsed
import app.oneos.design.rememberHaptics
import app.oneos.generation.GenerationProblem
import app.oneos.generation.ProviderId
import app.oneos.icons.IconImage
import app.oneos.icons.LivingIcon
import app.oneos.icons.ProblemStep
import app.oneos.icons.R
import app.oneos.icons.displayName
import app.oneos.icons.formatCost
import app.oneos.icons.formatDuration
import app.oneos.icons.ink
import app.oneos.icons.needsTextShadow
import app.oneos.icons.rememberOriginal
import app.oneos.icons.rememberStyled
import app.oneos.icons.text

class SamplesActions(
    val back: () -> Unit = {},
    val shuffle: () -> Unit = {},
    val draw: () -> Unit = {},
    val approve: () -> Unit = {},
    val discard: () -> Unit = {},
    val editStyle: () -> Unit = {},
    val resume: () -> Unit = {},
    val retry: () -> Unit = {},
    val openProvider: () -> Unit = {},
)

/** Drei Proben: auswählen, zeichnen lassen, freigeben oder verwerfen. */
@Composable
fun SamplesScreen(state: SamplesState, actions: SamplesActions, modifier: Modifier = Modifier) {
    val scenery = state.backdrop.scenery
    val ink = scenery.ink

    @Composable
    fun TextStyle.onScenery() =
        if (scenery.needsTextShadow) copy(shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 2f), 10f)) else this

    GlassStage(
        modifier = modifier.fillMaxSize(),
        content = {
            SceneryBackground(scenery)
            Column(
                Modifier.fillMaxSize().statusBarsPadding().padding(top = 68.dp).verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp).padding(bottom = 280.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(title(state)),
                    style = Theme.type.display.onScenery(),
                    color = ink,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.samples_text, state.style.displayName),
                    style = Theme.type.body.onScenery(),
                    color = ink.copy(alpha = 0.88f),
                )
                Spacer(Modifier.height(18.dp))
                state.icons.forEach { icon ->
                    val job = state.batch?.jobs?.firstOrNull { it.iconId == icon.id }
                    SampleRow(icon, job, state, Theme.type.headline.onScenery(), Theme.type.caption.onScenery())
                    Spacer(Modifier.height(16.dp))
                }
            }
        },
        overlay = {
            GlassIconButton(
                Glyphs.Back,
                stringResource(R.string.back),
                actions.back,
                Modifier.statusBarsPadding().padding(start = 14.dp, top = 8.dp),
            )
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(10.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(32.dp), GlassWeight.SHEET)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { Panel(state, actions) }
        },
    )
}

private fun title(state: SamplesState): Int = when {
    state.batch == null -> R.string.samples_title
    state.batch.batch.state == BatchState.STOPPED -> R.string.batch_stopped
    state.batch.isOpen -> R.string.samples_running
    state.batch.done == 0 -> R.string.samples_failed
    else -> R.string.samples_ready
}

@Composable
private fun SampleRow(icon: IconEntity, job: JobEntity?, state: SamplesState, titleStyle: TextStyle, nameStyle: TextStyle) {
    val haptics = rememberHaptics()
    val original = rememberOriginal(icon)
    val versionId = job?.versionId
    val restyled = versionId?.let { rememberStyled(icon, state.style, state.backdrop.wallpaperColor, 360, it) }
    val problem = job?.problem?.let { name -> GenerationProblem.entries.firstOrNull { it.name == name } }
    val ink = state.backdrop.scenery.ink
    val waiting by animateFloatAsState(if (job?.state == JobState.PENDING) 0.34f else 1f, motionSpec(Motion.gentle()), label = "waiting")
    if (job == null) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            IconImage(original, Modifier.size(92.dp))
            Text(icon.label, Modifier.weight(1f), titleStyle, ink, maxLines = 2)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        // Links das Original mit Namen wie auf dem Homescreen, rechts die neue Fassung.
        Column(Modifier.width(112.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            IconImage(original, Modifier.size(72.dp))
            Text(icon.label, style = nameStyle, color = ink, align = TextAlign.Center, maxLines = 1)
        }
        Glyph(Glyphs.Forward, color = ink.copy(alpha = 0.7f), size = 22.dp)
        Column(Modifier.width(140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(112.dp), Alignment.Center) {
                if (job.state == JobState.FAILED && restyled == null) {
                    Glyph(Glyphs.Alert, color = Theme.colors.danger, size = 34.dp)
                } else {
                    // Das Original schmilzt und erstarrt an derselben Stelle zur neuen Fassung.
                    val working = job.state == JobState.RUNNING
                    val description = stringResource(if (restyled != null) R.string.icon_drawn else if (working) R.string.icon_working else R.string.samples_waiting)
                    LivingIcon(
                        original = original,
                        restyled = restyled,
                        revision = versionId,
                        working = working,
                        seed = job.position,
                        onArrive = haptics::land,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = waiting }
                            .semantics { contentDescription = description },
                    )
                }
            }
            if (problem != null) {
                Text(stringResource(problem.text.title), style = nameStyle, color = ink.copy(alpha = 0.86f), align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Panel(state: SamplesState, actions: SamplesActions) {
    val batch = state.batch
    val colors = Theme.colors
    when {
        batch == null -> {
            Text(costLine(state), style = Theme.type.caption, color = colors.inkSoft, align = TextAlign.Center)
            PrimaryButton(stringResource(R.string.samples_draw), actions.draw, Modifier.fillMaxWidth(), enabled = state.icons.isNotEmpty())
            Row {
                QuietButton(stringResource(R.string.samples_shuffle), actions.shuffle)
                QuietButton(stringResource(R.string.samples_edit_style), actions.editStyle)
            }
        }
        batch.batch.state == BatchState.STOPPED -> {
            val problem = (batch.problem ?: GenerationProblem.SERVER_ERROR).text
            Text(stringResource(problem.title), style = Theme.type.headline, align = TextAlign.Center)
            Text(stringResource(problem.text), style = Theme.type.caption, color = colors.inkSoft, align = TextAlign.Center)
            if (problem.step == ProblemStep.OPEN_PROVIDER) {
                PrimaryButton(stringResource(R.string.open_provider), actions.openProvider, Modifier.fillMaxWidth())
                QuietButton(stringResource(R.string.try_again), actions.resume)
            } else {
                PrimaryButton(stringResource(R.string.try_again), actions.resume, Modifier.fillMaxWidth())
            }
        }
        batch.isOpen -> {
            val seconds = rememberElapsed(batch.running.mapNotNull { it.startedAt }.minOrNull())
            if (batch.running.isNotEmpty()) WorkingDrop(size = 26.dp)
            Text(
                when {
                    batch.problem == GenerationProblem.OFFLINE -> stringResource(R.string.batch_offline_text)
                    seconds != null -> stringResource(R.string.samples_running_since, formatDuration(seconds))
                    else -> stringResource(R.string.samples_running_text)
                },
                style = Theme.type.caption,
                color = colors.inkSoft,
                align = TextAlign.Center,
            )
            SecondaryButton(stringResource(R.string.batch_cancel), actions.discard, Modifier.fillMaxWidth())
        }
        batch.done == 0 -> {
            Text(stringResource(R.string.samples_failed_text), style = Theme.type.caption, color = colors.inkSoft, align = TextAlign.Center)
            PrimaryButton(stringResource(R.string.try_again), actions.retry, Modifier.fillMaxWidth())
            QuietButton(stringResource(R.string.samples_discard), actions.discard, color = colors.inkSoft)
        }
        else -> {
            PrimaryButton(stringResource(R.string.samples_approve), actions.approve, Modifier.fillMaxWidth(), icon = Glyphs.Check)
            Row {
                QuietButton(stringResource(R.string.samples_discard), actions.discard)
                QuietButton(stringResource(R.string.samples_edit_style), actions.editStyle)
            }
        }
    }
}

@Composable
private fun costLine(state: SamplesState): String = when {
    state.provider == ProviderId.TEST -> stringResource(R.string.cost_test)
    state.perIconMicros == null -> stringResource(R.string.cost_subscription)
    else -> stringResource(R.string.cost_samples, formatCost(state.perIconMicros * state.icons.size))
}

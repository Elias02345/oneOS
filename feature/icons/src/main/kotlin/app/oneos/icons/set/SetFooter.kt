package app.oneos.icons.set

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.oneos.data.BatchKind
import app.oneos.data.BatchProgress
import app.oneos.data.BatchState
import app.oneos.data.IconEntity
import app.oneos.design.CapsuleShape
import app.oneos.design.GlassButton
import app.oneos.design.GlassWeight
import app.oneos.design.Glyph
import app.oneos.design.Glyphs
import app.oneos.design.LiquidSwap
import app.oneos.design.Motion
import app.oneos.design.PrimaryButton
import app.oneos.design.RollingText
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.design.Vessel
import app.oneos.design.glass
import app.oneos.design.liquidTouch
import app.oneos.design.motionSpec
import app.oneos.design.rememberLiquid
import app.oneos.generation.GenerationProblem
import app.oneos.icons.R
import app.oneos.icons.formatCost
import app.oneos.icons.formatDuration
import app.oneos.icons.text

/** Zeigt den nächsten sinnvollen Schritt: laufender Batch, offene Meldung, Zeichnen oder Pack bauen. */
@Composable
internal fun SetFooter(state: SetState, actions: SetActions) = LiquidSwap(state, key = ::footerKind) { FooterContent(it, actions) }

/** Nur ein anderer Schritt tauscht das Glas aus. Fortschritt ändert den Inhalt an Ort und Stelle. */
private fun footerKind(state: SetState): Any? = when (val batch = state.batch?.takeIf { it.isOpen || !it.batch.acknowledged }) {
    null -> listOf(state.icons.isNullOrEmpty(), state.drawn == 0, state.open.isEmpty())
    else -> listOf(batch.batch.id, batch.batch.kind, batch.batch.state == BatchState.FINISHED, state.drawn == 0, state.open.isEmpty())
}

@Composable
private fun FooterContent(state: SetState, actions: SetActions) {
    val batch = state.batch
    when {
        batch != null && batch.batch.kind == BatchKind.SAMPLE && !batch.batch.acknowledged && batch.batch.state != BatchState.CANCELLED ->
            FooterMessage(
                title = stringResource(if (batch.isOpen) R.string.footer_samples_running else R.string.footer_samples_ready),
                text = stringResource(R.string.footer_samples_text),
                icon = Glyphs.Eye,
                onClick = actions.openSamples,
            )
        batch != null && batch.isOpen && batch.batch.kind == BatchKind.SET -> BatchBar(batch, state.icons.orEmpty(), actions)
        batch != null && batch.batch.kind == BatchKind.SET && batch.failed > 0 && !batch.batch.acknowledged &&
            batch.batch.state == BatchState.FINISHED ->
            FooterMessage(
                title = pluralStringResource(R.plurals.footer_failed, batch.failed, batch.failed),
                text = stringResource(R.string.footer_failed_text),
                icon = Glyphs.Redraw,
                onClick = { actions.retryFailed(batch.batch.id) },
                onClose = { actions.dismissBatch(batch.batch.id) },
            )
        else -> NextStep(state, actions)
    }
}

@Composable
private fun NextStep(state: SetState, actions: SetActions) {
    val open = state.open
    when {
        state.icons.isNullOrEmpty() -> Unit
        state.drawn == 0 -> PrimaryButton(
            stringResource(R.string.footer_samples),
            onClick = { actions.draw(open.map { it.id }) },
        )
        open.isEmpty() -> PrimaryButton(stringResource(R.string.footer_pack), actions.buildPack, icon = Glyphs.Pack)
        else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton(stringResource(R.string.footer_pack), actions.buildPack, icon = Glyphs.Pack)
            PrimaryButton(
                stringResource(R.string.footer_draw_rest, open.size),
                onClick = { actions.draw(open.map { it.id }) },
            )
        }
    }
}

@Composable
private fun FooterMessage(
    title: String,
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    onClose: (() -> Unit)? = null,
) {
    val liquid = rememberLiquid()
    Row(
        Modifier
            .fillMaxWidth()
            .liquidTouch(liquid)
            .glass(RoundedCornerShape(26.dp), GlassWeight.BAR, liquid)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = 68.dp)
            .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(icon, color = Theme.colors.accent)
        Column(Modifier.weight(1f)) {
            Text(title, style = Theme.type.label)
            Text(text, style = Theme.type.caption, color = Theme.colors.inkSoft)
        }
        if (onClose != null) {
            Box(
                Modifier.size(48.dp).clip(CapsuleShape).clickable(role = Role.Button, onClick = onClose),
                Alignment.Center,
            ) { Glyph(Glyphs.Close, label = stringResource(R.string.dismiss), size = 18.dp) }
        } else {
            Glyph(Glyphs.Forward, color = Theme.colors.inkSoft, size = 18.dp, modifier = Modifier.padding(end = 10.dp))
        }
    }
}

@Composable
private fun BatchBar(progress: BatchProgress, icons: List<IconEntity>, actions: SetActions) {
    val batch = progress.batch
    val finished = progress.done + progress.failed
    val running = batch.state == BatchState.RUNNING
    val offline = progress.problem == GenerationProblem.OFFLINE
    val title = when {
        offline -> stringResource(R.string.problem_offline)
        batch.state == BatchState.STOPPED -> stringResource(progress.problem?.text?.title ?: R.string.batch_stopped)
        running -> stringResource(R.string.batch_running, finished, progress.jobs.size)
        else -> stringResource(R.string.batch_paused, finished, progress.jobs.size)
    }
    val detail = when {
        offline -> stringResource(R.string.batch_offline_text)
        batch.state == BatchState.STOPPED -> stringResource(R.string.batch_stopped_text)
        running -> workText(progress, icons)
        progress.spentMicros > 0 -> stringResource(R.string.batch_spent, formatCost(progress.spentMicros))
        else -> stringResource(R.string.batch_details)
    }
    val liquid = rememberLiquid()
    Row(
        Modifier
            .fillMaxWidth()
            .liquidTouch(liquid)
            .glass(RoundedCornerShape(26.dp), GlassWeight.BAR, liquid)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = actions.openProgress)
            .heightIn(min = 68.dp)
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Vessel(
            fraction = finished / progress.jobs.size.coerceAtLeast(1).toFloat(),
            active = progress.running.isNotEmpty(),
            color = if (batch.state == BatchState.STOPPED) Theme.colors.danger else Theme.colors.ember,
        )
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            RollingText(title, style = Theme.type.label)
            RollingText(detail, style = Theme.type.caption, color = Theme.colors.inkSoft, maxLines = 2)
        }
        if (batch.state != BatchState.STOPPED) {
            Box(
                Modifier.size(48.dp).clip(CapsuleShape).clickable(role = Role.Button) {
                    if (running) actions.pause(batch.id) else actions.resume(batch.id)
                },
                Alignment.Center,
            ) {
                Glyph(
                    if (running) Glyphs.Pause else Glyphs.Play,
                    label = stringResource(if (running) R.string.batch_pause else R.string.batch_resume),
                )
            }
        } else {
            Glyph(Glyphs.Forward, color = Theme.colors.inkSoft, size = 18.dp, modifier = Modifier.padding(end = 10.dp))
        }
    }
}

/** Was gerade entsteht und wie lange es noch dauert. */
@Composable
private fun workText(progress: BatchProgress, icons: List<IconEntity>): String {
    val names = progress.running.mapNotNull { job -> icons.firstOrNull { it.id == job.iconId }?.label }
    if (names.isEmpty()) return stringResource(R.string.batch_between)
    val left = progress.remainingMillis ?: return stringResource(R.string.batch_drawing, names.joinToString())
    return stringResource(R.string.batch_drawing_left, names.joinToString(), formatDuration((left / 1000).toInt().coerceAtLeast(1)))
}

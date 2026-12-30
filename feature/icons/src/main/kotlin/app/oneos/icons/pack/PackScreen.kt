package app.oneos.icons.pack

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.oneos.device.InstalledPackState
import app.oneos.device.ThemePark
import app.oneos.design.CapsuleShape
import app.oneos.design.pageGround
import app.oneos.design.GlassIconButton
import app.oneos.design.GlassStage
import app.oneos.design.Glyphs
import app.oneos.design.Motion
import app.oneos.design.Notice
import app.oneos.design.NoticeTone
import app.oneos.design.PrimaryButton
import app.oneos.design.QuietButton
import app.oneos.design.Scenery
import app.oneos.design.SceneryBackground
import app.oneos.design.SecondaryButton
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.design.motionSpec
import app.oneos.icons.IconImage
import app.oneos.icons.R
import app.oneos.icons.rememberStyled
import app.oneos.model.Finish

class PackActions(
    val back: () -> Unit = {},
    val install: () -> Unit = {},
    val export: () -> Unit = {},
    val allowInstall: () -> Unit = {},
    val removeOldPack: () -> Unit = {},
    val openThemePark: () -> Unit = {},
    val openStore: () -> Unit = {},
)

/** Baut und installiert das Pack und erklärt danach den Weg in Theme Park. */
@Composable
fun PackScreen(state: PackState, actions: PackActions, modifier: Modifier = Modifier) {
    GlassStage(
        modifier = modifier.fillMaxSize(),
        content = {
            Column(Modifier.fillMaxSize().pageGround().verticalScroll(rememberScrollState())) {
                PackCover(state)
                Column(
                    Modifier.padding(horizontal = 20.dp).padding(top = 22.dp, bottom = 28.dp).navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (state.step == PackStep.Installed) InstalledContent(state, actions) else BuildContent(state, actions)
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
        },
    )
}

@Composable
private fun PackCover(state: PackState) {
    val scenery = if (state.backdrop.scenery is Scenery.Window) state.backdrop.fallback else state.backdrop.scenery
    Box(Modifier.fillMaxWidth().height(286.dp), Alignment.BottomCenter) {
        SceneryBackground(scenery, Modifier.clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)))
        Column(Modifier.padding(bottom = 26.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            state.icons.take(12).chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    row.forEach { icon ->
                        IconImage(rememberStyled(icon, state.style, state.backdrop.wallpaperColor, 176), Modifier.size(58.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BuildContent(state: PackState, actions: PackActions) {
    val count = state.icons.size
    val step = state.step
    val foreign = state.installed is InstalledPackState.ForeignKey
    Column {
        Text(stringResource(R.string.pack_title), style = Theme.type.display, modifier = Modifier.semantics { heading() })
        val rest = state.total - count
        Text(
            if (rest == 0) {
                pluralStringResource(R.plurals.pack_text_all, count, count)
            } else {
                pluralStringResource(R.plurals.pack_text, count, count, rest)
            },
            color = Theme.colors.inkSoft,
        )
    }
    if (step is PackStep.Failed) {
        FailureNotice(step.problem)
    } else if (state.exported) {
        Notice(stringResource(R.string.pack_exported), stringResource(R.string.pack_exported_text), icon = Glyphs.Check)
    }
    if (foreign) {
        Notice(
            stringResource(R.string.pack_other_key),
            stringResource(R.string.pack_other_key_text),
            tone = NoticeTone.PROBLEM,
            action = stringResource(R.string.pack_remove_old),
            onAction = actions.removeOldPack,
        )
    }
    if (!state.mayInstall) {
        Notice(
            stringResource(R.string.pack_permission),
            stringResource(R.string.pack_permission_text),
            action = stringResource(R.string.pack_permission_open),
            onAction = actions.allowInstall,
        )
    }
    when (step) {
        is PackStep.Building -> BuildProgress(step)
        PackStep.Confirming -> Text(
            stringResource(R.string.pack_confirming),
            style = Theme.type.label,
            color = Theme.colors.ember,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(
                stringResource(if (state.installed is InstalledPackState.Updatable) R.string.pack_update else R.string.pack_install),
                actions.install,
                Modifier.fillMaxWidth(),
                icon = Glyphs.Pack,
                enabled = count > 0 && !foreign && state.mayInstall,
            )
            SecondaryButton(stringResource(R.string.pack_export), actions.export, Modifier.fillMaxWidth(), icon = Glyphs.Export, enabled = count > 0)
            if (state.style.finish == Finish.TONAL) {
                Text(stringResource(R.string.pack_tonal), style = Theme.type.caption, color = Theme.colors.inkSoft)
            }
        }
    }
    if (state.installed is InstalledPackState.Updatable && step !is PackStep.Building && step != PackStep.Confirming) {
        ThemeParkGuide(state, actions, heading = stringResource(R.string.guide_title))
    }
}

@Composable
private fun BuildProgress(step: PackStep.Building) {
    val colors = Theme.colors
    val fraction by animateFloatAsState(step.done / step.total.coerceAtLeast(1).toFloat(), motionSpec(Motion.gentle()), label = "build")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.pack_building, step.done, step.total), style = Theme.type.label)
        Box(
            Modifier.fillMaxWidth().height(8.dp).clip(CapsuleShape).background(colors.well).drawBehind {
                drawRoundRect(colors.ember, size = Size(size.width * fraction, size.height), cornerRadius = CornerRadius(size.height / 2f))
            },
        )
    }
}

@Composable
private fun FailureNotice(problem: PackProblem) {
    val (title, text) = when (problem) {
        PackProblem.CANCELLED -> R.string.pack_cancelled to R.string.pack_cancelled_text
        PackProblem.BLOCKED -> R.string.pack_blocked to R.string.pack_blocked_text
        PackProblem.OTHER_KEY -> R.string.pack_other_key to R.string.pack_other_key_text
        PackProblem.NO_SPACE -> R.string.pack_no_space to R.string.pack_no_space_text
        PackProblem.BUILD -> R.string.pack_build_failed to R.string.pack_build_failed_text
        PackProblem.UNKNOWN -> R.string.pack_unknown to R.string.pack_unknown_text
    }
    Notice(
        stringResource(title),
        stringResource(text),
        tone = if (problem == PackProblem.CANCELLED) NoticeTone.INFO else NoticeTone.PROBLEM,
        icon = if (problem == PackProblem.CANCELLED) Glyphs.Undo else Glyphs.Alert,
    )
}

@Composable
private fun InstalledContent(state: PackState, actions: PackActions) {
    Column {
        Text(stringResource(R.string.installed_title), style = Theme.type.display, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.installed_text), color = Theme.colors.inkSoft)
    }
    ThemeParkGuide(state, actions, heading = null)
}

@Composable
private fun ThemeParkGuide(state: PackState, actions: PackActions, heading: String?) {
    val missing = state.themePark == ThemePark.Availability.MISSING
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (heading != null) Text(heading, style = Theme.type.headline, modifier = Modifier.semantics { heading() })
        if (missing) {
            Notice(
                stringResource(R.string.guide_missing),
                stringResource(R.string.guide_missing_text),
                action = stringResource(R.string.guide_store),
                onAction = actions.openStore,
            )
        }
        GuideSteps(state)
        Text(stringResource(R.string.guide_note), style = Theme.type.caption, color = Theme.colors.inkSoft)
        if (!missing) {
            PrimaryButton(
                stringResource(if (state.themePark == ThemePark.Availability.INSTALLED) R.string.guide_open else R.string.guide_open_good_lock),
                actions.openThemePark,
                Modifier.fillMaxWidth(),
            )
        }
        if (state.step == PackStep.Installed) {
            QuietButton(stringResource(R.string.done), actions.back, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

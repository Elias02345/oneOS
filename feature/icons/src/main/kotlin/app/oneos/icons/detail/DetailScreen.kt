package app.oneos.icons.detail

import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.oneos.data.ReferenceEntity
import app.oneos.design.CapsuleShape
import app.oneos.design.GlassIconButton
import app.oneos.design.GlassStage
import app.oneos.design.Glyphs
import app.oneos.design.ListRow
import app.oneos.design.Motion
import app.oneos.design.Notice
import app.oneos.design.NoticeTone
import app.oneos.design.PrimaryButton
import app.oneos.design.SceneryBackground
import app.oneos.design.Section
import app.oneos.design.Sheet
import app.oneos.design.Switch
import app.oneos.design.Text
import app.oneos.design.TextInput
import app.oneos.design.Theme
import app.oneos.design.bleed
import app.oneos.design.hero
import app.oneos.design.liquidPress
import app.oneos.design.motionSpec
import app.oneos.design.pageGround
import app.oneos.design.rememberElapsed
import app.oneos.design.rememberHaptics
import app.oneos.icons.IconImage
import app.oneos.icons.LivingIcon
import app.oneos.icons.ProblemStep
import app.oneos.icons.R
import app.oneos.icons.ReferenceStrip
import app.oneos.icons.displayName
import app.oneos.icons.formatDuration
import app.oneos.icons.rememberOriginal
import app.oneos.icons.rememberStyled
import app.oneos.icons.text
import kotlinx.coroutines.launch

class DetailActions(
    val back: () -> Unit = {},
    val redraw: () -> Unit = {},
    val activate: (Long?) -> Unit = {},
    val setNote: (String) -> Unit = {},
    val setIncluded: (Boolean) -> Unit = {},
    val addReferences: (List<Uri>) -> Unit = {},
    val removeReference: (ReferenceEntity) -> Unit = {},
    val openProvider: () -> Unit = {},
)

@Composable
fun DetailScreen(state: DetailState, note: String, actions: DetailActions, modifier: Modifier = Modifier) {
    var showPrompt by rememberSaveable { mutableStateOf(false) }
    val colors = Theme.colors
    GlassStage(
        modifier = modifier.fillMaxSize(),
        content = {
            Column(Modifier.fillMaxSize().pageGround().verticalScroll(rememberScrollState()).imePadding()) {
                Box(Modifier.fillMaxWidth().height(332.dp), Alignment.Center) {
                    SceneryBackground(state.backdrop.scenery, Modifier.clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)))
                    Stage(state, Modifier.statusBarsPadding().padding(top = 26.dp))
                }
                Column(
                    Modifier.padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 28.dp).navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    Heading(state)
                    if (state.problem != null) {
                        val text = state.problem.text
                        Notice(
                            title = stringResource(text.title),
                            text = stringResource(text.text),
                            tone = NoticeTone.PROBLEM,
                            action = if (text.step == ProblemStep.OPEN_PROVIDER) stringResource(R.string.open_provider) else null,
                            onAction = actions.openProvider,
                        )
                    }
                    val seconds = rememberElapsed(state.startedAt)
                    PrimaryButton(
                        text = when {
                            seconds != null -> stringResource(R.string.detail_working_since, formatDuration(seconds))
                            state.working -> stringResource(R.string.detail_working)
                            state.versions.isEmpty() -> stringResource(R.string.detail_draw)
                            else -> stringResource(R.string.detail_redraw)
                        },
                        busy = state.working,
                        onClick = actions.redraw,
                        icon = Glyphs.Redraw,
                        enabled = !state.working && !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.busy) {
                        Text(stringResource(R.string.detail_busy), style = Theme.type.caption, color = colors.inkSoft)
                    }
                    if (state.versions.isNotEmpty()) Versions(state, actions.activate)
                    Wishes(state, note, actions)
                    Section(title = null) {
                        ListRow(
                            title = stringResource(R.string.detail_included),
                            detail = stringResource(R.string.detail_included_text),
                            trailing = {
                                Switch(state.icon.included, actions.setIncluded, stringResource(R.string.detail_included))
                            },
                        )
                    }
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
            GlassIconButton(
                Glyphs.Eye,
                stringResource(R.string.prompt_show),
                { showPrompt = true },
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 14.dp, top = 8.dp),
            )
            Sheet(showPrompt, { showPrompt = false }, stringResource(R.string.prompt_final)) {
                Spacer(Modifier.height(10.dp))
                Text(state.prompt, color = colors.ink)
            }
        },
    )
}

/** Großes Icon. Waagerechtes Wischen zieht die Grenze zwischen Original und neuer Fassung. */
@Composable
private fun Stage(state: DetailState, modifier: Modifier = Modifier) {
    val original = rememberOriginal(state.icon)
    val restyled = state.icon.activeVersion?.let { rememberStyled(state.icon, state.style, state.backdrop.wallpaperColor, STAGE_PIXELS, it) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val split = remember { Animatable(0f) }
    val settle = motionSpec(Motion.settle<Float>())
    var left by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableFloatStateOf(1f) }
    val label = stringResource(R.string.detail_stage, state.icon.label)
    Box(
        modifier
            .size(212.dp)
            .onPlaced {
                left = it.positionInWindow().x
                width = it.size.width.toFloat()
            }
            .pointerInput(restyled != null) {
                if (restyled == null) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { start -> scope.launch { split.animateTo((start.x / size.width).coerceIn(0f, 1f), settle) } },
                    onDragEnd = { scope.launch { split.animateTo(0f, settle) } },
                    onDragCancel = { scope.launch { split.animateTo(0f, settle) } },
                ) { change, _ ->
                    change.consume()
                    val next = (change.position.x / size.width).coerceIn(0f, 1f)
                    if ((next == 0f || next == 1f) && next != split.value) haptics.tick()
                    scope.launch { split.snapTo(next) }
                }
            }
            .semantics { contentDescription = label },
    ) {
        LivingIcon(
            original = original,
            restyled = restyled,
            revision = state.icon.activeVersion,
            working = state.working,
            splitX = { left + width * split.value },
            onArrive = haptics::confirm,
            modifier = Modifier.fillMaxSize().hero(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (minOf(split.value, 1f - split.value) * 12f).coerceIn(0f, 1f) }
                .drawBehind {
                    val x = size.width * split.value
                    drawLine(Color.White, Offset(x, -14.dp.toPx()), Offset(x, size.height + 14.dp.toPx()), 2.dp.toPx())
                },
        )
    }
}

@Composable
private fun Heading(state: DetailState) {
    val active = state.versions.firstOrNull { it.id == state.icon.activeVersion }
    Column {
        Text(state.icon.label, style = Theme.type.display, modifier = Modifier.semantics { heading() }, maxLines = 2)
        Text(
            if (active == null) {
                stringResource(R.string.detail_original)
            } else {
                val number = state.versions.size - state.versions.indexOf(active)
                val age = DateUtils.getRelativeTimeSpanString(active.createdAt).toString()
                stringResource(R.string.detail_version, number, state.versions.size, age)
            },
            style = Theme.type.label,
            color = Theme.colors.inkSoft,
        )
        if (state.icon.activeVersion != null) {
            Text(stringResource(R.string.detail_compare_hint), style = Theme.type.caption, color = Theme.colors.inkSoft)
        }
    }
}

@Composable
private fun Versions(state: DetailState, onActivate: (Long?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.detail_versions), style = Theme.type.headline, modifier = Modifier.semantics { heading() })
        LazyRow(
            Modifier.bleed(18.dp),
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.versions, key = { it.id }) { version ->
                val number = state.versions.size - state.versions.indexOf(version)
                VersionTile(
                    image = rememberStyled(state.icon, state.style, state.backdrop.wallpaperColor, TILE_PIXELS, version.id),
                    label = number.toString(),
                    description = stringResource(R.string.detail_version_label, number),
                    active = version.id == state.icon.activeVersion,
                    onClick = { onActivate(version.id) },
                )
            }
            item(key = "original") {
                val label = stringResource(R.string.compare_original)
                VersionTile(rememberOriginal(state.icon), label, label, state.icon.activeVersion == null) { onActivate(null) }
            }
        }
    }
}

@Composable
private fun VersionTile(image: ImageBitmap?, label: String, description: String, active: Boolean, onClick: () -> Unit) {
    val colors = Theme.colors
    val haptics = rememberHaptics()
    Column(
        Modifier
            .width(76.dp)
            .liquidPress(RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .then(if (active) Modifier.border(2.dp, colors.accent, RoundedCornerShape(20.dp)) else Modifier)
            .background(colors.surface)
            .clickable(role = Role.RadioButton) {
                haptics.select()
                onClick()
            }
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                selected = active
                contentDescription = description
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconImage(image, Modifier.size(54.dp))
        Text(label, style = Theme.type.micro, color = if (active) colors.accent else colors.inkSoft, maxLines = 1)
    }
}

@Composable
private fun Wishes(state: DetailState, note: String, actions: DetailActions) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.detail_wishes), style = Theme.type.headline, modifier = Modifier.semantics { heading() })
            Text(
                stringResource(R.string.detail_wishes_text, state.style.displayName),
                style = Theme.type.caption,
                color = Theme.colors.inkSoft,
            )
            TextInput(
                value = note,
                onChange = actions.setNote,
                label = stringResource(R.string.detail_note),
                placeholder = stringResource(R.string.detail_note_hint),
                singleLine = false,
                minHeight = 92.dp,
            )
        }
        ReferenceStrip(
            state.references,
            stringResource(R.string.references_icon_hint),
            actions.addReferences,
            actions.removeReference,
        )
    }
}

private const val STAGE_PIXELS = 640
private const val TILE_PIXELS = 160

package app.oneos.icons.set

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.oneos.data.BatchState
import app.oneos.data.IconEntity
import app.oneos.data.JobState
import app.oneos.design.CapsuleShape
import app.oneos.design.GlassIconButton
import app.oneos.design.GlassStage
import app.oneos.design.Glyph
import app.oneos.design.Glyphs
import app.oneos.design.LiquidSwap
import app.oneos.design.Motion
import app.oneos.design.Pond
import app.oneos.design.SceneryBackground
import app.oneos.design.Segmented
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.design.floating
import app.oneos.design.glass
import app.oneos.design.liquidTouch
import app.oneos.design.motionSpec
import app.oneos.design.originOf
import app.oneos.design.reducedMotion
import app.oneos.design.rememberHaptics
import app.oneos.design.rememberLiquid
import app.oneos.design.rememberPond
import app.oneos.design.yielding
import app.oneos.icons.IconPlaceholder
import app.oneos.icons.LivingIcon
import app.oneos.icons.R
import app.oneos.icons.WorkingMark
import app.oneos.icons.displayName
import app.oneos.icons.ink
import app.oneos.icons.needsTextShadow
import app.oneos.icons.rememberOriginal
import app.oneos.icons.rememberStyled
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Was in der Set-Ansicht passieren kann. Die Umsetzung liegt außerhalb, damit die Ansicht allein darstellbar ist. */
class SetActions(
    val openIcon: (IconEntity) -> Unit = {},
    val draw: (List<String>) -> Unit = {},
    val buildPack: () -> Unit = {},
    val openSamples: () -> Unit = {},
    val openProgress: () -> Unit = {},
    val pause: (Long) -> Unit = {},
    val resume: (Long) -> Unit = {},
    val retryFailed: (Long) -> Unit = {},
    val dismissBatch: (Long) -> Unit = {},
    val setIncluded: (Collection<String>, Boolean) -> Unit = { _, _ -> },
    val chooseScenery: () -> Unit = {},
)

private enum class SetFilter { ALL, OPEN, DRAWN }

/** Platz für die Tab-Leiste und die Aktion darüber. */
private val BOTTOM_SPACE = 168.dp
internal val TAB_BAR_SPACE = 84.dp

@Composable
fun SetScreen(state: SetState, actions: SetActions, modifier: Modifier = Modifier, initialSplit: Float = 0f) {
    var width by remember { mutableIntStateOf(0) }
    val split = remember { Animatable(initialSplit) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(SetFilter.ALL) }
    var selection by rememberSaveable { mutableStateOf(emptyList<String>()) }

    val icons = state.icons
    val visible = remember(icons, query, filter) {
        icons.orEmpty().filter { icon ->
            val matches = query.isBlank() || icon.label.contains(query.trim(), ignoreCase = true)
            matches && when (filter) {
                SetFilter.ALL -> true
                SetFilter.OPEN -> icon.activeVersion == null
                SetFilter.DRAWN -> icon.activeVersion != null
            }
        }
    }
    val working = remember(state.batch) {
        state.batch?.takeIf { it.isOpen }?.jobs.orEmpty().filter { it.state == JobState.RUNNING }.map { it.iconId }.toSet()
    }
    // Während ein Batch läuft, treten wartende Icons zurück. So sieht man die Arbeit durch das Set wandern.
    val queued = remember(state.batch) {
        state.batch?.takeIf { it.batch.state == BatchState.RUNNING }?.jobs.orEmpty().filter { it.state == JobState.PENDING }.map { it.iconId }.toSet()
    }
    val pond = rememberPond()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    GlassStage(
        modifier = modifier.fillMaxSize().onSizeChanged { width = it.width },
        content = {
            SceneryBackground(state.backdrop.scenery)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 68.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = statusBar + 14.dp,
                    bottom = navigationBar + BOTTOM_SPACE,
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                fullWidth("header") {
                    Header(state, searching, filter, { filter = it })
                }
                when {
                    icons == null -> items(24, key = { "loading-$it" }) { IconPlaceholder(Modifier.aspectRatio(1f), index = it / 4 + it % 4) }
                    icons.isEmpty() -> fullWidth("empty") { EmptyMessage(state, R.string.set_empty, R.string.set_empty_text) }
                    visible.isEmpty() -> fullWidth("nothing") {
                        EmptyMessage(state, R.string.set_no_match, R.string.set_no_match_text)
                    }
                    else -> items(visible, key = { it.id }, contentType = { "icon" }) { icon ->
                        SetIcon(
                            icon = icon,
                            state = state,
                            splitX = { split.value * width },
                            working = icon.id in working,
                            queued = icon.id in queued,
                            pond = pond,
                            selecting = selection.isNotEmpty(),
                            isSelected = icon.id in selection,
                            onClick = {
                                if (selection.isEmpty()) actions.openIcon(icon) else selection = selection.toggle(icon.id)
                            },
                            onLongClick = { selection = selection.toggle(icon.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        },
        overlay = {
            TopActions(
                searching = searching,
                query = query,
                onQuery = { query = it },
                onSearch = {
                    searching = !searching
                    if (!searching) {
                        query = ""
                        filter = SetFilter.ALL
                    }
                },
                onScenery = actions.chooseScenery,
            )
            if (state.drawn > 0 && selection.isEmpty()) CompareHandle(split, width)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 18.dp, end = 18.dp, bottom = navigationBar + TAB_BAR_SPACE),
                contentAlignment = Alignment.BottomCenter,
            ) {
                LiquidSwap(selection, key = { it.isEmpty() }) { chosen ->
                    if (chosen.isNotEmpty()) {
                        val excluded = icons.orEmpty().filter { it.id in chosen }.all { !it.included }
                        SelectionBar(
                            count = chosen.size,
                            excluded = excluded,
                            onDraw = {
                                actions.draw(chosen)
                                selection = emptyList()
                            },
                            onToggleIncluded = {
                                actions.setIncluded(chosen, excluded)
                                selection = emptyList()
                            },
                            onClose = { selection = emptyList() },
                        )
                    } else if (icons != null) {
                        SetFooter(state, actions)
                    }
                }
            }
        },
    )
}

private fun List<String>.toggle(id: String) = if (id in this) this - id else this + id

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun sceneryText(state: SetState, style: TextStyle): TextStyle =
    if (state.backdrop.scenery.needsTextShadow) {
        style.copy(shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 2f), blurRadius = 10f))
    } else {
        style
    }

@Composable
private fun Header(
    state: SetState,
    searching: Boolean,
    filter: SetFilter,
    onFilter: (SetFilter) -> Unit,
) {
    val ink = state.backdrop.scenery.ink
    // Das Suchfeld wächst über den Titel hinweg, er macht ihm Platz.
    val titled by animateFloatAsState(if (searching) 0f else 1f, motionSpec(Motion.quick()), label = "title")
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(
            stringResource(R.string.set_title),
            style = sceneryText(state, Theme.type.display),
            color = ink,
            modifier = Modifier.padding(end = 112.dp).graphicsLayer { alpha = titled }.semantics { heading() },
        )
        val total = state.icons?.size ?: 0
        Text(
            if (state.icons == null) {
                stringResource(R.string.set_loading)
            } else if (total == 0) {
                ""
            } else if (state.drawn == 0) {
                pluralStringResource(R.plurals.set_count, total, total)
            } else {
                stringResource(R.string.set_progress, state.drawn, total, state.style.displayName)
            },
            style = sceneryText(state, Theme.type.label),
            color = ink.copy(alpha = 0.86f),
        )
        AnimatedVisibility(
            visible = searching,
            enter = expandVertically(motionSpec(Motion.settle())) + fadeIn(),
            exit = shrinkVertically(motionSpec(Motion.quick())) + fadeOut(),
        ) {
            Box(Modifier.padding(top = 14.dp)) {
                Segmented(
                    options = listOf(
                        SetFilter.ALL to stringResource(R.string.filter_all),
                        SetFilter.OPEN to stringResource(R.string.filter_open),
                        SetFilter.DRAWN to stringResource(R.string.filter_drawn),
                    ),
                    selected = filter,
                    onSelect = onFilter,
                )
            }
        }
    }
}

@Composable
private fun EmptyMessage(state: SetState, title: Int, text: Int) {
    val ink = state.backdrop.scenery.ink
    Column(
        Modifier.fillMaxWidth().padding(vertical = 72.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Glyph(Glyphs.Search, color = ink, size = 34.dp)
        Text(stringResource(title), style = sceneryText(state, Theme.type.title), color = ink, align = TextAlign.Center)
        Text(stringResource(text), style = sceneryText(state, Theme.type.body), color = ink.copy(alpha = 0.86f), align = TextAlign.Center)
    }
}

@Composable
private fun SetIcon(
    icon: IconEntity,
    state: SetState,
    splitX: () -> Float,
    working: Boolean,
    queued: Boolean,
    pond: Pond,
    selecting: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val original = rememberOriginal(icon)
    val restyled = if (icon.activeVersion != null) {
        rememberStyled(icon, state.style, state.backdrop.wallpaperColor, GRID_ICON_PIXELS)
    } else {
        null
    }
    // Ein fertiges Icon zeigt beim Öffnen nie kurz das Original. Ein gerade gezeichnetes behält es, bis das neue da ist.
    val wasDrawn = remember(icon.id) { icon.activeVersion != null }
    val loading = wasDrawn && icon.activeVersion != null && restyled == null
    val scale by animateFloatAsState(if (isSelected) 0.86f else 1f, motionSpec(Motion.liquid()), label = "selected")
    val visibility by animateFloatAsState(
        if (!icon.included) 0.42f else if (queued) 0.62f else 1f,
        motionSpec(Motion.gentle()),
        label = "visibility",
    )
    val liquid = rememberLiquid()
    var center by remember { mutableStateOf(Offset.Unspecified) }
    val description = when {
        working -> stringResource(R.string.icon_working)
        !icon.included -> stringResource(R.string.icon_excluded)
        icon.activeVersion != null -> stringResource(R.string.icon_drawn)
        else -> stringResource(R.string.icon_original)
    }
    Column(
        modifier
            .liquidTouch(liquid, marks = false)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onLongClickLabel = stringResource(R.string.set_select),
                onLongClick = {
                    haptics.confirm()
                    pond.drop(center, 0.7f)
                    onLongClick()
                },
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                stateDescription = description
                selected = isSelected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            LivingIcon(
                original = original.takeUnless { loading },
                restyled = restyled,
                revision = icon.activeVersion,
                working = working,
                splitX = splitX,
                seed = icon.id.hashCode() % 7,
                // Das fertige Icon plumpst ins Raster, die Nachbarn weichen kurz aus.
                onArrive = {
                    haptics.land()
                    pond.drop(center)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .originOf(liquid, IconShape)
                    .floating(pond) { center = it }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        alpha = visibility
                    }
                    .yielding(liquid, growth = 5f),
            )
            if (working && reducedMotion) WorkingMark(Modifier.align(Alignment.TopEnd))
            if (selecting) SelectionMark(isSelected, Modifier.align(Alignment.TopEnd))
        }
        Text(
            icon.label,
            style = sceneryText(state, Theme.type.micro),
            color = state.backdrop.scenery.ink,
            align = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun SelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
    val colors = Theme.colors
    Box(
        modifier.size(22.dp).clip(CapsuleShape).drawBehind { drawRect(if (selected) colors.accent else colors.ground) },
        Alignment.Center,
    ) {
        if (selected) Glyph(Glyphs.Check, color = colors.onAccent, size = 14.dp)
    }
}

/** Aktionen oben rechts. Die Lupe wächst zum Suchfeld heran und zieht sich danach wieder zusammen. */
@Composable
private fun BoxScope.TopActions(
    searching: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onScenery: () -> Unit,
) {
    val liquid = rememberLiquid(appear = true)
    val size = motionSpec(Motion.liquid<IntSize>())
    val fade = motionSpec(Motion.quick<Float>())
    AnimatedContent(
        targetState = searching,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .statusBarsPadding()
            .padding(top = 8.dp, start = 14.dp, end = 14.dp)
            .liquidTouch(liquid)
            .glass(CapsuleShape, liquid = liquid),
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) using SizeTransform(clip = false) { _, _ -> size } },
        contentAlignment = Alignment.CenterEnd,
        label = "search",
    ) { open ->
        if (open) SearchField(query, onQuery, onClose = onSearch) else {
            Row(Modifier.padding(horizontal = 4.dp)) {
                TopAction(Glyphs.Search, stringResource(R.string.set_search), onSearch)
                TopAction(Glyphs.Image, stringResource(R.string.scenery_title), onScenery)
            }
        }
    }
}

@Composable
private fun TopAction(icon: ImageVector, label: String, onClick: () -> Unit) = Box(
    Modifier.size(46.dp, 48.dp).clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick),
    Alignment.Center,
) { Glyph(icon, label = label, color = Theme.colors.ink) }

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val colors = Theme.colors
    val focus = remember { FocusRequester() }
    val label = stringResource(R.string.set_search)
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Glyph(Glyphs.Search, color = colors.inkSoft, size = 20.dp)
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(label, color = colors.inkSoft)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = label },
                textStyle = Theme.type.body.merge(color = colors.ink),
                singleLine = true,
                cursorBrush = SolidColor(colors.accent),
            )
        }
        TopAction(Glyphs.Close, stringResource(R.string.set_search_close), onClose)
    }
}

/** Senkrechte Linie mit Glasgriff. Nach rechts gezogen deckt sie die Originalicons auf. */
@Composable
private fun BoxScope.CompareHandle(split: Animatable<Float, *>, width: Int) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val settle = motionSpec(Motion.settle<Float>())
    // In Ruhe liegt der Griff schmal am linken Rand und verdeckt kein Icon.
    val opened by animateFloatAsState(if (split.value > 0.004f) 1f else 0f, settle, label = "handle")
    val knob = 26.dp + 20.dp * opened
    val inset = with(density) { (knob / 2 + 3.dp).toPx() }
    val label = stringResource(R.string.compare_label)
    val showOriginals = stringResource(R.string.compare_show_original)
    val showNew = stringResource(R.string.compare_show_new)
    val liquid = rememberLiquid()

    Box(
        Modifier
            .fillMaxHeight()
            .offset { IntOffset((split.value * width).roundToInt() - 1, 0) }
            .size(2.dp, 4000.dp)
            .graphicsLayer { alpha = (minOf(split.value, 1f - split.value) * 14f).coerceIn(0f, 1f) }
            .drawBehind {
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.14f to Color.White.copy(alpha = 0.9f),
                        0.80f to Color.White.copy(alpha = 0.9f),
                        1f to Color.Transparent,
                        endY = size.height,
                    ),
                )
            },
    )
    Row(
        Modifier
            .align(Alignment.CenterStart)
            .offset {
                val center = (split.value * width).coerceIn(inset, (width - inset).coerceAtLeast(inset))
                IntOffset((center - knob.toPx() / 2f).roundToInt(), 0)
            }
            .size(knob, 62.dp)
            .liquidTouch(liquid)
            .glass(CapsuleShape, liquid = liquid)
            .draggable(
                state = rememberDraggableState { delta ->
                    if (width == 0) return@rememberDraggableState
                    val next = (split.value + delta / width).coerceIn(0f, 1f)
                    if ((next == 0f || next == 1f) && next != split.value) haptics.tick()
                    scope.launch { split.snapTo(next) }
                },
                orientation = Orientation.Horizontal,
                onDragStopped = { velocity ->
                    val target = when {
                        velocity < -900f || split.value < 0.10f -> 0f
                        velocity > 900f || split.value > 0.90f -> 1f
                        else -> split.value
                    }
                    split.animateTo(target, settle)
                },
            )
            .semantics {
                contentDescription = label
                customActions = listOf(
                    CustomAccessibilityAction(showOriginals) { scope.launch { split.animateTo(1f, settle) }; true },
                    CustomAccessibilityAction(showNew) { scope.launch { split.animateTo(0f, settle) }; true },
                )
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(if (opened > 0.5f) Glyphs.Compare else Glyphs.Forward, color = Theme.colors.ink, size = 18.dp + 6.dp * opened)
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    excluded: Boolean,
    onDraw: () -> Unit,
    onToggleIncluded: () -> Unit,
    onClose: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassIconButton(Glyphs.Close, stringResource(R.string.selection_close), onClose)
        app.oneos.design.GlassButton(
            stringResource(if (excluded) R.string.selection_include else R.string.selection_exclude),
            onToggleIncluded,
        )
        app.oneos.design.PrimaryButton(
            pluralStringResource(R.plurals.selection_draw, count, count),
            onDraw,
            enabled = !excluded,
        )
    }
}

/** Umriss der Icons, aus denen Seiten herauswachsen. */
internal val IconShape = RoundedCornerShape(30)

internal const val GRID_ICON_PIXELS = 224

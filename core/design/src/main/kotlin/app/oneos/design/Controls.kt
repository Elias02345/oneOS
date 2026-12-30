package app.oneos.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt

val LocalContentColor = compositionLocalOf { Color.Unspecified }

/** Gedrückte Elemente geben federnd nach. */
@Composable
internal fun Modifier.pressScale(source: MutableInteractionSource, amount: Float = 0.955f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) amount else 1f, motionSpec(Motion.quick()), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Hauptaktion einer Ansicht aus getöntem Glas. Pro Ansicht höchstens eine. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    /** Die Aktion läuft. Der Knopf bleibt kräftig und zeigt, dass gearbeitet wird, statt nur blass zu werden. */
    busy: Boolean = false,
) {
    val colors = Theme.colors
    LiquidButton(text, onClick, modifier, icon, enabled, 54.dp, colors.accent, colors.onAccent, busy = busy)
}

/** Nebenaktion auf ruhigem Grund. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val colors = Theme.colors
    val content = if (danger) colors.danger else colors.ink
    LiquidButton(text, onClick, modifier, icon, enabled, 48.dp, colors.ink.copy(alpha = 0.08f), content, elevated = false)
}

/** Schwebende Aktion über Bildern. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) = LiquidButton(text, onClick, modifier, icon, enabled, 48.dp, Color.Unspecified, Theme.colors.ink)

/** Runder Glasknopf mit Symbol. [label] beschreibt die Aktion für Vorlesehilfen. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    enabled: Boolean = true,
) {
    val liquid = rememberLiquid(appear = true)
    Box(
        modifier = modifier
            .size(size)
            .liquidTouch(liquid, enabled)
            .glass(CapsuleShape, liquid = liquid)
            .clickable(interactionSource = null, indication = null, enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Glyph(icon, label = label, color = Theme.colors.ink, modifier = Modifier.alpha(if (enabled) 1f else 0.4f))
    }
}

/** Textaktion ohne Fläche. */
@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Box(
        modifier = modifier
            .liquidPress(CapsuleShape)
            .clip(CapsuleShape)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Theme.type.label, color = if (color == Color.Unspecified) Theme.colors.accent else color, maxLines = 1)
    }
}

@Composable
private fun LiquidButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: ImageVector?,
    enabled: Boolean,
    height: Dp,
    tint: Color,
    contentColor: Color,
    elevated: Boolean = true,
    busy: Boolean = false,
) {
    val liquid = rememberLiquid()
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            modifier = modifier
                .alpha(if (enabled || busy) 1f else 0.42f)
                .liquidTouch(liquid, enabled)
                .glass(CapsuleShape, liquid = liquid, tint = tint, elevated = elevated && enabled)
                .clickable(interactionSource = null, indication = null, enabled && !busy, role = Role.Button, onClick = onClick)
                .defaultMinSize(minHeight = height)
                .padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) { ButtonContent(text, icon, busy) }
    }
}

@Composable
private fun RowScope.ButtonContent(text: String, icon: ImageVector?, busy: Boolean) {
    if (busy) WorkingDrop(color = LocalContentColor.current) else if (icon != null) Glyph(icon, size = 20.dp)
    Text(text, style = Theme.type.label, maxLines = 2, align = TextAlign.Center)
}

/** Schalter mit gläsernem Knopf. Er lässt sich tippen und ziehen. */
@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier) {
    val colors = Theme.colors
    val haptics = rememberHaptics()
    val droplet = rememberDroplet(if (checked) 1f else 0f, pace = 9f)
    val current by rememberUpdatedState(checked)
    val change by rememberUpdatedState(onChange)
    LaunchedEffect(checked, droplet) { droplet.settle(if (checked) 1f else 0f) }
    val surface = rememberLayerBackdrop()
    val off = colors.inkSoft.copy(alpha = 0.34f)
    Box(
        modifier = modifier
            .toggleable(checked, interactionSource = null, indication = null, role = Role.Switch) {
                haptics.confirm()
                onChange(it)
            }
            .pointerInput(droplet) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    droplet.grab()
                    try {
                        val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { event, _ -> event.consume() }
                            ?: return@awaitEachGesture
                        val start = droplet.position - (slop.position.x - down.position.x) / SWITCH_TRAVEL.toPx()
                        horizontalDrag(slop.id) { event ->
                            event.consume()
                            droplet.drag((start + (event.position.x - down.position.x) / SWITCH_TRAVEL.toPx()).coerceIn(0f, 1f))
                        }
                        val on = droplet.target > 0.5f
                        droplet.settle(if (on) 1f else 0f)
                        if (on != current) {
                            haptics.confirm()
                            change(on)
                        }
                    } finally {
                        droplet.letGo()
                    }
                }
            }
            .semantics { contentDescription = label }
            .size(64.dp, 48.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.size(64.dp, 28.dp)
                .beneath(droplet, 38.dp, 24.dp, SWITCH_GROW_X, SWITCH_GROW_Y) {
                    Offset((21.dp + SWITCH_TRAVEL * droplet.position).toPx(), 14.dp.toPx())
                }
                .layerBackdrop(surface).clip(CapsuleShape)
                .drawBehind { drawRect(androidx.compose.ui.graphics.lerp(off, colors.accent, droplet.position.coerceIn(0f, 1f))) },
        )
        DropletBody(
            droplet, surface, CapsuleShape, Color.White, SWITCH_GROW_X, SWITCH_GROW_Y,
            Modifier.offset { IntOffset((2.dp + SWITCH_TRAVEL * droplet.position).roundToPx(), 0) }.size(38.dp, 24.dp),
        )
    }
}

private val SWITCH_TRAVEL = 22.dp

/** Angefasst wächst der Knopf auf gut 57 mal 38 dp und ragt damit klar über die Spur hinaus. */
private const val SWITCH_GROW_X = 0.5f
private const val SWITCH_GROW_Y = 0.58f

/**
 * Regler, der das Material sofort verändert. Rastet an [snap] mit einem Tick ein.
 * [valueText] erscheint rechts über der Spur und wird vorgelesen.
 */
@Composable
fun Slider(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    valueText: String,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    snap: Float? = null,
    trackBrush: Brush? = null,
    onDone: () -> Unit = {},
) {
    val colors = Theme.colors
    val haptics = rememberHaptics()
    val span = range.endInclusive - range.start
    val currentChange by rememberUpdatedState(onChange)
    val currentDone by rememberUpdatedState(onDone)
    val currentValue by rememberUpdatedState(value)
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)
    // Der Griff folgt dem Wert federnd. Aus dem Tempo entsteht seine Dehnung.
    val droplet = rememberDroplet(fraction, pace = 4f)
    LaunchedEffect(fraction, droplet) { droplet.drag(fraction) }
    val surface = rememberLayerBackdrop()

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(label, style = Theme.type.label)
            Text(valueText, style = Theme.type.label, color = colors.inkSoft)
        }
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = valueText
                    progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                    setProgress { target ->
                        onChange(target.coerceIn(range))
                        onDone()
                        true
                    }
                }
                .pointerInput(range, snap) {
                    val inset = THUMB_WIDTH.toPx() / 2f
                    fun at(x: Float): Float {
                        val fraction = ((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f)
                        val raw = range.start + span * fraction
                        return if (snap != null && abs(raw - snap) < span * 0.025f) snap else raw
                    }

                    fun move(x: Float) {
                        val next = at(x)
                        if (next == currentValue) return
                        if (next == snap || next == range.start || next == range.endInclusive) haptics.tick()
                        currentChange(next)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        droplet.grab()
                        val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        if (slop == null) {
                            droplet.letGo()
                            // Ein Tippen auf die Spur setzt den Wert, vertikales Scrollen lässt ihn unverändert.
                            val moved = currentEvent.changes.any { abs(it.position.y - down.position.y) > viewConfiguration.touchSlop }
                            if (!moved) {
                                move(down.position.x)
                                currentDone()
                            }
                            return@awaitEachGesture
                        }
                        move(slop.position.x)
                        horizontalDrag(slop.id) { change ->
                            change.consume()
                            move(change.position.x)
                        }
                        droplet.letGo()
                        currentDone()
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val travel = maxWidth - THUMB_WIDTH
            Box(
                Modifier.fillMaxWidth()
                    .beneath(droplet, THUMB_WIDTH, 26.dp, THUMB_GROW_X, THUMB_GROW_Y) {
                        Offset((THUMB_WIDTH / 2 + travel * droplet.position).toPx(), 22.dp.toPx())
                    }
                    .layerBackdrop(surface).padding(vertical = 18.dp).height(8.dp).clip(CapsuleShape).drawBehind {
                    if (trackBrush != null) {
                        drawRect(trackBrush)
                    } else {
                        drawRect(colors.well)
                        val inset = THUMB_WIDTH.toPx() / 2f
                        fun x(v: Float) = inset + (size.width - 2 * inset) * v
                        // Regler mit Mitte füllen von der Mitte aus.
                        val origin = if (snap != null && snap > range.start) x((snap - range.start) / span) else 0f
                        val end = x(droplet.position)
                        drawRoundRect(
                            color = colors.accent,
                            topLeft = Offset(minOf(origin, end), 0f),
                            size = Size(abs(end - origin), size.height),
                            cornerRadius = CornerRadius(size.height / 2f),
                        )
                    }
                },
            )
            DropletBody(
                droplet, surface, CapsuleShape, if (colors.isDark) Color(0xFFF2F8F5) else Color.White, THUMB_GROW_X, THUMB_GROW_Y,
                Modifier.offset { IntOffset((travel.toPx() * droplet.position).roundToInt(), 0) }.size(THUMB_WIDTH, 26.dp),
            )
        }
    }
}

private val THUMB_WIDTH = 38.dp
private const val THUMB_GROW_X = 0.42f
private const val THUMB_GROW_Y = 0.5f

/** Auswahl aus zwei bis vier kurzen Werten. Der Tropfen lässt sich ziehen. */
@Composable
fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Theme.colors
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val shape = RoundedCornerShape(23.dp)
    LiquidTrack(
        count = options.size,
        selected = index,
        onSelect = { onSelect(options[it].first) },
        dropletShape = RoundedCornerShape(19.dp),
        dropletColor = if (colors.isDark) Color(0xFF34463E) else Color.White,
        role = Role.RadioButton,
        inset = 4.dp,
        modifier = modifier.fillMaxWidth().height(46.dp),
        base = rememberCanvasBackdrop { drawRect(colors.well) },
        growX = 0.16f,
        growY = 0.42f,
        track = { Box(Modifier.matchParentSize().clip(shape).background(colors.well)) },
    ) { position, active ->
        Text(
            options[position].second,
            style = Theme.type.caption.copy(fontWeight = Theme.type.label.fontWeight),
            color = if (active) colors.ink else colors.inkSoft,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minHeight: Dp = 52.dp,
    style: TextStyle = Theme.type.body,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    shape: CornerBasedShape = RoundedCornerShape(16.dp),
    trailing: @Composable (() -> Unit)? = null,
) {
    val colors = Theme.colors
    var focused by remember { mutableStateOf(false) }
    val border by animateColorAsState(if (focused) colors.accent else Color.Transparent, label = "border")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.well)
            .border(1.5.dp, border, shape)
            .defaultMinSize(minHeight = minHeight)
            .padding(PaddingValues(start = 16.dp, end = if (trailing == null) 16.dp else 4.dp)),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
            if (value.isEmpty()) Text(placeholder, style = style, color = colors.inkSoft.copy(alpha = 0.8f))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
                    .onFocusChanged { focused = it.isFocused },
                textStyle = style.merge(color = colors.ink),
                singleLine = singleLine,
                keyboardOptions = keyboard,
                visualTransformation = transformation,
                cursorBrush = SolidColor(colors.accent),
            )
        }
        trailing?.invoke()
    }
}


/** Eine Aktion in einer [GlassGroup]. */
class GlassAction(val icon: ImageVector, val label: String, val active: Boolean = false, val onClick: () -> Unit)

/** Zusammengehörige Aktionen teilen sich eine Glasfläche. Ändert sich ein Symbol, löst das neue das alte weich ab. */
@Composable
fun GlassGroup(actions: List<GlassAction>, modifier: Modifier = Modifier) {
    val liquid = rememberLiquid(appear = true)
    Row(modifier.liquidTouch(liquid).glass(CapsuleShape, liquid = liquid).padding(horizontal = 4.dp)) {
        actions.forEach { action ->
            Box(
                Modifier
                    .size(46.dp, 48.dp)
                    .clip(CapsuleShape)
                    .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = action.onClick),
                contentAlignment = Alignment.Center,
            ) {
                val spec = motionSpec(Motion.liquid<Float>())
                AnimatedContent(
                    action.icon,
                    transitionSpec = { (scaleIn(spec, 0.5f) + fadeIn(spec)) togetherWith (scaleOut(spec, 0.5f) + fadeOut(spec)) },
                    label = "symbol",
                ) { icon -> Glyph(icon, label = action.label, color = if (action.active) Theme.colors.accent else Theme.colors.ink) }
            }
        }
    }
}

/** Stellt einen Betrag in Schritten ein. */
@Composable
fun Stepper(
    text: String,
    onDecrease: (() -> Unit)?,
    onIncrease: (() -> Unit)?,
    decreaseLabel: String,
    increaseLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = Theme.colors
    val haptics = rememberHaptics()
    val liquid = rememberLiquid()

    @Composable
    fun Step(symbol: String, label: String, action: (() -> Unit)?) = Box(
        Modifier
            .size(48.dp, 44.dp)
            .clickable(enabled = action != null, role = Role.Button, onClickLabel = label) {
                haptics.tick()
                action?.invoke()
            }
            .semantics { contentDescription = label }
            .alpha(if (action != null) 1f else 0.35f),
        contentAlignment = Alignment.Center,
    ) { Text(symbol, style = Theme.type.title) }

    Row(
        modifier.liquidTouch(liquid).glass(CapsuleShape, liquid = liquid, tint = colors.well, elevated = false),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Step("−", decreaseLabel, onDecrease)
        Text(text, style = Theme.type.label, modifier = Modifier.defaultMinSize(minWidth = 64.dp), align = TextAlign.Center)
        Step("+", increaseLabel, onIncrease)
    }
}

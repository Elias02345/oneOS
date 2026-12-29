package app.oneos.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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

/** Hauptaktion einer Ansicht. Pro Ansicht höchstens eine. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = Theme.colors
    ButtonFrame(onClick, modifier, enabled, 54.dp, background = Modifier.background(colors.accent), colors.onAccent) {
        ButtonContent(text, icon)
    }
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
    ButtonFrame(onClick, modifier, enabled, 48.dp, background = Modifier.background(colors.ink.copy(alpha = 0.08f)), content) {
        ButtonContent(text, icon)
    }
}

/** Schwebende Aktion über Bildern. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    CompositionLocalProvider(LocalContentColor provides Theme.colors.ink) {
        Row(
            modifier = modifier
                .pressScale(source)
                .glass(CapsuleShape)
                .clickable(source, LocalIndication.current, enabled, role = Role.Button, onClick = onClick)
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 20.dp)
                .alpha(if (enabled) 1f else 0.45f),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) { ButtonContent(text, icon) }
    }
}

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
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressScale(source, 0.92f)
            .size(size)
            .glass(CapsuleShape)
            .clickable(source, LocalIndication.current, enabled, role = Role.Button, onClick = onClick),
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
            .clip(CapsuleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Theme.type.label, color = if (color == Color.Unspecified) Theme.colors.accent else color, maxLines = 1)
    }
}

@Composable
private fun ButtonFrame(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    height: Dp,
    background: Modifier,
    contentColor: Color,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            modifier = modifier
                .pressScale(source)
                .alpha(if (enabled) 1f else 0.42f)
                .clip(CapsuleShape)
                .then(background)
                .clickable(source, LocalIndication.current, enabled, role = Role.Button, onClick = onClick)
                .defaultMinSize(minHeight = height)
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun RowScope.ButtonContent(text: String, icon: ImageVector?) {
    if (icon != null) Glyph(icon, size = 20.dp)
    Text(text, style = Theme.type.label, maxLines = 2, align = TextAlign.Center)
}

@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier) {
    val colors = Theme.colors
    val haptics = rememberHaptics()
    val track by animateColorAsState(if (checked) colors.accent else colors.inkSoft.copy(alpha = 0.34f), label = "track")
    val position by animateDpAsState(if (checked) 22.dp else 2.dp, motionSpec(Motion.settle()), label = "knob")
    Box(
        modifier = modifier
            .toggleable(checked, interactionSource = null, indication = null, role = Role.Switch) {
                haptics.confirm()
                onChange(it)
            }
            .semantics { contentDescription = label }
            .size(52.dp, 48.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.size(52.dp, 32.dp).clip(CapsuleShape).background(track), Alignment.CenterStart) {
            Box(
                Modifier
                    .offset { IntOffset(position.roundToPx(), 0) }
                    .size(28.dp)
                    .dropShadow(CapsuleShape, Shadow(radius = 5.dp, color = Color.Black, alpha = 0.2f))
                    .clip(CapsuleShape)
                    .background(if (colors.isDark && checked) colors.onAccent else Color.White),
            )
        }
    }
}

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
    var dragging by remember { mutableStateOf(false) }
    val grow by animateFloatAsState(if (dragging) 1f else 0f, motionSpec(Motion.settle()), label = "thumb")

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
                        val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        if (slop == null) {
                            // Ein Tippen auf die Spur setzt den Wert, vertikales Scrollen lässt ihn unverändert.
                            val moved = currentEvent.changes.any { abs(it.position.y - down.position.y) > viewConfiguration.touchSlop }
                            if (!moved) {
                                move(down.position.x)
                                currentDone()
                            }
                            return@awaitEachGesture
                        }
                        dragging = true
                        move(slop.position.x)
                        horizontalDrag(slop.id) { change ->
                            change.consume()
                            move(change.position.x)
                        }
                        dragging = false
                        currentDone()
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val fraction = ((value - range.start) / span).coerceIn(0f, 1f)
            val travel = maxWidth - THUMB_WIDTH
            Box(
                Modifier.fillMaxWidth().height(8.dp).clip(CapsuleShape).drawBehind {
                    if (trackBrush != null) {
                        drawRect(trackBrush)
                    } else {
                        drawRect(colors.well)
                        val inset = THUMB_WIDTH.toPx() / 2f
                        fun x(v: Float) = inset + (size.width - 2 * inset) * v
                        // Regler mit Mitte füllen von der Mitte aus.
                        val origin = if (snap != null && snap > range.start) x((snap - range.start) / span) else 0f
                        val end = x(fraction)
                        drawRoundRect(
                            color = colors.accent,
                            topLeft = Offset(minOf(origin, end), 0f),
                            size = Size(abs(end - origin), size.height),
                            cornerRadius = CornerRadius(size.height / 2f),
                        )
                    }
                },
            )
            Box(
                Modifier
                    .offset { IntOffset((travel.toPx() * fraction).roundToInt(), 0) }
                    .graphicsLayer {
                        scaleX = 1f + 0.12f * grow
                        scaleY = 1f + 0.16f * grow
                    }
                    .size(THUMB_WIDTH, 26.dp)
                    .dropShadow(CapsuleShape, Shadow(radius = 8.dp, color = Color.Black, offset = DpOffset(0.dp, 2.dp), alpha = 0.22f))
                    .clip(CapsuleShape)
                    .background(if (colors.isDark) Color(0xFFF2F8F5) else Color.White),
            )
        }
    }
}

private val THUMB_WIDTH = 38.dp

/** Auswahl aus zwei bis vier kurzen Werten. */
@Composable
fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Theme.colors
    val haptics = rememberHaptics()
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val position = remember { Animatable(index.toFloat()) }
    val spec = motionSpec(Motion.settle<Float>())
    LaunchedEffect(index) { position.animateTo(index.toFloat(), spec) }
    BoxWithConstraints(
        modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(16.dp)).background(colors.well).padding(4.dp),
    ) {
        val cell = maxWidth / options.size
        Box(
            Modifier
                .offset { IntOffset((cell.toPx() * position.value).roundToInt(), 0) }
                .width(cell)
                .fillMaxHeight()
                .dropShadow(RoundedCornerShape(12.dp), Shadow(radius = 5.dp, color = Color.Black, alpha = 0.10f))
                .clip(RoundedCornerShape(12.dp))
                .background(if (colors.isDark) Color(0xFF34463E) else Color.White),
        )
        Row(Modifier.selectableGroup()) {
            options.forEach { (value, label) ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(value == selected, interactionSource = null, indication = null, role = Role.RadioButton) {
                            haptics.select()
                            onSelect(value)
                        }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = Theme.type.caption.copy(fontWeight = Theme.type.label.fontWeight),
                        color = if (value == selected) colors.ink else colors.inkSoft,
                        maxLines = 1,
                    )
                }
            }
        }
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

/** Zusammengehörige Aktionen teilen sich eine Glasfläche. */
@Composable
fun GlassGroup(actions: List<GlassAction>, modifier: Modifier = Modifier) {
    Row(modifier.glass(CapsuleShape).padding(horizontal = 4.dp)) {
        actions.forEach { action ->
            Box(
                Modifier
                    .size(46.dp, 48.dp)
                    .clip(CapsuleShape)
                    .clickable(role = Role.Button, onClick = action.onClick),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(action.icon, label = action.label, color = if (action.active) Theme.colors.accent else Theme.colors.ink)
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

    Row(modifier.clip(CapsuleShape).background(colors.well), verticalAlignment = Alignment.CenterVertically) {
        Step("−", decreaseLabel, onDecrease)
        Text(text, style = Theme.type.label, modifier = Modifier.defaultMinSize(minWidth = 64.dp), align = TextAlign.Center)
        Step("+", increaseLabel, onIncrease)
    }
}

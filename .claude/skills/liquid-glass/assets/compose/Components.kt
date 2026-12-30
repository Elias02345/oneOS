package liquidglass

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** Knopf aus Glas. Mit [tint] wird er zur getönten Hauptaktion, ohne bleibt er klar und gehört ins Overlay. */
@Composable
fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    enabled: Boolean = true,
    minHeight: Dp = 50.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val liquid = rememberLiquid()
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.42f)
            .liquidTouch(liquid, enabled)
            .glass(CapsuleShape, liquid = liquid, tint = tint)
            .clickable(interactionSource = null, indication = null, enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = minHeight, minWidth = minHeight)
            .padding(horizontal = 20.dp),
        Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
        content,
    )
}

/** Schwebende Leiste mit Tropfen. [item] zeichnet jeden Eintrag zweimal: in Ruhefarbe und, mit active, in der Farbe der Auswahl. */
@Composable
fun LiquidTabBar(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemWidth: Dp = 98.dp,
    item: @Composable (index: Int, active: Boolean) -> Unit,
) {
    val colors = LocalGlassColors.current
    val liquid = rememberLiquid()
    val surface = rememberLayerBackdrop()
    // Deckendes Glas lässt sich nicht aufnehmen, der Tropfen steht dann auf derselben Farbe.
    val solid = rememberCanvasBackdrop { drawRect(colors.glassSolid) }
    LiquidTrack(
        count, selected, onSelect,
        dropletShape = CapsuleShape,
        dropletColor = Color.White.copy(alpha = if (colors.isDark) 0.07f else 0.30f),
        role = Role.Tab,
        inset = 5.dp,
        modifier = modifier.height(64.dp).width(itemWidth * count + 10.dp).liquidTouch(liquid),
        base = if (LocalGlass.current.mode == GlassMode.SOLID) solid else surface,
        growX = 0.34f,
        growY = 0.44f,
        solidBody = true,
        track = { Box(Modifier.matchParentSize().glass(CapsuleShape, GlassWeight.BAR, liquid, export = surface)) },
        item = item,
    )
}

/** Umschalter im ruhigen Inhalt. */
@Composable
fun LiquidSegments(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    raisedColor: Color = if (LocalGlassColors.current.isDark) Color(0xFF3A464A) else Color.White,
    item: @Composable (index: Int, active: Boolean) -> Unit,
) {
    val well = LocalGlassColors.current.well
    LiquidTrack(
        count, selected, onSelect,
        dropletShape = RoundedCornerShape(19.dp),
        dropletColor = raisedColor,
        role = Role.RadioButton,
        inset = 4.dp,
        modifier = modifier.fillMaxWidth().height(46.dp),
        base = rememberCanvasBackdrop { drawRect(well) },
        growX = 0.16f,
        growY = 0.42f,
        track = { Box(Modifier.matchParentSize().clip(RoundedCornerShape(23.dp)).drawBehind { drawRect(well) }) },
        item = item,
    )
}

/** Schalter mit gläsernem Knopf. Er lässt sich tippen und ziehen. */
@Composable
fun LiquidSwitch(checked: Boolean, onChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier) {
    val colors = LocalGlassColors.current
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
                .drawBehind { drawRect(lerp(off, colors.accent, droplet.position.coerceIn(0f, 1f))) },
        )
        Box(
            Modifier
                .offset { IntOffset((2.dp + SWITCH_TRAVEL * droplet.position).roundToPx(), 0) }
                .size(38.dp, 24.dp)
                .droplet(droplet, surface, CapsuleShape, Color.White, SWITCH_GROW_X, SWITCH_GROW_Y),
        )
    }
}

private val SWITCH_TRAVEL = 22.dp

/** Angefasst wächst der Knopf auf gut 57 mal 38 dp und ragt damit klar über die Spur hinaus. */
private const val SWITCH_GROW_X = 0.5f
private const val SWITCH_GROW_Y = 0.58f


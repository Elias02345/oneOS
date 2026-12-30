package liquidglass

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.shadow.Shadow as RestShadow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Bewegliches Stück Glas auf einer Spur. Angefasst oder unterwegs wird es zur klaren Linse und dehnt sich mit dem Tempo. */
@Stable
internal class Droplet(
    initial: Float,
    private val scope: CoroutineScope,
    private val calm: Boolean,
    /** Tempo in Spur-Einheiten je Sekunde, bei dem die Dehnung voll ist. */
    private val pace: Float,
) {
    private val travel = Animatable(initial)
    private val hold = Animatable(0f)

    val position: Float get() = travel.value
    val target: Float get() = travel.targetValue

    /** 0 in Ruhe, 1 angefasst. Auch unterwegs hebt sich das Glas ein Stück ab. */
    val lift: Float get() = if (calm) 0f else maxOf(hold.value, (abs(travel.value - travel.targetValue) * 1.6f).coerceAtMost(0.85f))

    /** Ob gerade eine Linse zu sehen ist. In Ruhe zeigt eine einfache Fläche dasselbe und kostet fast nichts. */
    val awake: Boolean get() = lift > 0.004f || stretch > 0.004f

    /** Dehnung in Bewegungsrichtung, 0 bis 1. */
    val stretch: Float get() = if (calm) 0f else (abs(travel.velocity) / pace).coerceAtMost(1f)

    fun grab() {
        scope.launch { hold.animateTo(1f, Motion.swell()) }
    }

    fun letGo() {
        scope.launch { hold.animateTo(0f, Motion.liquid()) }
    }

    /** Folgt dem Finger mit etwas Trägheit, daraus entsteht die Dehnung. */
    fun drag(to: Float) {
        scope.launch { if (calm) travel.snapTo(to) else travel.animateTo(to, Motion.follow()) }
    }

    fun settle(at: Float) {
        scope.launch { if (calm) travel.snapTo(at) else travel.animateTo(at, Motion.liquid()) }
    }

    fun widen(growX: Float) = 1f + growX * lift + 0.22f * stretch

    fun heighten(growY: Float) = 1f + growY * lift - 0.16f * stretch

    fun GraphicsLayerScope.deform(growX: Float, growY: Float) {
        scaleX = widen(growX)
        scaleY = heighten(growY)
    }
}

@Composable
internal fun rememberDroplet(initial: Float, pace: Float = 14f): Droplet {
    val scope = rememberCoroutineScope()
    val calm = reducedMotion
    return remember(scope, calm) { Droplet(initial, scope, calm, pace) }
}

/**
 * Der Tropfen selbst. [backdrop] ist, was durch ihn zu sehen ist, [rest] seine Farbe in Ruhe.
 *
 * In Ruhe liegt nur eine Fläche mit Schatten da. Erst angefasst oder unterwegs übernimmt die Linse, denn nur dann sieht man
 * sie. Beide sind immer aufgebaut und wechseln beim Zeichnen, deshalb beginnt die Bewegung ohne Verzögerung.
 */
@Composable
internal fun DropletBody(
    droplet: Droplet,
    backdrop: Backdrop,
    shape: CornerBasedShape,
    rest: Color,
    growX: Float,
    growY: Float,
    modifier: Modifier = Modifier,
    /** [rest] liegt schon in [backdrop], etwa weil darüber noch Schrift kommt, die nicht verblassen soll. */
    colored: Boolean = false,
) {
    val dark = LocalGlassColors.current.isDark
    val refractive = LocalGlass.current.mode == GlassMode.REFRACTIVE
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .drawWithContent { if (!droplet.awake) drawContent() }
                .restShadow(shape, dark)
                .background(rest, shape),
        )
        Box(
            Modifier
                .matchParentSize()
                .drawWithContent { if (droplet.awake) drawContent() }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        val lift = droplet.lift
                        if (!refractive || lift <= 0f) return@drawBackdrop
                        optics(
                            bevel = (size.minDimension * 0.38f).toDp(),
                            depth = -8.dp * lift,
                            tone = LENS,
                            zoom = 1f + 0.08f * lift,
                            spread = 0.22f,
                        )
                    },
                    highlight = null,
                    shadow = {
                        val lift = droplet.lift
                        Shadow(
                            radius = 6.dp + 8.dp * lift,
                            offset = DpOffset(0.dp, 2.dp + 3.dp * lift),
                            color = Color.Black.copy(alpha = if (dark) 0.42f else 0.20f + 0.10f * lift),
                        )
                    },
                    layerBlock = { with(droplet) { deform(growX, growY) } },
                    onDrawSurface = {
                        // Auf dunklem, ruhigem Grund gibt es kaum etwas zu brechen. Ein Hauch Farbe hält die Linse dort sichtbar.
                        if (!colored) drawRect(rest, alpha = 1f - (if (dark) 0.88f else 1f) * droplet.lift.coerceIn(0f, 1f))
                    },
                ),
        )
    }
}

/** Schatten nur neben der Form. Unter der durchsichtigen Fläche würde er sie grau färben. */
private fun Modifier.restShadow(shape: CornerBasedShape, dark: Boolean) = drawWithCache {
    val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val shadow = obtainShadowContext().createDropShadowPainter(
        shape,
        RestShadow(radius = 9.dp, color = Color.Black, offset = DpOffset(0.dp, 2.dp), alpha = if (dark) 0.42f else 0.20f),
    )
    onDrawBehind { clipPath(outline, ClipOp.Difference) { with(shadow) { draw(size) } } }
}

/** Der Rand des Tropfens zeigt seine Umgebung schon durch die Brechung, eine Spiegelung käme doppelt. */
private val LENS = GlassTone(mirror = 0f)

/**
 * Spart die Stelle unter einem Tropfen aus. Er zeigt den Untergrund selbst und verformt, darunter darf er nicht noch einmal
 * liegen. [center] ist die Mitte des Tropfens, [width] und [height] seine Größe in Ruhe.
 */
internal fun Modifier.beneath(droplet: Droplet, width: Dp, height: Dp, growX: Float, growY: Float, center: Density.() -> Offset) =
    graphicsLayer { compositingStrategy = if (droplet.awake) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
        drawContent()
        if (!droplet.awake) return@drawWithContent
        val hole = Size(width.toPx() * droplet.widen(growX), height.toPx() * droplet.heighten(growY))
        drawRoundRect(
            Color.Black,
            topLeft = center() - Offset(hole.width / 2, hole.height / 2),
            size = hole,
            cornerRadius = CornerRadius(hole.minDimension / 2),
            blendMode = BlendMode.Clear,
        )
    }

/**
 * Auswahl mit wanderndem Tropfen, Grundlage für Tab-Leiste und Umschalter. Tippen wählt, Ziehen nimmt den Tropfen mit.
 *
 * Die Einträge gibt es zweimal, in Ruhefarbe und in der Farbe der Auswahl. In Ruhe ist von beiden je nach Auswahl eine
 * sichtbar. In Bewegung zeigt nur der Tropfen die zweite, deshalb färbt sich der Inhalt genau dort um, wo er gerade ist.
 */
@Composable
internal fun LiquidTrack(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    dropletShape: CornerBasedShape,
    dropletColor: Color,
    role: Role,
    inset: Dp,
    modifier: Modifier = Modifier,
    /** Untergrund der Spur, wie er durch den Tropfen erscheint. */
    base: Backdrop,
    growX: Float,
    growY: Float,
    track: @Composable BoxScope.() -> Unit,
    item: @Composable (index: Int, active: Boolean) -> Unit,
) {
    val haptics = rememberHaptics()
    val droplet = rememberDroplet(selected.toFloat())
    val choose by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selected)
    LaunchedEffect(selected, droplet) { droplet.settle(selected.toFloat()) }
    val chosen = rememberLayerBackdrop()
    // Angehoben verliert der Tropfen seine Farbe und wird zur klaren Linse.
    // Die Farbe reicht nach allen Seiten hinaus, denn der Rand der Linse sieht auch, was neben dem Tropfen liegt.
    val fill = rememberCanvasBackdrop {
        val beyond = 40.dp.toPx()
        drawRect(
            dropletColor,
            topLeft = Offset(-beyond, -beyond),
            size = Size(size.width + 2 * beyond, size.height + 2 * beyond),
            alpha = 1f - 0.90f * droplet.lift.coerceIn(0f, 1f),
        )
    }
    // Die Seite gehört dazu: Ihre Farben spiegeln sich im Rand des Tropfens, auch wenn er über die Spur hinausragt.
    val page = LocalGlass.current.backdrop ?: emptyBackdrop()
    val scene = rememberCombinedBackdrop(page, base, fill, chosen)

    BoxWithConstraints(
        modifier.pointerInput(count, droplet) {
            fun cell() = (size.width - 2 * inset.toPx()) / count
            fun at(x: Float) = ((x - inset.toPx()) / cell() - 0.5f).coerceIn(0f, count - 1f)
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val onDroplet = abs(at(down.position.x) - droplet.position) < 0.6f
                if (onDroplet) droplet.grab()
                try {
                    val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                    droplet.grab()
                    var last = droplet.target.roundToInt()
                    fun follow(x: Float) {
                        droplet.drag(at(x))
                        val next = at(x).roundToInt()
                        if (next != last) haptics.select()
                        last = next
                    }
                    follow(slop.position.x)
                    horizontalDrag(slop.id) { change ->
                        change.consume()
                        follow(change.position.x)
                    }
                    droplet.settle(last.toFloat())
                    if (last != current) choose(last)
                } finally {
                    droplet.letGo()
                }
            }
        },
    ) {
        track()
        val cell = (maxWidth - inset * 2) / count
        val place = Modifier
            .padding(inset)
            .offset { IntOffset((cell.toPx() * droplet.position).roundToInt(), 0) }
            .width(cell)
            .fillMaxHeight()
        // Wie viel von einem Eintrag in der Farbe der Auswahl erscheint. Entfernte blenden aus, sonst sähe man sie im Rand der Linse.
        fun near(index: Int) = ((1f + 0.25f * droplet.lift - abs(index - droplet.position)) * 4f).coerceIn(0f, 1f)
        Row(Modifier.fillMaxSize().padding(inset).selectableGroup(), Arrangement.Start) {
            repeat(count) { index ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().selectable(index == selected, interactionSource = null, indication = null, role = role) {
                        if (index != selected) haptics.select()
                        onSelect(index)
                    },
                    Alignment.Center,
                ) { Box(Modifier.drawWithContent { if (droplet.awake || index != droplet.position.roundToInt()) drawContent() }) { item(index, false) } }
            }
        }
        DropletBody(droplet, scene, dropletShape, dropletColor, growX, growY, place, colored = true)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (droplet.awake) 0f else 1f }.layerBackdrop(chosen).padding(inset).clearAndSetSemantics {}) {
            Row(Modifier.fillMaxSize()) {
                repeat(count) { index ->
                    Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer { alpha = near(index) }, Alignment.Center) { item(index, true) }
                }
            }
        }
    }
}

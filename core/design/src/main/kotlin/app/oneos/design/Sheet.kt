package app.oneos.design

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val SheetRadius = 34.dp

/** Zählt offene Blätter am unteren Rand, damit schwebende Leisten einer äußeren Ebene ihnen Platz machen. */
@Stable
class SheetTracker {
    internal var count by mutableIntStateOf(0)
    val isOpen: Boolean get() = count > 0
}

val LocalSheetTracker = staticCompositionLocalOf { SheetTracker() }

/**
 * Fläche aus klarem Glas, die aus dem berührten Element fließt und dessen Platz einnimmt. Oben Berührtes öffnet sich als
 * Feld in seiner Ecke, unten Berührtes als Blatt am unteren Rand. Die Ansicht dahinter bleibt unverändert sichtbar.
 * Schließt durch Tippen daneben, Ziehen zum Rand oder die Zurück-Geste und wird dabei wieder zum Element.
 * Gehört in das Overlay einer [GlassStage], damit das Glas den Inhalt darunter bricht.
 */
@Composable
fun BoxScope.Sheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    var present by remember { mutableStateOf(visible) }
    val origins = LocalOrigins.current
    val morph = remember { SheetMorph() }
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val calm = reducedMotion
    val window = LocalWindowInfo.current.containerSize.height

    LaunchedEffect(visible) {
        if (visible) {
            morph.leave(origins.take(), window)
            present = true
            morph.open(calm)
        } else if (present) {
            morph.close(calm)
            present = false
        }
    }
    DisposableEffect(morph) { onDispose { morph.leave(null) } }
    val tracker = LocalSheetTracker.current
    // Ein Feld oben lässt die Leiste unten stehen, nur ein Blatt braucht ihren Platz.
    val covers = visible && !morph.fromTop
    DisposableEffect(covers) {
        if (covers) tracker.count++
        onDispose { if (covers) tracker.count-- }
    }
    if (!present) return

    PredictiveBackHandler(enabled = visible) { progress ->
        try {
            progress.collect { morph.lean(it.progress) }
            dismiss()
        } catch (_: CancellationException) {
            scope.launch { morph.open(calm) }
        }
    }

    // Fängt das Tippen daneben ab. Bewusst ohne Abdunklung, das Glas trennt sich durch Brechung und Schatten.
    Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, enabled = visible, onClick = dismiss).clearAndSetSemantics {})

    val shape = remember(morph) { RoundedCornerShape(morph.corner) }
    val top = morph.fromTop
    Layout(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(8.dp)
            .onPlaced { morph.stage(it.positionInWindow()) },
        content = {
            Box(Modifier.graphicsLayer { alpha = morph.solidity }.glass(shape, GlassWeight.PANEL))
            Column(
                Modifier
                    .graphicsLayer { with(morph) { reveal() } }
                    // Tippen auf freie Stellen darf die Fläche nicht schließen.
                    .clickable(interactionSource = null, indication = null) {}
                    .draggable(
                        state = rememberDraggableState { delta -> scope.launch { morph.drag(delta) } },
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> if (morph.isThrown(velocity)) dismiss() else morph.settle(velocity, calm) },
                    )
                    .semantics { paneTitle = title },
            ) {
                if (!top) {
                    Box(Modifier.fillMaxWidth().padding(top = 9.dp), Alignment.Center) {
                        Box(Modifier.size(38.dp, 5.dp).clip(CapsuleShape).background(Theme.colors.ink.copy(alpha = 0.22f)))
                    }
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = if (top) 20.dp else 16.dp, bottom = 22.dp),
                ) {
                    Text(title, style = if (top) Theme.type.headline else Theme.type.title)
                    OnGlass { content() }
                }
            }
        },
    ) { (glass, body), constraints ->
        val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val width = morph.width(area, this).roundToInt()
        val inside = body.measure(Constraints(width, width, 0, (area.height * 0.92f).roundToInt()))
        val target = morph.aim(Size(inside.width.toFloat(), inside.height.toFloat()), area)
        val now = morph.rect(this)
        val pane = glass.measure(Constraints.fixed(now.width.roundToInt().coerceAtLeast(1), now.height.roundToInt().coerceAtLeast(1)))
        layout(constraints.maxWidth, constraints.maxHeight) {
            pane.place(now.left.roundToInt(), now.top.roundToInt())
            inside.place(target.left.roundToInt(), target.top.roundToInt())
        }
    }
}

/** Weg einer Fläche zwischen Ursprung und Platz. Breite und Lage eilen voraus, die Höhe schwingt nach. */
@Stable
private class SheetMorph {
    private val flow = Animatable(0f)
    private val swell = Animatable(0f)
    private val pull = Animatable(0f)
    private var origin by mutableStateOf<Origin?>(null)

    /** Lage der Bühne im Fenster und der Platz, den die offene Fläche darin einnimmt. */
    private var stage by mutableStateOf(Offset.Unspecified)
    private var target by mutableStateOf(Rect.Zero)
    private var height = 0f

    /** Oben Berührtes bleibt oben. */
    var fromTop by mutableStateOf(false)
        private set

    /** Am Ursprung lösen sich Glas und Element weich ab. Vor dem ersten Platzieren ist noch nichts zu sehen. */
    val solidity: Float get() = if (stage == Offset.Unspecified) 0f else if (origin == null) 1f else (flow.value * 9f).coerceIn(0f, 1f)

    val corner = object : CornerSize {
        override fun toPx(shapeSize: Size, density: Density): Float = radius(density)
    }

    private fun radius(density: Density): Float {
        val final = with(density) { SheetRadius.toPx() }
        val source = origin ?: return final
        val bounds = source.bounds() ?: return final
        return lerp(source.corner(bounds.size, density), final, flow.value.coerceIn(0f, 1f))
    }

    fun stage(at: Offset) {
        stage = at
    }

    fun leave(from: Origin?, window: Int = 0) {
        origin?.lent = 0f
        origin = from
        if (from == null) return
        val bounds = from.bounds() ?: return
        fromTop = bounds.center.y < window * 0.45f
    }

    /** Aus einem kleinen Element wird ein handliches Feld, aus einer Leiste ein Blatt über die volle Breite. */
    fun width(area: Size, density: Density): Float {
        height = area.height
        val limit = with(density) { (if (fromTop) 328.dp else 560.dp).toPx() }
        return area.width.coerceAtMost(limit)
    }

    fun aim(full: Size, area: Size): Rect {
        val source = source()
        val left = when {
            source == null || !fromTop -> (area.width - full.width) / 2
            source.center.x > area.width / 2 -> source.right.coerceAtMost(area.width) - full.width
            else -> source.left.coerceAtLeast(0f)
        }.coerceIn(0f, (area.width - full.width).coerceAtLeast(0f))
        val top = if (fromTop && source != null) source.top.coerceIn(0f, (area.height - full.height).coerceAtLeast(0f)) else area.height - full.height
        val next = Rect(Offset(left, top), full)
        if (next != target) target = next
        return next
    }

    private fun source(): Rect? = if (stage == Offset.Unspecified) null else origin?.bounds()?.translate(-stage.x, -stage.y)

    suspend fun open(calm: Boolean) = coroutineScope {
        if (calm) {
            flow.snapTo(1f)
            swell.snapTo(1f)
            pull.snapTo(0f)
            lend()
            return@coroutineScope
        }
        launch { flow.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 340f)) { lend() } }
        launch { swell.animateTo(1f, spring(dampingRatio = 0.66f, stiffness = 250f)) }
        launch { pull.animateTo(0f, Motion.liquid()) }
    }

    suspend fun close(calm: Boolean) {
        if (!calm) {
            coroutineScope {
                launch { flow.animateTo(0f, spring(dampingRatio = 0.92f, stiffness = 400f)) { lend() } }
                launch { swell.animateTo(0f, spring(dampingRatio = 0.90f, stiffness = 480f)) }
                launch { pull.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f)) }
            }
        }
        flow.snapTo(0f)
        swell.snapTo(0f)
        pull.snapTo(0f)
        leave(null)
    }

    private fun lend() {
        origin?.lent = (flow.value * 6f).coerceIn(0f, 1f)
    }

    /** Zurück-Geste: Die Fläche strebt schon ein Stück zu ihrem Ursprung. */
    suspend fun lean(progress: Float) {
        flow.snapTo(1f - 0.16f * progress)
        swell.snapTo(1f - 0.22f * progress)
    }

    /** Positiv heißt immer: zum Rand, an dem die Fläche hängt. */
    private val outward get() = if (fromTop) -1f else 1f

    suspend fun drag(delta: Float) {
        val out = delta * outward
        val resistance = if (pull.value <= 0f && out < 0) 0.2f else 1f
        pull.snapTo((pull.value + out * resistance).coerceAtLeast(-0.06f * target.height))
    }

    fun isThrown(velocity: Float) = pull.value > 0.28f * target.height || velocity * outward > 1400f

    suspend fun settle(velocity: Float, calm: Boolean) {
        if (calm) pull.snapTo(0f) else pull.animateTo(0f, Motion.liquid(), velocity * outward)
    }

    /** Aktuelle Lage des Glases auf der Bühne. */
    fun rect(density: Density): Rect {
        val source = source() ?: Rect(
            Offset(target.left + target.width * 0.05f, height + with(density) { 48.dp.toPx() }),
            Size(target.width * 0.90f, target.height),
        )
        val x = flow.value
        val center = lerp(source.center.x, target.center.x, x)
        val width = lerp(source.width, target.width, x)
        val tall = lerp(source.height, target.height, swell.value).coerceAtLeast(source.height * 0.8f)
        // Über den Anschlag gezogen dehnt sich das Glas, statt sich vom Rand zu lösen.
        val stretch = (-pull.value).coerceAtLeast(0f)
        val away = pull.value.coerceAtLeast(0f)
        return if (fromTop) {
            val top = lerp(source.top, target.top, x) - away
            Rect(center - width / 2, top, center + width / 2, top + tall + stretch)
        } else {
            val bottom = lerp(source.bottom, target.bottom, x) + away
            Rect(center - width / 2, bottom - tall - stretch, center + width / 2, bottom)
        }
    }

    /** Der Inhalt wächst mit dem Glas, erscheint aber erst, wenn Platz für ihn ist. */
    fun GraphicsLayerScope.reveal() {
        val now = rect(this)
        val scale = (now.width / size.width.coerceAtLeast(1f)).coerceIn(0.05f, 1.06f)
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = scale
        scaleY = scale
        translationX = now.left - target.left
        translationY = now.top - target.top
        alpha = if (stage == Offset.Unspecified) 0f else if (origin == null) 1f else ((flow.value - 0.30f) / 0.45f).coerceIn(0f, 1f)
        shape = CutShape(Size(now.width / scale, now.height / scale), radius(this) / scale)
        clip = true
    }
}

/** Ausschnitt oben links, unabhängig von der Größe des Elements. */
internal data class CutShape(private val area: Size, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(Rect(Offset.Zero, area), CornerRadius(radius.coerceIn(0f, area.minDimension / 2))))
}

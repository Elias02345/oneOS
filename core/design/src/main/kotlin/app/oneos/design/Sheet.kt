package app.oneos.design

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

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
    val refractive = LocalGlass.current.let { it.mode == GlassMode.REFRACTIVE && it.backdrop != null }
    val morph = remember(refractive) { SheetMorph(refractive) }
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

    val density = LocalDensity.current
    val shader = remember { if (refractive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) RuntimeShader(BEND) else null }
    val shape = remember(morph) { RoundedCornerShape(morph.corner) }
    val top = morph.fromTop
    Layout(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(8.dp)
            .onPlaced { morph.stage(it.positionInWindow()) },
        content = {
            Box(Modifier.graphicsLayer { alpha = morph.solidity }.glass(shape, GlassWeight.PANEL, haze = morph::haze))
            Box(
                Modifier.graphicsLayer { alpha = morph.fusing }.fusedGlass(GlassWeight.PANEL, morph::fuse, morph::haze) { morph.bodies(density) },
            )
            Column(
                Modifier
                    .graphicsLayer { with(morph) { reveal(shader) } }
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
    ) { (glass, fused, body), constraints ->
        val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val width = morph.width(area, this).roundToInt()
        val inside = body.measure(Constraints(width, width, 0, (area.height * 0.92f).roundToInt()))
        val target = morph.aim(Size(inside.width.toFloat(), inside.height.toFloat()), area)
        val now = morph.rect(this)
        val joined = morph.join(this)
        val drop = fused.measure(Constraints.fixed(joined.width.roundToInt().coerceAtLeast(1), joined.height.roundToInt().coerceAtLeast(1)))
        val pane = glass.measure(Constraints.fixed(now.width.roundToInt().coerceAtLeast(1), now.height.roundToInt().coerceAtLeast(1)))
        layout(constraints.maxWidth, constraints.maxHeight) {
            drop.place(joined.left.roundToInt(), joined.top.roundToInt())
            pane.place(now.left.roundToInt(), now.top.roundToInt())
            inside.place(target.left.roundToInt(), target.top.roundToInt())
        }
    }
}

/**
 * Weg einer Fläche zwischen Ursprung und Platz. Sie löst sich als klares Ei vom Knopf und fällt ein Stück von ihm weg, wächst mit
 * voll runden Enden, steigt dann an ihren Platz und bekommt erst dort ihre Ecken. Zurück wird sie zum Tropfen, bildet einen
 * Hals zum Knopf und geht in ihm auf. Breite und Lage eilen voraus, die Höhe schwingt nach.
 */
@Stable
private class SheetMorph(private val refractive: Boolean) {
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

    /** Fortschritt eines Abschnitts der Bewegung, weich von 0 nach 1. */
    private fun phase(from: Float, to: Float): Float {
        val t = ((flow.value - from) / (to - from)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Nahe am Ursprung übernimmt die verschmolzene Fassung. Vor dem ersten Platzieren ist noch nichts zu sehen. */
    val solidity: Float
        get() = when {
            stage == Offset.Unspecified -> 0f
            origin == null -> 1f
            refractive -> phase(0.40f, 0.52f)
            else -> phase(0f, 0.14f)
        }

    val fusing: Float get() = if (stage == Offset.Unspecified || origin == null || flow.value >= 0.53f || flow.value <= 0f) 0f else 1f

    fun haze(): Float = 0.12f + 0.88f * phase(0.24f, 0.92f)

    fun fuse(): Dp = 26.dp * (1f - phase(0.26f, 0.48f))

    val corner = object : CornerSize {
        override fun toPx(shapeSize: Size, density: Density): Float = radius(density)
    }

    private fun radius(density: Density): Float {
        val final = with(density) { SheetRadius.toPx() }
        if (origin?.bounds() == null) return final
        return lerp(rect(density).minDimension / 2, final, phase(0.56f, 0.98f))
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
        launch { flow.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 300f)) { lend() } }
        launch { swell.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f)) }
        launch { pull.animateTo(0f, Motion.liquid()) }
    }

    suspend fun close(calm: Boolean) {
        if (!calm) {
            coroutineScope {
                launch { flow.animateTo(0f, spring(dampingRatio = 1f, stiffness = 330f)) { lend() } }
                launch { swell.animateTo(0f, spring(dampingRatio = 1f, stiffness = 430f)) }
                launch { pull.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f)) }
            }
        }
        flow.snapTo(0f)
        swell.snapTo(0f)
        pull.snapTo(0f)
        leave(null)
    }

    private fun lend() {
        origin?.lent = phase(0f, 0.16f)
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
        val seed = if (origin == null) 1f else SEED
        val center = lerp(source.center.x, target.center.x, x)
        val width = lerp(source.width * seed, target.width, x).coerceAtLeast(1f)
        val tall = lerp(source.height * seed, target.height, swell.value).coerceAtLeast(source.height * seed * 0.8f)
        // Kurz nach dem Lösen fällt das Glas vom Knopf weg, erst danach nimmt es dessen Platz ein.
        val fall = if (origin == null) 0f else sin(PI.toFloat() * x.coerceIn(0f, 1f).pow(0.65f)) * source.height * 1.05f
        // Über den Anschlag gezogen dehnt sich das Glas, statt sich vom Rand zu lösen.
        val stretch = (-pull.value).coerceAtLeast(0f)
        val away = pull.value.coerceAtLeast(0f)
        return if (fromTop) {
            val top = lerp(source.center.y - source.height * seed / 2, target.top, x) + fall - away
            Rect(center - width / 2, top, center + width / 2, top + tall + stretch)
        } else {
            val bottom = lerp(source.center.y + source.height * seed / 2, target.bottom, x) - fall + away
            Rect(center - width / 2, bottom - tall - stretch, center + width / 2, bottom)
        }
    }

    /** Der Knopf zieht sich beim Öffnen zusammen und wächst beim Schließen dem Tropfen entgegen. */
    private fun button(): Rect {
        val source = source() ?: return Rect.Zero
        val size = 1f - phase(0.02f, 0.40f)
        return Rect(
            source.center.x - source.width / 2 * size, source.center.y - source.height / 2 * size,
            source.center.x + source.width / 2 * size, source.center.y + source.height / 2 * size,
        )
    }

    /** Bereich, der Feld und Knopf samt Hals umschließt. */
    fun join(density: Density): Rect {
        if (fusing == 0f) return Rect.Zero
        val margin = with(density) { 12.dp.toPx() }
        val pane = rect(density)
        val source = source() ?: return Rect.Zero
        return Rect(minOf(pane.left, source.left), minOf(pane.top, source.top), maxOf(pane.right, source.right), maxOf(pane.bottom, source.bottom))
            .inflate(margin)
    }

    fun bodies(density: Density): Pair<Blob, Blob> {
        val area = join(density)
        val pane = rect(density).translate(-area.left, -area.top)
        val knob = button().translate(-area.left, -area.top)
        val source = source() ?: Rect.Zero
        val share = knob.width / source.width.coerceAtLeast(1f)
        return Blob(pane, pane.minDimension / 2) to Blob(knob, (origin?.corner(source.size, density) ?: 0f) * share)
    }

    /**
     * Der Inhalt steht von Anfang an in seiner Größe an seinem Platz, nur unscharf. Das wachsende Glas gibt ihn frei und biegt ihn
     * dabei an seinem Rand.
     */
    fun GraphicsLayerScope.reveal(shader: RuntimeShader?) {
        val now = rect(this)
        val zoom = if (origin == null) 1f else 0.90f + 0.10f * phase(0.2f, 1f)
        transformOrigin = TransformOrigin(0.5f, 0f)
        scaleX = zoom
        scaleY = zoom
        translationX = now.center.x - target.center.x
        translationY = now.top - target.top
        if (stage == Offset.Unspecified) {
            alpha = 0f
            return
        }
        val area = Rect(Offset((size.width - now.width / zoom) / 2, 0f), Size(now.width / zoom, now.height / zoom))
        val round = radius(this) / zoom
        if (origin != null) {
            alpha = phase(0.24f, 0.72f)
            val soft = 14.dp.toPx() * (1f - phase(0.40f, 0.92f))
            val strength = 1f - phase(0.72f, 1f)
            val blurred = if (soft > 0.4f) BlurEffect(soft, soft, TileMode.Decal) else null
            renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null && strength > 0.01f) {
                val bent = RenderEffect.createRuntimeShaderEffect(shader.bend(area, round, 26.dp.toPx(), strength), "content")
                if (blurred == null) bent.asComposeRenderEffect() else RenderEffect.createChainEffect(bent, RenderEffect.createBlurEffect(soft, soft, Shader.TileMode.DECAL)).asComposeRenderEffect()
            } else {
                blurred
            }
        }
        shape = WindowShape(area, round)
        clip = true
    }

    private companion object {
        /** So groß löst sich das Glas vom Knopf, gemessen an ihm. */
        const val SEED = 0.72f
    }
}

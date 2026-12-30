package app.oneos.icons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.oneos.design.CapsuleShape
import app.oneos.design.Motion
import app.oneos.design.Theme
import app.oneos.design.molten
import app.oneos.design.reducedMotion
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val WAITING_ALPHA = 0.08f

private fun DrawScope.drawWaiting(color: Color) = drawRoundRect(color, cornerRadius = CornerRadius(size.width * 0.3f))

private fun DrawScope.drawFitted(image: ImageBitmap, alpha: Float = 1f) = drawImage(
    image = image,
    alpha = alpha,
    dstOffset = IntOffset.Zero,
    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
    filterQuality = FilterQuality.High,
)

/**
 * Zeichnet links von [splitX] das Original und rechts davon das neue Icon.
 * [splitX] ist eine Position im Fenster, damit eine Linie durch alle Icons zugleich läuft.
 * Fehlen beide Bilder, steht dort eine Platzhalterfläche.
 */
@Composable
fun WipeIcon(original: ImageBitmap?, restyled: ImageBitmap?, splitX: () -> Float, modifier: Modifier = Modifier) {
    var left by remember { mutableFloatStateOf(0f) }
    val waiting = Theme.colors.ink.copy(alpha = WAITING_ALPHA)
    Canvas(modifier.onPlaced { left = it.positionInWindow().x }) {
        if (original == null && restyled == null) drawWaiting(waiting)
        val boundary = if (restyled == null) size.width else (splitX() - left).coerceIn(0f, size.width)
        if (original != null && boundary > 0f) clipRect(right = boundary) { drawFitted(original) }
        if (restyled != null && boundary < size.width) clipRect(left = boundary) { drawFitted(restyled) }
    }
}

@Composable
fun IconImage(image: ImageBitmap?, modifier: Modifier = Modifier) {
    val waiting = Theme.colors.ink.copy(alpha = WAITING_ALPHA)
    Canvas(modifier) {
        if (image != null) drawFitted(image) else drawWaiting(waiting)
    }
}

/**
 * Icon, dem man ansieht, was mit ihm geschieht. Solange [working] gilt, ist es flüssig. Kommt danach eine neue [revision],
 * geht das alte Bild im Fließen in das neue über und erstarrt. Beim ersten Anzeigen passiert nichts, sonst würde das ganze
 * Set beim Öffnen wogen.
 *
 * Links von [splitX] steht das Original, rechts davon die neue Fassung. Die Position gilt im Fenster, damit eine Linie durch
 * alle Icons zugleich läuft.
 */
@Composable
fun LivingIcon(
    original: ImageBitmap?,
    restyled: ImageBitmap?,
    revision: Long?,
    working: Boolean,
    modifier: Modifier = Modifier,
    splitX: (() -> Float)? = null,
    seed: Int = 0,
    onArrive: () -> Unit = {},
) {
    val calm = reducedMotion
    var seen by remember { mutableStateOf(revision) }
    var last by remember { mutableStateOf<ImageBitmap?>(null) }
    val melt = remember { Animatable(if (working && !calm) 1f else 0f) }
    val mix = remember { Animatable(1f) }
    val scale = remember { Animatable(1f) }
    val arrive by rememberUpdatedState(onArrive)
    LaunchedEffect(working) { if (!calm && (working || revision == seen)) melt.animateTo(if (working) 1f else 0f, Motion.gentle()) }
    LaunchedEffect(revision, restyled) {
        // Das neue Bild lädt noch. Bis dahin liefert der Aufrufer das alte weiter.
        if (revision != null && (restyled == null || revision != seen && restyled === last)) return@LaunchedEffect
        val fresh = revision != null && revision != seen
        seen = revision
        if (!fresh || calm) {
            if (fresh) arrive()
            last = restyled
            return@LaunchedEffect
        }
        mix.snapTo(0f)
        melt.snapTo(maxOf(melt.value, 0.8f))
        launch { mix.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing)) }
        launch { melt.animateTo(0f, tween(durationMillis = 950, easing = FastOutSlowInEasing)) }
        delay(260)
        arrive()
        scale.snapTo(0.93f)
        scale.animateTo(1f, Motion.bouncy())
        last = restyled
    }
    var left by remember { mutableFloatStateOf(0f) }
    val waiting = Theme.colors.ink.copy(alpha = WAITING_ALPHA)
    Canvas(
        modifier
            .onPlaced { left = it.positionInWindow().x }
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .molten({ melt.value }, active = working || melt.isRunning, seed = seed),
    ) {
        val arrived = revision == seen
        val current = restyled.takeIf { arrived }
        val before = last ?: original
        if (before == null && current == null) drawWaiting(waiting)
        val boundary = if (current == null && last == null) size.width else if (splitX == null) 0f else (splitX() - left).coerceIn(0f, size.width)
        if (original != null && boundary > 0f) clipRect(right = boundary) { drawFitted(original) }
        if (boundary < size.width) clipRect(left = boundary) {
            if (before != null && (mix.value < 1f || current == null)) drawFitted(before, 1f - if (current == null) 0f else mix.value * mix.value)
            if (current != null) drawFitted(current, mix.value)
        }
    }
}

/** Glühender Punkt, solange ein Icon in Arbeit ist. */
@Composable
fun WorkingMark(modifier: Modifier = Modifier) {
    Box(modifier.size(14.dp).clip(CapsuleShape).background(Theme.colors.ground), Alignment.Center) {
        Box(Modifier.size(9.dp).clip(CapsuleShape).background(Theme.colors.ember))
    }
}

/** Platzhalter, bis das Bild geladen ist. Eine Welle läuft durch das Raster, damit Laden nicht wie Stillstand aussieht. */
@Composable
fun IconPlaceholder(modifier: Modifier = Modifier, index: Int = 0) {
    val flow = if (reducedMotion) null else rememberInfiniteTransition(label = "loading").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_600, easing = LinearEasing)),
        label = "loading",
    )
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer {
                val wave = if (flow == null) 0f else sin((flow.value * 2f - index * 0.09f) * PI.toFloat())
                alpha = 0.10f + 0.06f * wave
                scaleX = 1f + 0.02f * wave
                scaleY = scaleX
            }
            .clip(RoundedCornerShape(26))
            .background(Theme.colors.ink),
    )
}

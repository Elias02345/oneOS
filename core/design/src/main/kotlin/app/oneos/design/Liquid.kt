package app.oneos.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.tanh

/**
 * Verhalten einer Glasfläche unter dem Finger. Sie schwillt an, wölbt sich stärker, folgt ihm zäh
 * und schwingt danach zurück. Alle Werte werden nur beim Zeichnen gelesen, es wird nichts neu aufgebaut.
 */
@Stable
class Liquid internal constructor(
    private val scope: CoroutineScope,
    private val calm: Boolean,
    appear: Boolean,
    private val origins: Origins,
) {
    internal val origin = Origin()
    private val press = Animatable(0f)
    private val pull = Animatable(Offset.Zero, Offset.VectorConverter)
    private val birth = Animatable(if (appear && !calm) 0f else 1f)

    /** 0 in Ruhe, 1 unter dem Finger. */
    val activity: Float get() = press.value

    /** Glas entsteht aus dem Nichts: erst flach und klar, dann mit voller Wölbung. */
    internal val presence: Float get() = birth.value

    internal suspend fun appear() = birth.animateTo(1f, Motion.liquid())

    internal fun down() {
        origins.touched(origin)
        scope.launch { press.animateTo(1f, Motion.swell()) }
    }

    internal fun move(position: Offset, start: Offset) {
        if (!calm) scope.launch { pull.animateTo(position - start, Motion.follow()) }
    }

    internal fun release() {
        scope.launch { press.animateTo(0f, Motion.liquid()) }
        scope.launch { pull.animateTo(Offset.Zero, Motion.liquid()) }
    }

    /** Größe, Lage und Dehnung. Die Fläche behält ungefähr ihr Volumen: Was sie in die Länge gewinnt, verliert sie quer. */
    internal fun GraphicsLayerScope.deform(growth: Float) {
        val birth = birth.value
        alpha = birth.coerceIn(0f, 1f) * (1f - origin.lent)
        val entering = 0.72f + 0.28f * birth
        if (calm) return
        val narrow = size.minDimension.coerceAtLeast(1f)
        // Weit gezogen gibt das Glas immer weniger nach.
        val x = tanh(pull.value.x / (narrow * 2.4f))
        val y = tanh(pull.value.y / (narrow * 2.4f))
        translationX = x * narrow * 0.16f
        translationY = y * narrow * 0.16f
        // Große Flächen wachsen um dieselbe Strecke wie kleine, nicht um denselben Anteil.
        val swell = growth * density / max(narrow, 1f) * press.value
        val stretch = 0.16f * narrow / size.maxDimension.coerceAtLeast(1f)
        scaleX = entering * (1f + swell * narrow / size.width.coerceAtLeast(1f) + (abs(x) - abs(y) * 0.6f) * stretch)
        scaleY = entering * (1f + swell * narrow / size.height.coerceAtLeast(1f) + (abs(y) - abs(x) * 0.6f) * stretch)
    }

    /** Antwort deckender Flächen, die nichts brechen können. */
    internal fun DrawScope.brighten() {
        val amount = press.value.coerceIn(0f, 1f)
        if (amount > 0.01f) drawRect(Color.White, alpha = amount * 0.12f, blendMode = BlendMode.Plus)
    }
}

/** [appear] lässt die Fläche beim ersten Zeigen entstehen, statt sie einfach hinzustellen. */
@Composable
fun rememberLiquid(appear: Boolean = false): Liquid {
    val scope = rememberCoroutineScope()
    val calm = reducedMotion
    val origins = LocalOrigins.current
    val liquid = remember(scope, calm, origins) { Liquid(scope, calm, appear, origins) }
    if (appear) LaunchedEffect(liquid) { liquid.appear() }
    return liquid
}

/**
 * Verfolgt den Finger, ohne Klicks oder Gesten der Kinder zu verbrauchen, und macht das Element zum Ursprung für alles,
 * was sein Antippen öffnet. Mit [marks] = false legt [originOf] die Fläche dafür fest.
 */
fun Modifier.liquidTouch(liquid: Liquid, enabled: Boolean = true, marks: Boolean = true): Modifier = if (!enabled) this else {
    (if (marks) onPlaced(liquid.origin::placed) else this).pointerInput(liquid) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            liquid.down()
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    liquid.move(change.position, down.position)
                }
            } finally {
                liquid.release()
            }
        }
    }
}

/** Verformt ein beliebiges Element so weich wie Glas. [growth] ist die Strecke in dp, um die es unter dem Finger wächst. */
fun Modifier.yielding(liquid: Liquid, growth: Float = 4f): Modifier = graphicsLayer { with(liquid) { deform(growth) } }

/** Kurzform für antippbare Zeilen und Karten: Sie geben nach und sind Ursprung dessen, was sie öffnen. */
@Composable
fun Modifier.liquidPress(shape: CornerBasedShape, growth: Float = 4f, enabled: Boolean = true): Modifier {
    val liquid = rememberLiquid()
    liquid.origin.shape = shape
    return liquidTouch(liquid, enabled).yielding(liquid, growth)
}

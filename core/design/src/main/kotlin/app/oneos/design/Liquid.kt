package app.oneos.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.tanh

/**
 * Verhalten einer Glasfläche unter dem Finger. Sie schwillt an, folgt ihm zäh, leuchtet an der berührten
 * Stelle und schwingt danach zurück. Alle Werte werden nur beim Zeichnen gelesen, es wird nichts neu aufgebaut.
 */
@Stable
class Liquid internal constructor(private val scope: CoroutineScope, private val calm: Boolean, appear: Boolean) {
    private val press = Animatable(0f)
    private val pull = Animatable(Offset.Zero, Offset.VectorConverter)
    private val birth = Animatable(if (appear && !calm) 0f else 1f)

    /** Letzte Berührung innerhalb der Fläche. */
    private var touch by mutableStateOf(Offset.Zero)

    /** 0 in Ruhe, 1 unter dem Finger. */
    val activity: Float get() = press.value

    /** Glas entsteht aus dem Nichts: erst flach und klar, dann mit voller Wölbung. */
    internal val presence: Float get() = birth.value

    internal suspend fun appear() = birth.animateTo(1f, Motion.liquid())

    internal fun down(position: Offset) {
        touch = position
        scope.launch { press.animateTo(1f, Motion.swell()) }
    }

    internal fun move(position: Offset, start: Offset) {
        touch = position
        if (!calm) scope.launch { pull.animateTo(position - start, Motion.follow()) }
    }

    internal fun release() {
        scope.launch { press.animateTo(0f, Motion.liquid()) }
        scope.launch { pull.animateTo(Offset.Zero, Motion.liquid()) }
    }

    /** Größe, Lage und Dehnung. Die Fläche behält ungefähr ihr Volumen: Was sie in die Länge gewinnt, verliert sie quer. */
    internal fun GraphicsLayerScope.deform(growth: Float) {
        val birth = birth.value
        alpha = birth.coerceIn(0f, 1f)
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

    /** Licht sammelt sich unter dem Finger und läuft weich aus. */
    internal fun DrawScope.glow(strength: Float) {
        val amount = press.value.coerceIn(0f, 1f) * strength
        if (amount < 0.01f) return
        val center = Offset(touch.x.coerceIn(0f, size.width), touch.y.coerceIn(0f, size.height))
        drawRect(Color.White, alpha = amount * 0.22f, blendMode = BlendMode.Plus)
        drawRect(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = 0.55f * amount),
                0.4f to Color.White.copy(alpha = 0.20f * amount),
                1f to Color.Transparent,
                center = center,
                radius = (size.minDimension * 1.5f).coerceAtLeast(1f),
            ),
            blendMode = BlendMode.Plus,
        )
    }
}

/** [appear] lässt die Fläche beim ersten Zeigen entstehen, statt sie einfach hinzustellen. */
@Composable
fun rememberLiquid(appear: Boolean = false): Liquid {
    val scope = rememberCoroutineScope()
    val calm = reducedMotion
    val liquid = remember(scope, calm) { Liquid(scope, calm, appear) }
    if (appear) LaunchedEffect(liquid) { liquid.appear() }
    return liquid
}

/** Verfolgt den Finger, ohne Klicks oder Gesten der Kinder zu verbrauchen. */
fun Modifier.liquidTouch(liquid: Liquid, enabled: Boolean = true): Modifier = if (!enabled) this else pointerInput(liquid) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        liquid.down(down.position)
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

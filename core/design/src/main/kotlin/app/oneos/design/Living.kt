package app.oneos.design

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.intellij.lang.annotations.Language
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Laufende Zeit in Sekunden für endlose Bewegungen. Steht still, solange [running] falsch ist. */
@Composable
internal fun rememberFlow(running: Boolean): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    if (running && !reducedMotion) {
        LaunchedEffect(Unit) {
            val before = time.floatValue
            val start = withInfiniteAnimationFrameMillis { it }
            while (true) withInfiniteAnimationFrameMillis { time.floatValue = before + (it - start) / 1000f }
        }
    }
    return time
}

/**
 * Macht ein Bild flüssig, solange [melted] über 0 liegt: Es fließt, bricht sich in seinen eigenen Wellen und erstarrt
 * wieder, wenn der Wert sinkt. So sieht man, dass daran gearbeitet wird.
 */
@Composable
fun Modifier.molten(melted: () -> Float, active: Boolean, seed: Int = 0): Modifier {
    val time = rememberFlow(active)
    val shader = remember { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) RuntimeShader(MOLTEN) else null }
    return graphicsLayer {
        val amount = melted().coerceIn(0f, 1f)
        if (amount < 0.004f) return@graphicsLayer
        val now = time.value + seed * 1.7f
        val breath = 1f + 0.022f * amount * sin(now * 2.1f)
        scaleX = breath
        scaleY = 2f - breath
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) flow(shader, now, amount) else alpha = 1f - 0.3f * amount * (0.5f + 0.5f * sin(now * 3f))
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun GraphicsLayerScope.flow(shader: RuntimeShader, time: Float, amount: Float) {
    if (size.minDimension <= 0f) return
    shader.setFloatUniform("size", size.width, size.height)
    shader.setFloatUniform("time", time)
    shader.setFloatUniform("amount", amount)
    renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
}

/** Zwei gegenläufige Wellen verschieben das Bild. Wo sie es zusammenziehen, sammelt sich Licht, wie am Grund eines Beckens. */
@Language("AGSL")
private const val MOLTEN = """
uniform shader content;
uniform float2 size;
uniform float time;
uniform float amount;

float2 wave(float2 p) {
    return float2(
        sin(p.y * 6.3 + time * 1.9) + 0.6 * sin(p.y * 11.0 - time * 2.7 + p.x * 4.1),
        cos(p.x * 5.7 - time * 1.6) + 0.6 * cos(p.x * 10.3 + time * 2.3 + p.y * 4.7));
}

half4 main(float2 coord) {
    float2 p = coord / size;
    float2 c = p - 0.5;
    // Etwas kleiner, damit die Wellen am Rand Platz haben. Ein leichter Wirbel hält alles in Bewegung.
    c *= 1.0 + 0.10 * amount;
    float turn = amount * 0.30 * sin(time * 0.9) * (1.0 - smoothstep(0.0, 0.62, length(c)));
    c = float2(c.x * cos(turn) - c.y * sin(turn), c.x * sin(turn) + c.y * cos(turn));
    float2 bend = wave(p) * amount * 0.030;
    float4 red = content.eval((c + bend * 0.72 + 0.5) * size);
    float4 green = content.eval((c + bend + 0.5) * size);
    float4 blue = content.eval((c + bend * 1.28 + 0.5) * size);
    float a = (red.a + green.a + blue.a) / 3.0;
    float gather = cos(p.x * 5.7 - time * 1.6) * sin(p.y * 6.3 + time * 1.9);
    float3 color = float3(red.r, green.g, blue.b) * (1.0 + 0.24 * amount * gather);
    return half4(half3(clamp(color, 0.0, a)), half(a));
}
"""

/**
 * Oberfläche, auf der Elemente schwimmen. [drop] wirft an einer Stelle etwas hinein, die Welle schiebt der Reihe nach alle
 * Elemente mit [floating] kurz zur Seite.
 */
@Stable
class Pond internal constructor(private val scope: CoroutineScope, private val calm: Boolean) {
    private class Wave(val center: Offset, val strength: Float, val start: Long)

    private val waves = mutableStateListOf<Wave>()
    private var now by mutableLongStateOf(0L)
    private var moving = false

    fun drop(at: Offset, strength: Float = 1f) {
        if (calm || at == Offset.Unspecified) return
        waves += Wave(at, strength, now)
        if (moving) return
        moving = true
        scope.launch {
            val before = now
            val start = withInfiniteAnimationFrameMillis { it }
            while (waves.isNotEmpty()) {
                withInfiniteAnimationFrameMillis { now = before + it - start }
                waves.removeAll { now - it.start > LIFE_MILLIS }
            }
            moving = false
        }
    }

    internal fun GraphicsLayerScope.shift(center: Offset) {
        if (waves.isEmpty() || center == Offset.Unspecified) return
        var x = 0f
        var y = 0f
        var lift = 0f
        waves.forEach { wave ->
            val away = center - wave.center
            val distance = away.getDistance() / density
            if (distance < 2f) return@forEach
            val age = (now - wave.start) / 1000f
            val front = (distance - 760f * age) / 78f
            val push = wave.strength * exp(-front * front) * exp(-1.9f * age) / (1f + distance / 420f)
            x += away.x / (distance * density) * push
            y += away.y / (distance * density) * push
            lift += push
        }
        translationX += x * 9f * density
        translationY += y * 9f * density
        scaleX *= 1f - 0.05f * lift
        scaleY *= 1f - 0.05f * lift
    }

    private companion object {
        const val LIFE_MILLIS = 1_500L
    }
}

@Composable
fun rememberPond(): Pond {
    val scope = rememberCoroutineScope()
    val calm = reducedMotion
    return remember(scope, calm) { Pond(scope, calm) }
}

/** Lässt ein Element auf dem [Pond] schwimmen. [onCenter] meldet seine Mitte, um dort selbst etwas hineinzuwerfen. */
@Composable
fun Modifier.floating(pond: Pond, onCenter: (Offset) -> Unit = {}): Modifier {
    val place = remember { floatArrayOf(Float.NaN, Float.NaN) }
    return onPlaced {
        val at = it.positionInWindow()
        place[0] = at.x + it.size.width / 2f
        place[1] = at.y + it.size.height / 2f
        onCenter(Offset(place[0], place[1]))
    }.graphicsLayer { with(pond) { shift(if (place[0].isNaN()) Offset.Unspecified else Offset(place[0], place[1])) } }
}

/**
 * Glasgefäß, das sich mit dem Fortschritt füllt. Solange gearbeitet wird, wogt die Oberfläche. Steht sie still, steht auch
 * die Arbeit.
 */
@Composable
fun Vessel(fraction: Float, active: Boolean, color: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val level = remember { Animatable(fraction) }
    val spec = motionSpec(Motion.gentle<Float>())
    LaunchedEffect(fraction) { level.animateTo(fraction, spec) }
    val swing = remember { Animatable(if (active) 1f else 0f) }
    LaunchedEffect(active) { swing.animateTo(if (active) 1f else 0f, spec) }
    val time = rememberFlow(active)
    val well = Theme.colors.ink.copy(alpha = 0.10f)
    Canvas(modifier.size(size)) {
        val round = Path().apply { addOval(Rect(Offset.Zero, this@Canvas.size)) }
        drawPath(round, well)
        clipPath(round) {
            // Ein Rest bleibt immer sichtbar, sonst wirkt der Anfang leer.
            val height = this.size.height * (1f - (0.10f + 0.90f * level.value.coerceIn(0f, 1f)))
            water(height, time.value * 2.6f + 1.4f, swing.value, color.copy(alpha = color.alpha * 0.45f))
            water(height + 1.dp.toPx(), time.value * -3.3f, swing.value, color)
        }
    }
}

/** Balken nach demselben Prinzip: Die Front der Flüssigkeit schwappt, solange gearbeitet wird. */
@Composable
fun LiquidBar(fraction: Float, active: Boolean, color: Color, modifier: Modifier = Modifier) {
    val level = remember { Animatable(fraction) }
    val spec = motionSpec(Motion.gentle<Float>())
    LaunchedEffect(fraction) { level.animateTo(fraction, spec) }
    val time = rememberFlow(active)
    val well = Theme.colors.ink.copy(alpha = 0.10f)
    Canvas(modifier) {
        val radius = size.height / 2
        val bounds = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset.Zero, size), androidx.compose.ui.geometry.CornerRadius(radius))) }
        drawPath(bounds, well)
        clipPath(bounds) {
            val front = size.width * level.value.coerceIn(0f, 1f)
            val path = Path().apply {
                moveTo(-radius, 0f)
                val steps = 12
                for (step in 0..steps) {
                    val y = size.height * step / steps
                    val wave = if (active) sin(y / size.height * 5f + time.value * 4f) * radius * 0.5f else 0f
                    lineTo(front + wave + radius * 0.6f, y)
                }
                lineTo(-radius, size.height)
                close()
            }
            drawPath(path, color)
        }
    }
}

private fun DrawScope.water(level: Float, phase: Float, swing: Float, color: Color) {
    val path = Path()
    val steps = 24
    path.moveTo(0f, size.height)
    for (step in 0..steps) {
        val x = size.width * step / steps
        path.lineTo(x, level + swing * size.height * 0.055f * sin(step / steps.toFloat() * 2f * PI.toFloat() + phase))
    }
    path.lineTo(size.width, size.height)
    path.close()
    drawPath(path, color)
}

/** Kleiner Tropfen, der wabert, solange die App auf etwas wartet. */
@Composable
fun WorkingDrop(modifier: Modifier = Modifier, color: Color = Theme.colors.ember, size: Dp = 20.dp) {
    val time = rememberFlow(true)
    Canvas(modifier.size(size)) {
        val center = Offset(this.size.width / 2, this.size.height / 2)
        val path = Path()
        val steps = 40
        for (step in 0..steps) {
            val angle = step / steps.toFloat() * 2f * PI.toFloat()
            val radius = this.size.minDimension * (0.36f + 0.075f * sin(3f * angle + time.value * 3.4f) + 0.045f * cos(2f * angle - time.value * 5.1f))
            val point = center + Offset(cos(angle) * radius, sin(angle) * radius)
            if (step == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        path.close()
        drawPath(path, color)
    }
}

/** Sekunden seit [since], jede Sekunde neu. `null`, wenn nichts läuft. */
@Composable
fun rememberElapsed(since: Long?): Int? {
    if (since == null) return null
    return produceState(elapsed(since), since) {
        while (true) {
            delay(1_000)
            value = elapsed(since)
        }
    }.value
}

private fun elapsed(since: Long): Int = ((System.currentTimeMillis() - since) / 1000).toInt().coerceAtLeast(0)

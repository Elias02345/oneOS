package app.oneos.icons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.oneos.design.Motion
import app.oneos.design.reducedMotion
import app.oneos.design.CapsuleShape
import app.oneos.design.Theme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.roundToInt

private const val WAITING_ALPHA = 0.08f

private fun DrawScope.drawWaiting(color: Color) = drawRoundRect(color, cornerRadius = CornerRadius(size.width * 0.3f))

private fun DrawScope.drawFitted(image: ImageBitmap) = drawImage(
    image = image,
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
 * Lässt ein fertiges Icon einmal einfedern und zieht einen Lichtreflex darüber, sobald [revision] wechselt.
 * Beim ersten Anzeigen passiert nichts, sonst würde das ganze Set beim Öffnen blinken.
 */
@Composable
fun Modifier.arrival(revision: Long?, onArrive: () -> Unit = {}): Modifier {
    val calm = reducedMotion
    var seen by remember { mutableStateOf(revision) }
    val scale = remember { Animatable(1f) }
    val shine = remember { Animatable(1f) }
    LaunchedEffect(revision) {
        if (revision == null || revision == seen) return@LaunchedEffect
        seen = revision
        onArrive()
        if (calm) return@LaunchedEffect
        scale.snapTo(0.82f)
        shine.snapTo(0f)
        scale.animateTo(1f, Motion.bouncy())
    }
    LaunchedEffect(seen) {
        if (shine.value < 1f) shine.animateTo(1f, tween(durationMillis = 720, easing = FastOutSlowInEasing))
    }
    return this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            compositingStrategy = if (shine.value < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
        .shine { shine.value }
}

/** Der Reflex liegt nur auf dem Icon selbst, weil er mit dessen Deckung verrechnet wird. */
private fun Modifier.shine(progress: () -> Float): Modifier = drawWithContent {
    drawContent()
    val value = progress()
    if (value >= 1f) return@drawWithContent
    val position = value * 2f - 0.5f
    val center = Offset(size.width * position, size.height * (position * 0.6f + 0.2f))
    val reach = Offset(size.width * 0.34f, size.height * 0.20f)
    drawRect(
        brush = Brush.linearGradient(
            0f to Color.Transparent,
            0.5f to Color.White.copy(alpha = 0.72f),
            1f to Color.Transparent,
            start = center - reach,
            end = center + reach,
        ),
        blendMode = BlendMode.SrcAtop,
    )
}

/** Glühender Punkt, solange ein Icon in Arbeit ist. */
@Composable
fun WorkingMark(modifier: Modifier = Modifier) {
    Box(modifier.size(14.dp).clip(CapsuleShape).background(Theme.colors.ground), Alignment.Center) {
        Box(Modifier.size(9.dp).clip(CapsuleShape).background(Theme.colors.ember))
    }
}

/** Platzhalter, bis das Bild geladen ist. */
@Composable
fun IconPlaceholder(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().alpha(0.10f).clip(RoundedCornerShape(26)).background(Theme.colors.ink))
}

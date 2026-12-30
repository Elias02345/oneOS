package app.oneos.design

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first

/** Wie eine Seite erscheint. */
enum class PageKind {
    /** Wächst aus dem berührten Element und kehrt dorthin zurück. */
    MORPH,

    /** Gleichrangiger Bereich, blendet weich über. */
    TAB,
}

/** Der Teil einer Seite, der schon vorher zu sehen war, etwa das große Icon. */
@Stable
internal class Hero {
    var page: LayoutCoordinates? = null
    var bounds by mutableStateOf<Rect?>(null)
}

private val LocalHero = staticCompositionLocalOf<Hero?> { null }

/** Kennzeichnet das Element, das beim Öffnen der Seite genau auf seinem Vorgänger liegt und mit ihr wächst. */
@Composable
fun Modifier.hero(): Modifier {
    val hero = LocalHero.current ?: return this
    return onPlaced { own ->
        val page = hero.page?.takeIf { it.isAttached } ?: return@onPlaced
        val next = page.localBoundingBoxOf(own, clipBounds = false)
        if (next != hero.bounds) hero.bounds = next
    }
}

/**
 * Bewegung einer Seite beim Öffnen, Verdecken und Schließen.
 * [isCovered] sagt, ob die Seite nur verdeckt wird: Dann tritt sie zurück, statt zu ihrem Ursprung zu schrumpfen.
 */
@Composable
fun AnimatedVisibilityScope.PageMotion(kind: PageKind, isCovered: () -> Boolean, content: @Composable () -> Unit) {
    if (reducedMotion) {
        content()
        return
    }
    val origins = LocalOrigins.current
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    // Gespeichert, damit auch nach dem Neuaufbau der Weg zurück stimmt: Lage, Rundung und das Fenster, in dem sie galt.
    val start = rememberSaveable {
        val origin = if (kind == PageKind.MORPH) origins.take() else null
        val bounds = origin?.bounds()
        if (bounds == null) FloatArray(0) else {
            floatArrayOf(bounds.left, bounds.top, bounds.right, bounds.bottom, origin.corner(bounds.size, density), window.width.toFloat(), window.height.toFloat())
        }
    }
    val source = start.takeIf { it.size == 7 && it[5].toInt() == window.width && it[6].toInt() == window.height }
        ?.let { Rect(it[0], it[1], it[2], it[3]) }
    // War die Seite schon einmal offen, taucht sie nur wieder auf.
    var opened by rememberSaveable { mutableStateOf(false) }
    val returning = remember { opened }
    val leaving = transition.targetState != EnterExitState.Visible
    val covered = if (leaving) isCovered() else returning && !transition.isSettled()

    val hero = remember { Hero() }
    var ready by remember { mutableStateOf(false) }
    val entry = remember { Animatable(if (opened) 1f else 0f) }
    LaunchedEffect(Unit) {
        // Der Inhalt braucht manchmal ein paar Bilder zum Laden. Eine leere Karte wachsen zu lassen, sähe nach einem Fehler aus.
        withTimeoutOrNull(400) { snapshotFlow { ready }.first { it } }
        opened = true
        entry.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = 300f))
    }
    // Hält beide Seiten, bis die Bewegung vorbei ist, und steuert das Schließen samt Zurück-Geste.
    val exit by transition.animateFloat(
        transitionSpec = { if (targetState == EnterExitState.Visible) tween(700) else spring(dampingRatio = 0.95f, stiffness = 380f) },
        label = "page",
    ) { if (it == EnterExitState.Visible) 1f else 0f }

    fun progress() = (if (leaving) entry.value * exit else if (returning) exit else entry.value).coerceIn(0f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                val away = 1f - progress()
                if (covered && away > 0.001f) drawRect(Color.Black, alpha = 0.24f * away)
            }
            .graphicsLayer {
                val t = progress()
                if (t >= 1f) return@graphicsLayer
                when {
                    // Man taucht in das Element ein, die Seite dahinter kommt deshalb ein Stück näher.
                    covered -> {
                        scaleX = 1f + 0.05f * (1f - t)
                        scaleY = scaleX
                    }
                    kind == PageKind.TAB || source == null -> {
                        alpha = t
                        scaleX = 0.965f + 0.035f * t
                        scaleY = scaleX
                    }
                    else -> grow(source, start[4], hero.bounds, t)
                }
            }
            .onPlaced { hero.page = it },
    ) {
        CompositionLocalProvider(LocalHero provides hero) {
            Box(Modifier.onSizeChanged { if (it.width > 0 && it.height > 0) ready = true }) { content() }
        }
    }
}

private fun androidx.compose.animation.core.Transition<EnterExitState>.isSettled() =
    currentState == EnterExitState.Visible && targetState == EnterExitState.Visible

/** Zu Beginn liegt [hero] genau auf [source], und nur dieser Ausschnitt ist zu sehen. Von dort weitet er sich zur ganzen Seite. */
private fun GraphicsLayerScope.grow(source: Rect, corner: Float, hero: Rect?, t: Float) {
    val first = source.width / (hero?.width ?: size.width).coerceAtLeast(1f)
    val anchor = hero?.center ?: Offset(size.width / 2, source.height / first / 2)
    val scale = lerp(first, 1f, t)
    val center = lerp(source.center, anchor, t)
    transformOrigin = TransformOrigin(0f, 0f)
    scaleX = scale
    scaleY = scale
    translationX = center.x - anchor.x * scale
    translationY = center.y - anchor.y * scale
    alpha = (t * 12f).coerceIn(0f, 1f)
    val window = lerp(Rect(anchor - Offset(source.width / first / 2, source.height / first / 2), Size(source.width / first, source.height / first)), Rect(Offset.Zero, size), t)
    shape = WindowShape(window, lerp(corner / first, 0f, t * t * t))
    clip = true
}

/** Ausschnitt an beliebiger Stelle des Elements. */
internal data class WindowShape(private val area: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(area, CornerRadius(radius.coerceIn(0f, area.minDimension / 2))))
}

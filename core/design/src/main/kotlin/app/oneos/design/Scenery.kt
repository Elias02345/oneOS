package app.oneos.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.layout.ContentScale
import kotlin.math.hypot

/** Hintergrund, auf dem die Icons liegen. */
@Immutable
sealed interface Scenery {
    /** Verlauf aus den Hauptfarben des Hintergrundbilds. */
    data class Gradient(val primary: Color, val secondary: Color, val tertiary: Color) : Scenery

    /** Vom Nutzer gewähltes Bild. */
    data class Picture(val image: ImageBitmap) : Scenery

    /** Das echte Hintergrundbild scheint durch das Fenster. */
    data object Window : Scenery
}

internal val LocalAmbience = staticCompositionLocalOf<Scenery.Gradient?> { null }

/** Grund einer Ansicht: ruhig genug für Text, mit so viel Farbe, dass Glas darüber etwas zu brechen hat. */
fun Modifier.pageGround(): Modifier = composed {
    val colors = Theme.colors
    val ambience = LocalAmbience.current
    val warm = remember(ambience, colors) { ambience?.tertiary?.shimmer(colors.isDark) ?: colors.ember }
    val cool = remember(ambience, colors) { ambience?.primary?.shimmer(colors.isDark) ?: colors.accent }
    val strength = if (colors.isDark) 0.30f else 0.26f
    drawBehind {
        drawRect(colors.ground)
        fun light(color: Color, x: Float, y: Float, radius: Float, amount: Float) = drawRect(
            Brush.radialGradient(
                0f to color.copy(alpha = amount),
                0.5f to color.copy(alpha = amount * 0.42f),
                1f to color.copy(alpha = 0f),
                center = Offset(size.width * x, size.height * y),
                radius = (size.maxDimension * radius).coerceAtLeast(1f),
            ),
        )
        light(cool, 0.02f, 0.02f, 0.52f, strength)
        light(warm, 1.04f, 0.30f, 0.40f, strength * 0.70f)
        light(cool, 0.70f, 1.02f, 0.50f, strength * 0.85f)
    }
}

private fun Color.shimmer(dark: Boolean): Color = withLightness(if (dark) 0.38f..0.50f else 0.66f..0.78f)

@Composable
fun SceneryBackground(scenery: Scenery, modifier: Modifier = Modifier, dark: Boolean = Theme.colors.isDark) {
    when (scenery) {
        is Scenery.Gradient -> GradientScenery(scenery, dark, modifier)
        is Scenery.Picture -> Box(modifier.fillMaxSize()) {
            Image(scenery.image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = if (dark) 0.26f else 0.06f) })
        }
        Scenery.Window -> Box(modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = if (dark) 0.26f else 0.06f) })
    }
}

/** Drei weiche Lichtquellen statt eines linearen Verlaufs, damit das Glas etwas zu brechen hat. */
@Composable
private fun GradientScenery(scenery: Scenery.Gradient, dark: Boolean, modifier: Modifier) {
    // Nur der Farbton stammt vom Hintergrundbild. Die Helligkeit folgt dem Theme, sonst wird die Schrift unlesbar.
    val base = remember(scenery, dark) { scenery.primary.withLightness(if (dark) 0.17f..0.23f else 0.83f..0.90f) }
    val glow = remember(scenery, dark) { scenery.secondary.withLightness(if (dark) 0.27f..0.36f else 0.86f..0.94f) }
    val ember = remember(scenery, dark) { scenery.tertiary.withLightness(if (dark) 0.28f..0.38f else 0.78f..0.86f) }
    Box(
        modifier.fillMaxSize().drawBehind {
            drawRect(base)
            val reach = size.maxDimension
            fun light(color: Color, x: Float, y: Float, radius: Float, strength: Float) = drawRect(
                Brush.radialGradient(
                    0f to color.copy(alpha = strength),
                    0.55f to color.copy(alpha = strength * 0.38f),
                    1f to color.copy(alpha = 0f),
                    center = Offset(size.width * x, size.height * y),
                    radius = reach * radius,
                    tileMode = TileMode.Clamp,
                ),
            )
            light(glow, 0.08f, 0.04f, 0.62f, 0.95f)
            light(ember, 1.02f, 0.46f, 0.46f, 0.85f)
            light(glow, 0.30f, 1.02f, 0.52f, 0.75f)
        },
    )
}

private fun Color.withLightness(range: ClosedFloatingPointRange<Float>): Color {
    val source = convert(ColorSpaces.Oklab)
    // Sehr bunte Farben werden etwas zurückgenommen, damit die Icons davor die Hauptrolle behalten.
    val calm = (0.10f / hypot(source.green, source.blue).coerceAtLeast(0.001f)).coerceAtMost(1f)
    return Color(source.red.coerceIn(range), source.green * calm, source.blue * calm, 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

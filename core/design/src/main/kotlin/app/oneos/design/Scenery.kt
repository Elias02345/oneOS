package app.oneos.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale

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

@Composable
fun SceneryBackground(scenery: Scenery, modifier: Modifier = Modifier) {
    val dark = Theme.colors.isDark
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
    val base = remember(scenery, dark) { lerp(scenery.primary, if (dark) Color(0xFF050907) else Color(0xFFE9EDE6), if (dark) 0.72f else 0.42f) }
    val glow = remember(scenery, dark) { lerp(scenery.secondary, if (dark) Color.Black else Color.White, if (dark) 0.38f else 0.22f) }
    val ember = remember(scenery, dark) { lerp(scenery.tertiary, if (dark) Color.Black else Color.White, if (dark) 0.42f else 0.16f) }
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

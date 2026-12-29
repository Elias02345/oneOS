package app.oneos.icons

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import app.oneos.data.AppGraph
import app.oneos.data.SceneryKind
import app.oneos.design.Scenery
import app.oneos.design.Theme
import app.oneos.device.WallpaperTones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Hintergrund samt der Farbe, nach der sich der Stil „Wandton“ richtet. */
data class Backdrop(
    val scenery: Scenery,
    val wallpaperColor: Int,
    /** Verlauf für kleine Flächen, in denen das echte Hintergrundbild nicht durchscheinen kann. */
    val fallback: Scenery,
) {
    companion object {
        fun of(tones: WallpaperTones) = Backdrop(tones.toGradient(), tones.primary, tones.toGradient())
    }
}

private fun WallpaperTones.toGradient() = Scenery.Gradient(Color(primary), Color(secondary), Color(tertiary))

/** Wechselt sofort, wenn sich Hintergrundbild oder Auswahl ändern. */
fun AppGraph.backdrop(): Flow<Backdrop> {
    val selection = settings.settings.map { it.scenery to it.sceneryStamp }.distinctUntilChanged()
    return combine(selection, wallpaper.tones) { (kind, _), tones ->
        val scenery = when (kind) {
            SceneryKind.TONES -> tones.toGradient()
            SceneryKind.WALLPAPER -> Scenery.Window
            SceneryKind.PICTURE -> files.scenery()?.let { Scenery.Picture(it.asImageBitmap()) } ?: tones.toGradient()
        }
        Backdrop(scenery, tones.primary, tones.toGradient())
    }.flowOn(Dispatchers.IO)
}

/** Schrift auf dem Hintergrund. Über Fotos steht sie immer in Weiß mit Schatten, wie auf einem Homescreen. */
val Scenery.ink: Color
    @Composable @ReadOnlyComposable
    get() = if (this is Scenery.Gradient) Theme.colors.ink else Color.White

val Scenery.needsTextShadow: Boolean get() = this !is Scenery.Gradient

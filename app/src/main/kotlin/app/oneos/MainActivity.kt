package app.oneos

import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.oneos.data.Appearance
import app.oneos.data.GraphOwner
import app.oneos.data.SceneryKind
import app.oneos.design.GlassSettings
import app.oneos.design.OneOsTheme
import app.oneos.icons.toGradient
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val graph get() = (application as GraphOwner).graph

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Muss vor dem ersten Bild feststehen. Als deckend angelegte Fenster löscht Android zwischen zwei Bildern nicht:
        // Schiene später das Hintergrundbild durch, zöge jede Bewegung Schlieren.
        window.setFormat(PixelFormat.TRANSLUCENT)
        window.isNavigationBarContrastEnforced = false
        lifecycleScope.launch {
            graph.settings.settings.map { it.scenery == SceneryKind.WALLPAPER }.distinctUntilChanged().collect(::showWallpaper)
        }
        setContent {
            val settings by graph.settings.settings.collectAsStateWithLifecycle(null)
            val tones by graph.wallpaper.tones.collectAsStateWithLifecycle(null)
            val current = settings ?: return@setContent
            val dark = when (current.appearance) {
                Appearance.SYSTEM -> isSystemInDarkTheme()
                Appearance.LIGHT -> false
                Appearance.DARK -> true
            }
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
                window.isNavigationBarContrastEnforced = false
            }
            OneOsTheme(dark, GlassSettings(current.glassTint, current.reduceTransparency, overWallpaper = current.scenery == SceneryKind.WALLPAPER), tones?.toGradient()) {
                OneOsApp(graph, startWithOnboarding = !current.onboarded)
            }
        }
    }

    /** Lässt das echte Hintergrundbild durch das Fenster scheinen. Dafür braucht die App keinen Zugriff darauf. */
    private fun showWallpaper(visible: Boolean) {
        if (visible) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawableResource(R.color.window)
        }
    }
}

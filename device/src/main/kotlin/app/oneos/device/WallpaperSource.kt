package app.oneos.device

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Hauptfarben des Hintergrundbilds. Das Bild selbst darf eine App ohne weitreichende Rechte nicht lesen. */
data class WallpaperTones(val primary: Int, val secondary: Int, val tertiary: Int)

class WallpaperSource(private val context: Context) {
    val tones: Flow<WallpaperTones> = callbackFlow {
        val manager = WallpaperManager.getInstance(context)
        val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) trySend(colors.toTones())
        }
        manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        trySend(manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM).toTones())
        awaitClose { manager.removeOnColorsChangedListener(listener) }
    }.distinctUntilChanged()

    private fun WallpaperColors?.toTones(): WallpaperTones {
        if (this == null) {
            return WallpaperTones(
                context.getColor(android.R.color.system_accent1_500),
                context.getColor(android.R.color.system_accent2_300),
                context.getColor(android.R.color.system_accent3_400),
            )
        }
        val primary = primaryColor.toArgb()
        val secondary = secondaryColor?.toArgb() ?: primary
        return WallpaperTones(primary, secondary, tertiaryColor?.toArgb() ?: secondary)
    }
}

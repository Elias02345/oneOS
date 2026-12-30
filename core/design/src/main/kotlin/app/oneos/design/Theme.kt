package app.oneos.design

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Farben aus der Glaswerkstatt: Flächen mit einem Hauch Flaschengrün, die Farbe einer Glaskante für Aktionen
 * und Glut für alles, was gerade in Arbeit ist.
 */
@Immutable
data class Colors(
    val isDark: Boolean,
    /** Grund hinter allen Inhalten. */
    val ground: Color,
    /** Ruhige Fläche für Gruppen von Einstellungen. */
    val surface: Color,
    /** Vertiefte Fläche für Eingaben. */
    val well: Color,
    val ink: Color,
    val inkSoft: Color,
    val hairline: Color,
    val accent: Color,
    val onAccent: Color,
    val ember: Color,
    val danger: Color,
    val glassClear: Color,
    val glassTinted: Color,
    val glassSolid: Color,
    val glassEdge: Color,
)

val LightColors = Colors(
    isDark = false,
    ground = Color(0xFFECF0EB),
    surface = Color(0xFFFAFCF9),
    well = Color(0xFFE0E7E1),
    ink = Color(0xFF0F1F19),
    inkSoft = Color(0xFF4C5F56),
    hairline = Color(0x1F0F1F19),
    accent = Color(0xFF0A684C),
    onAccent = Color(0xFFF3FFFA),
    ember = Color(0xFFB84410),
    danger = Color(0xFFAF2A1E),
    glassClear = Color(0x47F6FBF7),
    glassTinted = Color(0xDDF6FBF7),
    glassSolid = Color(0xFFF8FBF8),
    glassEdge = Color(0x24081510),
)

val DarkColors = Colors(
    isDark = true,
    ground = Color(0xFF0A110E),
    surface = Color(0xFF141D19),
    well = Color(0xFF1E2A25),
    ink = Color(0xFFECF4EF),
    inkSoft = Color(0xFFA2B4AB),
    hairline = Color(0x1FECF4EF),
    accent = Color(0xFF62D9AE),
    onAccent = Color(0xFF042418),
    ember = Color(0xFFFF9257),
    danger = Color(0xFFFF8D7E),
    glassClear = Color(0x470C1512),
    glassTinted = Color(0xE0121C18),
    glassSolid = Color(0xFF1A2520),
    glassEdge = Color(0x66000000),
)

internal val LocalColors = staticCompositionLocalOf { LightColors }
internal val LocalType = staticCompositionLocalOf { Typography() }

/** Zugriff auf die Werte des aktuellen Themes. */
object Theme {
    val colors: Colors
        @Composable @ReadOnlyComposable
        get() = LocalColors.current

    val type: Typography
        @Composable @ReadOnlyComposable
        get() = LocalType.current
}

@Composable
fun OneOsTheme(
    dark: Boolean = isSystemInDarkTheme(),
    glass: GlassSettings = GlassSettings(),
    /** Farben des Hintergrundbilds. Sie liegen als leiser Schimmer hinter jeder Ansicht. */
    ambience: Scenery.Gradient? = null,
    content: @Composable () -> Unit,
) {
    val colors = if (dark) DarkColors else LightColors
    val selection = TextSelectionColors(handleColor = colors.accent, backgroundColor = colors.accent.copy(alpha = 0.28f))
    val calm = rememberReducedMotion()
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalType provides Typography(),
        LocalGlass provides GlassEnvironment(backdrop = null, mode = rememberGlassMode(glass), tint = glass.tint),
        LocalReducedMotion provides calm,
        LocalLight provides rememberLight(calm),
        LocalAmbience provides ambience,
        LocalIndication provides PressIndication,
        LocalTextSelectionColors provides selection,
        content = content,
    )
}

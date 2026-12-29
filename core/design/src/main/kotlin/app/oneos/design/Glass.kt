package app.oneos.design

import android.app.ActivityManager
import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow as ComposeShadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

/** Vorgaben des Nutzers für das Glas der Oberfläche. */
@Immutable
data class GlassSettings(
    /** 0 = klar, 1 = stark getönt. */
    val tint: Float = 0.45f,
    val reduceTransparency: Boolean = false,
)

enum class GlassMode {
    /** Unschärfe und Lichtbrechung am Rand. */
    REFRACTIVE,

    /** Nur Unschärfe, für Geräte ohne Laufzeit-Shader. */
    BLURRED,

    /** Deckende Fläche. */
    SOLID,
}

@Immutable
internal class GlassEnvironment(val backdrop: Backdrop?, val mode: GlassMode, val tint: Float)

internal val LocalGlass = compositionLocalOf { GlassEnvironment(null, GlassMode.SOLID, 1f) }

/**
 * Füllt das Fenster, zeigt [content] und darüber schwebende Bedienelemente in [overlay].
 * Glas im Overlay bricht, was im Inhalt darunter liegt.
 */
@Composable
fun GlassStage(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val current = LocalGlass.current
    val backdrop = rememberLayerBackdrop()
    val environment = remember(backdrop, current.mode, current.tint) {
        GlassEnvironment(backdrop.takeIf { current.mode != GlassMode.SOLID }, current.mode, current.tint)
    }
    Box(modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.matchParentSize().layerBackdrop(backdrop),
            content = content,
        )
        CompositionLocalProvider(LocalGlass provides environment) { overlay() }
    }
}

enum class GlassWeight(internal val blur: Dp, internal val lensHeight: Dp, internal val lensAmount: Dp) {
    /** Knöpfe und kleine Leisten. */
    CONTROL(blur = 5.dp, lensHeight = 14.dp, lensAmount = 26.dp),

    /** Tab-Leiste und größere schwebende Flächen. */
    BAR(blur = 9.dp, lensHeight = 20.dp, lensAmount = 38.dp),

    /** Sheets tragen Text und streuen deshalb am stärksten. */
    SHEET(blur = 40.dp, lensHeight = 22.dp, lensAmount = 34.dp),
}

/** Legt eine Glasfläche unter den Inhalt und beschneidet ihn auf [shape]. */
fun Modifier.glass(shape: CornerBasedShape, weight: GlassWeight = GlassWeight.CONTROL): Modifier = composed {
    val colors = Theme.colors
    val environment = LocalGlass.current
    val backdrop = environment.backdrop
    // Je mehr Text eine Fläche trägt, desto dichter ist sie auch bei klarer Einstellung.
    val floor = when (weight) {
        GlassWeight.CONTROL -> 0f
        GlassWeight.BAR -> 0.28f
        GlassWeight.SHEET -> 0.70f
    }
    val tint = floor + (1f - floor) * environment.tint
    val fill = lerp(colors.glassClear, colors.glassTinted, tint)
    if (backdrop == null) return@composed solidGlass(shape, colors)

    val refractive = environment.mode == GlassMode.REFRACTIVE
    drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur((if (refractive) weight.blur else weight.blur * 1.6f).toPx())
            if (refractive) lens(weight.lensHeight.toPx(), weight.lensAmount.toPx(), depthEffect = true)
        },
        highlight = { Highlight.Default.copy(alpha = if (colors.isDark) 0.75f else 1f) },
        shadow = {
            Shadow(radius = 22.dp, offset = DpOffset(0.dp, 6.dp), color = Color.Black.copy(alpha = if (colors.isDark) 0.34f else 0.13f))
        },
        innerShadow = { InnerShadow(radius = 5.dp, offset = DpOffset(0.dp, 0.dp), color = colors.glassEdge) },
        onDrawSurface = { drawRect(fill) },
    ).clip(shape)
}

private fun Modifier.solidGlass(shape: CornerBasedShape, colors: Colors): Modifier = this
    .dropShadow(
        shape,
        ComposeShadow(
            radius = 18.dp,
            color = Color.Black,
            offset = DpOffset(0.dp, 5.dp),
            alpha = if (colors.isDark) 0.32f else 0.11f,
        ),
    )
    .clip(shape)
    .background(colors.glassSolid)
    .border(1.dp, colors.hairline, shape)

val CapsuleShape: CornerBasedShape = RoundedCornerShape(50)

/** Rundung eines Elements, das mit gleichmäßigem Abstand in einer runden Fläche sitzt. */
fun concentric(outer: Dp, inset: Dp): CornerBasedShape = RoundedCornerShape(CornerSize((outer - inset).coerceAtLeast(6.dp)))

/** Wählt die Darstellung nach Gerät, Systemeinstellung und Wunsch des Nutzers. */
@Composable
internal fun rememberGlassMode(settings: GlassSettings): GlassMode {
    val context = LocalContext.current
    val lowRam = remember { context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true }
    var reducedBySystem by remember { mutableStateOf(context.contentResolver.reducesTransparency()) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reducedBySystem = context.contentResolver.reducesTransparency()
            }
        }
        val resolver = context.contentResolver
        resolver.registerContentObserver(Settings.System.getUriFor(SAMSUNG_REDUCE_TRANSPARENCY), false, observer)
        resolver.registerContentObserver(Settings.Global.getUriFor(DISABLE_WINDOW_BLURS), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return when {
        settings.reduceTransparency || lowRam || reducedBySystem -> GlassMode.SOLID
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> GlassMode.REFRACTIVE
        else -> GlassMode.BLURRED
    }
}

/** One UI: Bedienungshilfen → Transparenz und Unschärfe reduzieren. */
private const val SAMSUNG_REDUCE_TRANSPARENCY = "accessibility_reduce_transparency"
private const val DISABLE_WINDOW_BLURS = "disable_window_blurs"

private fun ContentResolver.reducesTransparency(): Boolean = try {
    Settings.System.getInt(this, SAMSUNG_REDUCE_TRANSPARENCY, 0) == 1 ||
        Settings.Global.getInt(this, DISABLE_WINDOW_BLURS, 0) == 1
} catch (_: SecurityException) {
    // Nicht jedes System gibt die Einstellung für Apps frei. Der Schalter in der App bleibt.
    false
}

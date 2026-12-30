package liquidglass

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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow as ComposeShadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

/** Farben, die das Glas braucht. Die Werte für helles und dunkles Glas sind erprobt, Akzent und Schrift kommen aus der App. */
@Immutable
data class GlassColors(
    val isDark: Boolean,
    val accent: Color,
    val onAccent: Color,
    val ink: Color,
    val inkSoft: Color,
    val well: Color,
    val hairline: Color = ink.copy(alpha = 0.12f),
    /** Füllung bei klarer Einstellung. Wenig Deckkraft, sonst sieht man keine Brechung. */
    val glassClear: Color = if (isDark) Color(0x470C1214) else Color(0x47F7FAFA),
    val glassTinted: Color = if (isDark) Color(0xE0121A1D) else Color(0xDDF7FAFA),
    val glassSolid: Color = if (isDark) Color(0xFF1A2326) else Color(0xFFF8FAFA),
    val glassEdge: Color = if (isDark) Color(0x66000000) else Color(0x24081014),
)

val LocalGlassColors = staticCompositionLocalOf<GlassColors> { error("LiquidGlassTheme fehlt") }

/** Einmal um die ganze App legen, innerhalb des eigenen Themes. */
@Composable
fun LiquidGlassTheme(colors: GlassColors, settings: GlassSettings = GlassSettings(), content: @Composable () -> Unit) {
    val calm = rememberReducedMotion()
    CompositionLocalProvider(
        LocalGlassColors provides colors,
        LocalGlass provides GlassEnvironment(backdrop = null, mode = rememberGlassMode(settings), tint = settings.tint),
        LocalReducedMotion provides calm,
        LocalLight provides rememberLight(calm),
        content = content,
    )
}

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
    // Solange sich etwas bewegt, soll der Bildschirm mit voller Rate laufen. In Ruhe zeichnet die App nichts.
    Box(modifier.fillMaxSize().preferredFrameRate(FrameRateCategory.High)) {
        Box(
            modifier = Modifier.matchParentSize().layerBackdrop(backdrop),
            content = content,
        )
        CompositionLocalProvider(LocalGlass provides environment) { overlay() }
    }
}

/** Inhalt auf dichtem Glas. Bedienelemente darin sind getönt, brechen aber nicht die Seite unter dem Glas. */
@Composable
fun OnGlass(content: @Composable () -> Unit) {
    val current = LocalGlass.current
    CompositionLocalProvider(LocalGlass provides GlassEnvironment(null, current.mode, current.tint), content = content)
}

enum class GlassWeight(
    internal val blur: Dp,
    internal val lensHeight: Dp,
    internal val lensAmount: Dp,
    /** So viel wächst die Fläche unter dem Finger. */
    internal val swell: Float,
    /** Leuchten unter dem Finger. Große Flächen würden sonst überstrahlen. */
    internal val glow: Float,
) {
    /** Knöpfe und kleine Leisten. */
    CONTROL(blur = 5.dp, lensHeight = 14.dp, lensAmount = 26.dp, swell = 7f, glow = 1f),

    /** Tab-Leiste und größere schwebende Flächen. */
    BAR(blur = 9.dp, lensHeight = 20.dp, lensAmount = 38.dp, swell = 5f, glow = 0.42f),

    /** Sheets tragen Text und streuen deshalb am stärksten. */
    SHEET(blur = 40.dp, lensHeight = 22.dp, lensAmount = 34.dp, swell = 0f, glow = 0f),
}

/**
 * Legt eine Glasfläche unter den Inhalt und beschneidet ihn auf [shape].
 *
 * Mit [liquid] reagiert sie auf Berührung. [tint] färbt das Glas, etwa für die Hauptaktion.
 * Im ruhigen Inhalt gibt es nichts zu brechen, dort bleiben Farbe, Glanzkante und Bewegung.
 */
fun Modifier.glass(
    shape: CornerBasedShape,
    weight: GlassWeight = GlassWeight.CONTROL,
    liquid: Liquid? = null,
    tint: Color = Color.Unspecified,
    elevated: Boolean = true,
    /** Nimmt das fertige Glas auf, damit ein Tropfen darauf es noch einmal brechen kann. */
    export: LayerBackdrop? = null,
    layer: (GraphicsLayerScope.() -> Unit)? = null,
): Modifier = composed {
    val colors = LocalGlassColors.current
    val environment = LocalGlass.current
    val light = LocalLight.current
    val tinted = tint != Color.Unspecified
    val deform: (GraphicsLayerScope.() -> Unit)? = if (liquid == null && layer == null) null else {
        {
            layer?.invoke(this)
            liquid?.run { deform(weight.swell) }
        }
    }
    if (environment.mode == GlassMode.SOLID || environment.backdrop == null && !tinted) {
        return@composed (if (deform == null) this else graphicsLayer(deform)).solidGlass(shape, colors, tint, elevated, liquid)
    }
    // Je mehr Text eine Fläche trägt, desto dichter ist sie auch bei klarer Einstellung.
    val floor = when (weight) {
        GlassWeight.CONTROL -> 0f
        GlassWeight.BAR -> 0.28f
        GlassWeight.SHEET -> 0.70f
    }
    val fill = when {
        !tinted -> lerp(colors.glassClear, colors.glassTinted, floor + (1f - floor) * environment.tint)
        // Über Inhalten schimmert es durch die Farbe, auf ruhigem Grund bleibt sie satt.
        environment.backdrop != null -> tint.copy(alpha = tint.alpha * 0.86f)
        else -> tint
    }
    val refractive = environment.mode == GlassMode.REFRACTIVE
    val see = environment.backdrop ?: emptyBackdrop()
    drawBackdrop(
        backdrop = see,
        shape = { shape },
        effects = {
            if (environment.backdrop == null) return@drawBackdrop
            vibrancy()
            blur((if (refractive) weight.blur else weight.blur * 1.6f).toPx())
            if (refractive) {
                // Unter dem Finger wölbt sich das Glas stärker und bricht deshalb mehr.
                val curve = (liquid?.presence ?: 1f) * (1f + 0.35f * (liquid?.activity ?: 0f))
                lens(weight.lensHeight.toPx() * curve, weight.lensAmount.toPx() * curve, depthEffect = true)
            }
        },
        highlight = { Highlight.Default.copy(alpha = if (colors.isDark) 0.75f else 1f, style = light.style()) },
        shadow = {
            if (!elevated) null else {
                Shadow(radius = 22.dp, offset = DpOffset(0.dp, 6.dp), color = Color.Black.copy(alpha = if (colors.isDark) 0.34f else 0.13f))
            }
        },
        innerShadow = { InnerShadow(radius = 5.dp, offset = DpOffset(0.dp, 0.dp), color = colors.glassEdge) },
        layerBlock = deform,
        exportedBackdrop = export,
        onDrawSurface = {
            drawRect(fill)
            liquid?.run { glow(weight.glow * if (colors.isDark) 0.60f else 0.75f) }
        },
    ).clip(shape)
}

private fun Modifier.solidGlass(shape: CornerBasedShape, colors: GlassColors, tint: Color, elevated: Boolean, liquid: Liquid?): Modifier {
    val tinted = tint != Color.Unspecified
    val shadow = if (!elevated) Modifier else Modifier.dropShadow(
        shape,
        ComposeShadow(
            radius = 18.dp,
            color = Color.Black,
            offset = DpOffset(0.dp, 5.dp),
            alpha = if (colors.isDark) 0.32f else 0.11f,
        ),
    )
    return then(shadow)
        .clip(shape)
        .background(if (tinted) tint else colors.glassSolid)
        .drawBehind { liquid?.run { glow(0.45f) } }
        .then(if (tinted) Modifier else Modifier.border(1.dp, colors.hairline, shape))
}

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

package liquidglass

import android.app.ActivityManager
import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.background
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
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.Shadow

/** Farben, die das Glas braucht. Die Werte für helles und dunkles Glas sind abgestimmt, Akzent und Schrift kommen aus der App. */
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
)

val LocalGlassColors = staticCompositionLocalOf<GlassColors> { error("LiquidGlassTheme fehlt") }

/** Einmal um die ganze App legen, innerhalb des eigenen Themes. */
@Composable
fun LiquidGlassTheme(colors: GlassColors, settings: GlassSettings = GlassSettings(), content: @Composable () -> Unit) {
    val calm = rememberReducedMotion()
    CompositionLocalProvider(
        LocalGlassColors provides colors,
        LocalGlass provides GlassEnvironment(backdrop = null, mode = rememberGlassMode(settings), tint = settings.tint, overWallpaper = settings.overWallpaper),
        LocalReducedMotion provides calm,
        content = content,
    )
}

/** Vorgaben des Nutzers für das Glas der Oberfläche. */
@Immutable
data class GlassSettings(
    /** 0 = klar, 1 = stark getönt. */
    val tint: Float = 0.45f,
    val reduceTransparency: Boolean = false,
    /** Das echte Hintergrundbild scheint durch das Fenster. Glas lässt es dann durch, obwohl es seine Farben nicht kennt. */
    val overWallpaper: Boolean = false,
)

enum class GlassMode {
    /** Brechung und Spiegelung mit [optics]. */
    REFRACTIVE,

    /** Nur Unschärfe, für Geräte ohne Laufzeit-Shader. */
    BLURRED,

    /** Deckende Fläche. */
    SOLID,
}

@Immutable
internal class GlassEnvironment(val backdrop: Backdrop?, val mode: GlassMode, val tint: Float, val overWallpaper: Boolean = false)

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
    val environment = remember(backdrop, current) {
        GlassEnvironment(backdrop.takeIf { current.mode != GlassMode.SOLID }, current.mode, current.tint, current.overWallpaper)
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
    CompositionLocalProvider(LocalGlass provides GlassEnvironment(null, current.mode, current.tint, current.overWallpaper), content = content)
}

enum class GlassWeight(
    internal val blur: Dp,
    internal val bevel: Dp,
    internal val depth: Dp,
    /** So viel wächst die Fläche unter dem Finger. */
    internal val swell: Float,
    /** Mindestdichte. Je mehr Text eine Fläche trägt, desto dichter ist sie auch bei klarer Einstellung. */
    internal val density: Float,
) {
    /** Knöpfe und kleine Leisten. */
    CONTROL(blur = 3.dp, bevel = 16.dp, depth = 24.dp, swell = 7f, density = 0.12f),

    /** Tab-Leiste und größere schwebende Flächen. */
    BAR(blur = 5.dp, bevel = 24.dp, depth = 34.dp, swell = 5f, density = 0.28f),

    /** Felder und Blätter, die aus einem Element wachsen: klares Glas, gerade dicht genug für Text. */
    PANEL(blur = 16.dp, bevel = 26.dp, depth = 36.dp, swell = 0f, density = 0.50f),

    /** Feste Tafeln mit Text und Aktionen. Sie streuen am stärksten. */
    SHEET(blur = 40.dp, bevel = 26.dp, depth = 30.dp, swell = 0f, density = 0.70f),
}

/**
 * Legt eine Glasfläche unter den Inhalt und beschneidet ihn auf [shape].
 *
 * Mit [liquid] reagiert sie auf Berührung. [tint] färbt das Glas, etwa für die Hauptaktion.
 * Im ruhigen Inhalt gibt es nichts zu brechen, dort bleiben Farbe und Bewegung.
 */
fun Modifier.glass(
    shape: CornerBasedShape,
    weight: GlassWeight = GlassWeight.CONTROL,
    liquid: Liquid? = null,
    tint: Color = Color.Unspecified,
    elevated: Boolean = true,
    /** Nimmt das fertige Glas auf, damit ein Tropfen darauf es noch einmal brechen kann. */
    export: LayerBackdrop? = null,
    /** Anteil der Unschärfe. Entstehendes Glas ist noch klar und wird erst mit der Größe trüb. */
    haze: () -> Float = { 1f },
    layer: (GraphicsLayerScope.() -> Unit)? = null,
): Modifier = composed {
    val colors = LocalGlassColors.current
    val environment = LocalGlass.current
    liquid?.origin?.shape = shape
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
    val dense = weight.density + (1f - weight.density) * environment.tint
    val refractive = environment.mode == GlassMode.REFRACTIVE && environment.backdrop != null
    val tone = glassTone(weight, environment, colors, tint)
    val fill = when {
        !tinted -> lerp(colors.glassClear, colors.glassTinted, dense)
        // Über Inhalten schimmert es durch die Farbe, auf ruhigem Grund bleibt sie satt.
        environment.backdrop != null -> tint.copy(alpha = tint.alpha * 0.86f)
        else -> tint
    }
    drawBackdrop(
        backdrop = environment.backdrop ?: emptyBackdrop(),
        shape = { shape },
        effects = {
            if (environment.backdrop == null) return@drawBackdrop
            if (refractive) {
                // Unter dem Finger wölbt sich das Glas stärker und bricht deshalb mehr.
                val curve = (liquid?.presence ?: 1f).coerceAtLeast(0f) * (1f + 0.45f * (liquid?.activity ?: 0f))
                val own = haze()
                optics(weight.bevel, weight.depth * curve, if (own < 1f) glassTone(weight, environment, colors, tint, own) else tone, zoom = 1f + 0.03f * (liquid?.activity ?: 0f)) { blur(weight.blur.toPx() * own) }
            } else {
                vibrancy()
                blur((weight.blur * 2f).toPx())
            }
        },
        highlight = null,
        shadow = {
            if (!elevated) null else {
                Shadow(radius = 24.dp, offset = DpOffset(0.dp, 7.dp), color = Color.Black.copy(alpha = if (colors.isDark) 0.30f else 0.13f))
            }
        },
        layerBlock = deform,
        exportedBackdrop = export,
        onDrawSurface = {
            if (!refractive) {
                drawRect(fill)
                liquid?.run { brighten() }
            }
        },
    ).clip(shape)
}

/** Farbe und Dichte für [weight] nach den Vorgaben des Nutzers. */
internal fun glassTone(weight: GlassWeight, environment: GlassEnvironment, colors: GlassColors, tint: Color = Color.Unspecified, body: Float = 1f): GlassTone {
    val tinted = tint != Color.Unspecified
    // [body] ist 0 bei Glas, das gerade erst entsteht: Es ist fast unsichtbar und gewinnt mit der Größe an Dichte.
    val dense = (weight.density + (1f - weight.density) * environment.tint) * lerp(0.35f, 1f, body)
    return GlassTone(
        transmit = if (colors.isDark) lerp(1f, 0.12f, dense * dense) else lerp(0.86f, 0.10f, dense),
        shade = if (colors.isDark) 1.3f else 0f,
        body = colors.glassTinted.copy(alpha = 1f),
        // Helles Glas hellt auf, ohne die Farben dahinter zu bleichen. Unter langem Text bleibt es ruhiger.
        chroma = if (colors.isDark) 0f else if (weight == GlassWeight.SHEET) 0.25f else 0.6f,
        saturation = if (colors.isDark) 1.4f else 1.15f,
        tint = if (tinted) tint.copy(alpha = tint.alpha * 0.82f) else Color.Transparent,
        mirror = if (tinted) 0f else if (weight == GlassWeight.SHEET) 0.12f else 1f,
        backing = if (environment.overWallpaper) Backing.ABSORB else Backing.OPAQUE,
    )
}

/**
 * Zwei Glaskörper, die ineinanderfließen, etwa ein Feld und der Knopf, zu dem es zurückkehrt. Beide Lagen gelten innerhalb des
 * Elements. Nur mit Laufzeit-Shader, sonst bleibt es leer.
 */
internal fun Modifier.fusedGlass(weight: GlassWeight, fuse: () -> Dp, haze: () -> Float, bodies: () -> Pair<Blob, Blob>): Modifier = composed {
    val colors = LocalGlassColors.current
    val environment = LocalGlass.current
    val backdrop = environment.backdrop
    if (environment.mode != GlassMode.REFRACTIVE || backdrop == null) return@composed this
    drawBackdrop(
        backdrop = backdrop,
        shape = { RectangleGlass },
        effects = {
            val (first, second) = bodies()
            val own = haze()
            fusion(first, second, fuse().toPx(), weight.bevel, weight.depth, glassTone(weight, environment, colors, body = own)) { blur(weight.blur.toPx() * own) }
        },
        highlight = null,
        shadow = null,
    )
}

private val RectangleGlass = RoundedCornerShape(0)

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
        .drawBehind { liquid?.run { brighten() } }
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

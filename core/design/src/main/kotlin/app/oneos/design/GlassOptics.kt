package app.oneos.design

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.effects.runtimeShaderEffect
import org.intellij.lang.annotations.Language

/** Farbe und Dichte des Glases. Ohne Angaben ist es völlig klar. */
internal class GlassTone(
    /** Anteil des Lichts, der durchkommt. Der Rest kommt aus [body]. */
    val transmit: Float = 1f,
    val body: Color = Color.Transparent,
    /** 1 hebt nur die Helligkeit an und lässt die Farben dahinter stehen, 0 mischt sie mit [body]. */
    val chroma: Float = 0f,
    /** Dämpft Helles stärker als satte Farben. So bleibt helle Schrift über Weiß lesbar, ohne dass das Glas stumpf wird. */
    val shade: Float = 0f,
    val saturation: Float = 1f,
    /** Farbe der Hauptaktion, ihre Deckkraft ist die Stärke der Tönung. */
    val tint: Color = Color.Transparent,
    /** Wie stark sich die Umgebung im Rand spiegelt. Dichtes und getöntes Glas spiegelt kaum, sonst sähe es umrandet aus. */
    val mirror: Float = 1f,
    /** Am Bildschirmrand streut die Unschärfe ins Leere. Deckendes Glas gleicht das aus, statt durchzuscheinen. */
    val opaque: Boolean = false,
)

/**
 * Bricht und spiegelt, was wirklich hinter und neben dem Glas liegt. Es wird nichts aufgemalt: keine Kante, kein Glanz.
 * Über ruhigem Grund verschwindet der Rand deshalb, neben Farben leuchtet er in ihnen.
 */
internal fun BackdropEffectScope.optics(
    /** Breite der Wölbung am Rand. */
    bevel: Dp,
    /** Dicke des Glases samt Abstand zum Grund. Sie bestimmt, wie weit das Bild wandert. */
    depth: Dp,
    tone: GlassTone = CLEAR,
    /** Vergrößerung der Mitte. */
    zoom: Float = 1f,
    /** Wird vor der Brechung angewendet und kennt damit auch die Umgebung, die sich im Rand spiegelt. */
    before: BackdropEffectScope.() -> Unit = {},
) {
    val corners = (shape as? CornerBasedShape) ?: return
    val limit = size.minDimension / 2
    val start = corners.topStart.toPx(size, this).coerceAtMost(limit)
    val end = corners.topEnd.toPx(size, this).coerceAtMost(limit)
    val bottomStart = corners.bottomStart.toPx(size, this).coerceAtMost(limit)
    val bottomEnd = corners.bottomEnd.toPx(size, this).coerceAtMost(limit)
    val ltr = layoutDirection == LayoutDirection.Ltr
    val reach = REACH.toPx()
    padding = reach
    before()
    val origin = padding.toInt().toFloat()
    runtimeShaderEffect("GlassOptics", OPTICS, "content") {
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("origin", origin, origin)
        setFloatUniform("radii", if (ltr) start else end, if (ltr) end else start, if (ltr) bottomEnd else bottomStart, if (ltr) bottomStart else bottomEnd)
        setFloatUniform("bevel", bevel.toPx().coerceAtLeast(0.01f))
        setFloatUniform("depth", depth.toPx())
        setFloatUniform("reach", reach)
        setFloatUniform("zoom", zoom)
        setFloatUniform("transmit", tone.transmit)
        setFloatUniform("chroma", tone.chroma)
        setFloatUniform("mirror", tone.mirror)
        setFloatUniform("opaque", if (tone.opaque) 1f else 0f)
        setFloatUniform("shade", tone.shade)
        setFloatUniform("saturation", tone.saturation)
        setFloatUniform("body", tone.body.red, tone.body.green, tone.body.blue)
        setFloatUniform("tint", tone.tint.red, tone.tint.green, tone.tint.blue, tone.tint.alpha)
    }
}

private val CLEAR = GlassTone()

/** So weit neben dem Glas sieht der Rand noch seine Umgebung. */
private val REACH = 22.dp

@Language("AGSL")
private const val OPTICS = """
uniform shader content;
uniform float2 size;
uniform float2 origin;
uniform float4 radii;
uniform float bevel;
uniform float depth;
uniform float reach;
uniform float zoom;
uniform float transmit;
uniform float chroma;
uniform float mirror;
uniform float opaque;
uniform float shade;
uniform float saturation;
uniform float3 body;
uniform float4 tint;

const float3 LUMA = float3(0.2126, 0.7152, 0.0722);

// Neben dem aufgenommenen Bereich liegt nichts. Dort zählt, was direkt unter der Stelle ist.
float3 look(float2 p, float4 here) {
    float4 c = content.eval(p / zoom + size * 0.5 + origin);
    return c.rgb + here.rgb * (1.0 - c.a);
}

// Wie weit ein senkrechter Blick beim Eintritt ins Glas zur Seite abgelenkt wird (Snellius).
float bend(float ior, float nz, float nxy) {
    float eta = 1.0 / ior;
    float k = eta * nz - sqrt(max(1.0 - eta * eta * (1.0 - nz * nz), 0.0));
    return k * nxy / (eta - k * nz);
}

float3 tone(float3 c, float a) {
    float l = dot(c, LUMA);
    c = max(mix(float3(l), c, saturation), 0.0) / (1.0 + shade * l);
    l = dot(c, LUMA);
    float target = mix(dot(body, LUMA) * a, l, transmit);
    float3 mixed = mix(body * a, c, transmit);
    float3 raised = c + (target - l);
    return mix(mix(mixed, raised, chroma), tint.rgb * a, tint.a);
}

half4 main(float2 coord) {
    float2 middle = size * 0.5;
    float2 p = coord - origin - middle;
    float4 here = content.eval(p / zoom + middle + origin);
    here = mix(here, float4(here.rgb / max(here.a, 0.001), 1.0), opaque);
    float r = p.x < 0.0 ? (p.y < 0.0 ? radii.x : radii.w) : (p.y < 0.0 ? radii.y : radii.z);
    float2 q = abs(p) - middle + r;
    float inside = r - length(max(q, 0.0)) - min(max(q.x, q.y), 0.0);
    float width = min(bevel, max(r, 1.0));
    float u = clamp(1.0 - inside / width, 0.0, 0.995);
    float3 color;
    if (u <= 0.0) {
        color = tone(here.rgb, here.a);
    } else {
        float2 side = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
        float2 n = q.x > 0.0 && q.y > 0.0 ? normalize(q) * side : (q.x > q.y ? float2(side.x, 0.0) : float2(0.0, side.y));
        // Profil zwischen Kreis und Rechteck: Es läuft ohne sichtbaren Knick in die flache Mitte.
        float u2 = u * u;
        float rest = 1.0 - u2 * u2;
        float slope = u2 * u / pow(rest, 0.75);
        float nz = inversesqrt(1.0 + slope * slope);
        float nxy = slope * nz;
        float way = depth * pow(rest, 0.25);
        // Blaues Licht bricht stärker als rotes.
        float3 seen = float3(
            look(p + n * bend(1.46, nz, nxy) * way, here).r,
            look(p + n * bend(1.50, nz, nxy) * way, here).g,
            look(p + n * bend(1.54, nz, nxy) * way, here).b);
        // Je flacher der Blick auf die Fläche, desto mehr spiegelt sie (Fresnel). Gespiegelt wird die echte Umgebung.
        float grazing = 1.0 - nz;
        color = mix(tone(seen, here.a), look(p + n * reach * u, here), grazing * grazing * grazing * mirror);
    }
    return half4(half3(clamp(color, 0.0, here.a)), half(here.a));
}
"""

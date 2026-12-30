package app.oneos.design

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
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
    val backing: Backing = Backing.NONE,
)

/** Was das Glas zeigt, wo in der Aufnahme nichts liegt. */
internal enum class Backing {
    /** Nichts, dort bleibt es durchsichtig. */
    NONE,

    /** Am Bildschirmrand streut die Unschärfe ins Leere. Deckendes Glas gleicht das aus. */
    OPAQUE,

    /** Dahinter liegt etwas, das die App nicht aufnehmen kann, etwa das Hintergrundbild. Das Glas dämpft es nur. */
    ABSORB,
}

/**
 * Bricht und spiegelt, was wirklich hinter und neben dem Glas liegt. Es wird nichts aufgemalt: keine Kante, kein Glanz.
 * Über ruhigem Grund verschwindet der Rand deshalb, neben Farben leuchtet er in ihnen.
 */
internal fun BackdropEffectScope.optics(
    /** Breite der Wölbung am Rand. */
    bevel: Dp,
    /**
     * Dicke des Glases samt Abstand zum Grund. Sie bestimmt, wie weit das Bild wandert.
     * Negativ wirkt der Rand als Zerstreuungslinse: Er zieht herein, was neben dem Glas liegt. Schrift wird dabei gestaucht
     * statt gespiegelt.
     */
    depth: Dp,
    tone: GlassTone = CLEAR,
    /** Vergrößerung der Mitte. */
    zoom: Float = 1f,
    /** Unterschied der Brechung zwischen Rot und Blau, daraus entstehen die Farbsäume. */
    spread: Float = 0.10f,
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
        setFloatUniform("radii", if (ltr) start else end, if (ltr) end else start, if (ltr) bottomEnd else bottomStart, if (ltr) bottomStart else bottomEnd)
        light(size, origin, bevel.toPx(), depth.toPx(), reach, zoom, spread, tone)
    }
}

private val CLEAR = GlassTone()

/** So weit neben dem Glas sieht der Rand noch seine Umgebung. */
private val REACH = 22.dp

/** Ein Teil einer verschmolzenen Fläche, bezogen auf die linke obere Ecke des Elements. */
internal class Blob(val bounds: Rect, val radius: Float)

/**
 * Wie [optics], aber für zwei Körper, die ineinanderfließen. Kommen sie sich näher als [fuse], bildet sich zwischen ihnen ein
 * Hals. Das Element muss beide umschließen, außerhalb bleibt es leer.
 */
internal fun BackdropEffectScope.fusion(
    first: Blob,
    second: Blob,
    fuse: Float,
    bevel: Dp,
    depth: Dp,
    tone: GlassTone,
    before: BackdropEffectScope.() -> Unit = {},
) {
    val reach = REACH.toPx()
    padding = reach
    before()
    val origin = padding.toInt().toFloat()
    fun Blob.body(name: String, shader: com.kyant.backdrop.RuntimeShader) {
        shader.setFloatUniform(name, bounds.center.x, bounds.center.y, bounds.width / 2, bounds.height / 2)
        shader.setFloatUniform("${name}Radius", radius.coerceIn(0f, bounds.minDimension / 2))
    }
    runtimeShaderEffect("GlassFusion", FUSION, "content") {
        first.body("first", this)
        second.body("second", this)
        setFloatUniform("fuse", fuse.coerceAtLeast(0.01f))
        light(size, origin, bevel.toPx(), depth.toPx(), reach, zoom = 1f, spread = 0.12f, tone)
    }
}

private fun com.kyant.backdrop.RuntimeShader.light(
    size: Size,
    origin: Float,
    bevel: Float,
    depth: Float,
    reach: Float,
    zoom: Float,
    spread: Float,
    tone: GlassTone,
) {
    setFloatUniform("size", size.width, size.height)
    setFloatUniform("origin", origin, origin)
    setFloatUniform("bevel", bevel.coerceAtLeast(0.01f))
    setFloatUniform("depth", depth)
    setFloatUniform("reach", reach)
    setFloatUniform("zoom", zoom)
    setFloatUniform("spread", spread)
    setFloatUniform("transmit", tone.transmit)
    setFloatUniform("chroma", tone.chroma)
    setFloatUniform("mirror", tone.mirror)
    setFloatUniform("opaque", if (tone.backing == Backing.OPAQUE) 1f else 0f)
    setFloatUniform("absorb", if (tone.backing == Backing.ABSORB) 1f else 0f)
    setFloatUniform("shade", tone.shade)
    setFloatUniform("saturation", tone.saturation)
    setFloatUniform("body", tone.body.red, tone.body.green, tone.body.blue)
    setFloatUniform("tint", tone.tint.red, tone.tint.green, tone.tint.blue, tone.tint.alpha)
}

/**
 * Biegt den Inhalt einer Glasfläche an deren Rand, solange sie sich formt. [area] ist die Fläche innerhalb der Ebene,
 * [strength] läuft gegen 0, wenn sie steht. Dann ist Text völlig unverzerrt.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun RuntimeShader.bend(area: Rect, radius: Float, bevel: Float, strength: Float): RuntimeShader {
    setFloatUniform("size", area.width, area.height)
    setFloatUniform("origin", area.left, area.top)
    setFloatUniform("radius", radius.coerceIn(0f, area.minDimension / 2))
    setFloatUniform("bevel", bevel.coerceAtLeast(0.01f))
    setFloatUniform("depth", bevel * 1.1f * strength)
    return this
}

@Language("AGSL")
private const val LIGHT = """
uniform shader content;
uniform float2 size;
uniform float2 origin;
uniform float bevel;
uniform float depth;
uniform float reach;
uniform float zoom;
uniform float spread;
uniform float transmit;
uniform float chroma;
uniform float mirror;
uniform float opaque;
uniform float absorb;
uniform float shade;
uniform float saturation;
uniform float3 body;
uniform float4 tint;

const float3 LUMA = float3(0.2126, 0.7152, 0.0722);

// Neben dem aufgenommenen Bereich liegt nichts. Bei deckendem Glas zählt dort, was direkt unter der Stelle ist.
float4 look(float2 p, float4 here) {
    float4 c = content.eval(p / zoom + size * 0.5 + origin);
    return c + here * (1.0 - c.a) * opaque;
}

// Wie weit ein senkrechter Blick beim Eintritt ins Glas zur Seite abgelenkt wird (Snellius).
float bend(float nz, float nxy) {
    float eta = 1.0 / 1.5;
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


// Licht an einer Stelle der Wölbung. n zeigt nach außen, u läuft von der flachen Mitte (0) bis zur Kante (1).
float4 glass(float2 p, float2 n, float u, float4 here) {
    if (u <= 0.0) return float4(tone(here.rgb, max(here.a, absorb)), here.a);
    float4 color;
    // Profil zwischen Kreis und Rechteck: Es läuft ohne sichtbaren Knick in die flache Mitte.
    float u2 = u * u;
    float rest = 1.0 - u2 * u2;
    float slope = u2 * u / pow(rest, 0.75);
    float nz = inversesqrt(1.0 + slope * slope);
    float nxy = slope * nz;
    float way = depth * pow(rest, 0.25);
    // Blaues Licht bricht stärker als rotes.
    float2 shift = n * bend(nz, nxy) * way;
    float4 red = look(p + shift * (1.0 - spread), here);
    float4 green = look(p + shift, here);
    float4 blue = look(p + shift * (1.0 + spread), here);
    float a = (red.a + green.a + blue.a) / 3.0;
    // Je flacher der Blick auf die Fläche, desto mehr spiegelt sie (Fresnel). Gespiegelt wird die echte Umgebung.
    float grazing = 1.0 - nz;
    color = float4(tone(float3(red.r, green.g, blue.b), max(a, absorb)), a);
    if (mirror > 0.0) color = mix(color, look(p + n * reach * u, here), grazing * grazing * grazing * mirror);
    return color;
}

half4 finish(float4 color, float cover) {
    // Was nicht durchkommt, steuert das Glas selbst bei. Deshalb wächst seine Deckung dort, wo nichts aufgenommen wurde.
    color.a = mix(color.a, max(color.a * transmit + 1.0 - transmit, tint.a), absorb);
    color.rgb = clamp(color.rgb, 0.0, color.a);
    return half4(color * cover);
}
"""

@Language("AGSL")
private const val OPTICS = """
$LIGHT
uniform float4 radii;

half4 main(float2 coord) {
    float2 middle = size * 0.5;
    float2 p = coord - origin - middle;
    float4 here = content.eval(p / zoom + middle + origin);
    here = mix(here, float4(here.rgb / max(here.a, 0.001), 1.0), opaque);
    float r = p.x < 0.0 ? (p.y < 0.0 ? radii.x : radii.w) : (p.y < 0.0 ? radii.y : radii.z);
    float2 q = abs(p) - middle + r;
    float inside = r - length(max(q, 0.0)) - min(max(q.x, q.y), 0.0);
    float u = clamp(1.0 - inside / min(bevel, max(r, 1.0)), 0.0, 0.995);
    float2 side = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 n = q.x > 0.0 && q.y > 0.0 ? normalize(q) * side : (q.x > q.y ? float2(side.x, 0.0) : float2(0.0, side.y));
    return finish(glass(p, n, u, here), 1.0);
}
"""

@Language("AGSL")
private const val FUSION = """
$LIGHT
uniform float4 first;
uniform float firstRadius;
uniform float4 second;
uniform float secondRadius;
uniform float fuse;

float hull(float2 p, float4 b, float r) {
    float2 q = abs(p - b.xy) - b.zw + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

// Abstand zur gemeinsamen Oberfläche. Nahe beieinander wölbt sie sich zu einem Hals.
float surface(float2 p) {
    float a = hull(p, first, firstRadius);
    float b = second.z > 0.5 ? hull(p, second, secondRadius) : 1e4;
    float h = max(fuse - abs(a - b), 0.0) / fuse;
    return min(a, b) - h * h * h * fuse / 6.0;
}

half4 main(float2 coord) {
    float2 at = coord - origin;
    float d = surface(at);
    if (d > 1.0) return half4(0.0);
    float2 e = float2(1.0, 0.0);
    float2 slope = float2(surface(at + e.xy) - surface(at - e.xy), surface(at + e.yx) - surface(at - e.yx));
    float2 n = slope / max(length(slope), 0.001);
    float2 p = at - size * 0.5;
    float4 here = content.eval(coord);
    here = mix(here, float4(here.rgb / max(here.a, 0.001), 1.0), opaque);
    float round = min(min(first.z, first.w), bevel);
    float u = clamp(1.0 + d / max(round, 1.0), 0.0, 0.995);
    return finish(glass(p, n, u, here), 1.0 - smoothstep(-0.8, 0.8, d));
}
"""

/** Nur Brechung, ohne Farbe: für Schrift und Symbole auf Glas, das sich gerade formt. */
@Language("AGSL")
internal const val BEND = """
uniform shader content;
uniform float2 size;
uniform float2 origin;
uniform float radius;
uniform float bevel;
uniform float depth;

half4 main(float2 coord) {
    float2 middle = size * 0.5;
    float2 p = coord - origin - middle;
    float2 q = abs(p) - middle + radius;
    float inside = radius - length(max(q, 0.0)) - min(max(q.x, q.y), 0.0);
    if (inside < 0.0) return half4(0.0);
    float u = clamp(1.0 - inside / min(bevel, max(radius, 1.0)), 0.0, 0.995);
    if (u <= 0.0) return content.eval(coord);
    float2 side = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 n = q.x > 0.0 && q.y > 0.0 ? normalize(q) * side : (q.x > q.y ? float2(side.x, 0.0) : float2(0.0, side.y));
    float u2 = u * u;
    float rest = 1.0 - u2 * u2;
    float slope = u2 * u / pow(rest, 0.75);
    float nz = inversesqrt(1.0 + slope * slope);
    float nxy = slope * nz;
    float k = nz / 1.5 - sqrt(max(1.0 - (1.0 - nz * nz) / 2.25, 0.0));
    float shift = k * nxy / (1.0 / 1.5 - k * nz) * depth * pow(rest, 0.25);
    return content.eval(coord + n * shift);
}
"""

package app.oneos.design

import android.os.SystemClock
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize

/** Ein Element, aus dem etwas herauswachsen kann. Solange das Gewachsene offen ist, ist es selbst verschwunden. */
@Stable
class Origin internal constructor() {
    private var coordinates: LayoutCoordinates? = null
    private var last: Rect? = null
    internal var shape: CornerBasedShape = CapsuleShape

    /** 1, solange die Fläche woanders gebraucht wird. */
    internal var lent by mutableFloatStateOf(0f)

    /** Lage im Fenster. Ist das Element inzwischen weg, zählt, wo es zuletzt war. */
    internal fun bounds(): Rect? {
        val now = coordinates?.takeIf { it.isAttached }
        if (now != null) last = Rect(now.positionInWindow(), now.size.toSize())
        return last?.takeIf { it.width > 0f && it.height > 0f }
    }

    internal fun corner(size: Size, density: Density): Float = shape.topStart.toPx(size, density).coerceAtMost(size.minDimension / 2)

    internal fun placed(at: LayoutCoordinates) {
        coordinates = at
    }
}

/**
 * Merkt sich, was zuletzt berührt wurde. Blätter und Seiten fragen beim Öffnen danach und wachsen aus genau diesem Element,
 * ohne dass eine Ansicht etwas übergeben muss.
 */
@Stable
class Origins internal constructor() {
    private var latest: Origin? = null
    private var at = 0L

    internal fun touched(origin: Origin) {
        origin.bounds()
        latest = origin
        at = SystemClock.uptimeMillis()
    }

    /** Was lange nach der Berührung erscheint, hat mit ihr nichts zu tun. */
    internal fun take(): Origin? = latest?.takeIf { SystemClock.uptimeMillis() - at < FRESH_MILLIS }

    private companion object {
        const val FRESH_MILLIS = 2_500L
    }
}

internal val LocalOrigins = staticCompositionLocalOf { Origins() }

/** Legt fest, welche Fläche als Ursprung gilt, wenn die Berührung auf einem größeren Element liegt. */
fun Modifier.originOf(liquid: Liquid, shape: CornerBasedShape = CapsuleShape): Modifier {
    liquid.origin.shape = shape
    return onPlaced(liquid.origin::placed)
}

package app.oneos.design

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kyant.backdrop.highlight.HighlightStyle
import kotlin.math.abs
import kotlin.math.roundToInt

/** Richtung, aus der das Licht auf alle Glaskanten fällt. Neigt man das Handy, wandern die Glanzkanten mit. */
@Stable
internal class Light {
    var angle by mutableFloatStateOf(REST)
        private set
    private var smooth = REST

    fun style() = HighlightStyle.Default(angle = angle)

    /** [tilt] ist die Neigung zur Seite, -1 bis 1. */
    fun lean(tilt: Float) {
        smooth += (REST + tilt * RANGE - smooth) * 0.12f
        // Kleine Schwankungen der Hand sollen nicht jedes Mal alles neu zeichnen.
        val step = (smooth / STEP).roundToInt() * STEP
        if (abs(step - angle) >= STEP) angle = step
    }

    private companion object {
        const val REST = 45f
        const val RANGE = 70f
        const val STEP = 2.5f
    }
}

internal val LocalLight = staticCompositionLocalOf { Light() }

@Composable
internal fun rememberLight(calm: Boolean): Light {
    val light = remember { Light() }
    val context = LocalContext.current
    LifecycleResumeEffect(calm, context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY).takeIf { !calm }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) = light.lean(-event.values[0] / SensorManager.GRAVITY_EARTH)

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onPauseOrDispose { manager?.unregisterListener(listener) }
    }
    return light
}

package hrln.interactive.phone2.launcher

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs

/**
 * Which way the phone is held, as degrees of face rotation. The activity is locked to portrait so
 * the grid never re-lays out; the accelerometer reports the physical turn the locked display
 * cannot. Event-driven: a sensor listener fires on change, there is no polling loop.
 */
internal fun deviceTurn(x: Float, y: Float): Float = when {
    abs(x) > abs(y) && x > 0 -> 90f
    abs(x) > abs(y) -> -90f
    y < 0 -> 180f
    else -> 0f
}

@Composable
fun rememberDeviceTurn(): Float {
    val context = LocalContext.current
    var turn by remember { mutableFloatStateOf(0f) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            private var candidate = 0f
            private var stable = 0
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                if (abs(x) < 3f && abs(y) < 3f) return
                val next = deviceTurn(x, y)
                stable = if (next == candidate) stable + 1 else 0
                candidate = next
                if (stable == 3) turn = next
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager.unregisterListener(listener) }
    }
    return turn
}

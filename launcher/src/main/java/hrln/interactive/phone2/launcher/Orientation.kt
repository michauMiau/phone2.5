package hrln.interactive.phone2.launcher

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView

/**
 * The display's physical rotation, live: the activity is locked to portrait, so the configuration
 * never changes, but the display still turns with the device and [DisplayManager.DisplayListener]
 * reports every turn.
 */
@Composable
fun rememberDisplayRotation(): Int {
    val view = LocalView.current
    var rotation by remember { mutableIntStateOf(view.display?.rotation ?: Surface.ROTATION_0) }
    val manager = remember(view) { view.context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager }
    DisposableEffect(manager, view) {
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                rotation = view.display?.rotation ?: Surface.ROTATION_0
            }
        }
        manager.registerDisplayListener(listener, null)
        onDispose { manager.unregisterDisplayListener(listener) }
    }
    return rotation
}

/**
 * How far Home's icon faces turn (degrees) for a display rotation: a quarter turn in landscape so
 * the icons read upright while the grid keeps its portrait positions, upright in portrait and
 * upside-down portrait. Positive is clockwise, as the graphics layer's [androidx.compose.ui.graphics.drawscope.DrawScope] rotation reads.
 */
fun iconFaceRotation(displayRotation: Int): Float = when (displayRotation) {
    Surface.ROTATION_90 -> 90f
    Surface.ROTATION_270 -> -90f
    else -> 0f
}
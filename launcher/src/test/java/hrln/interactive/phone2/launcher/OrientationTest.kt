package hrln.interactive.phone2.launcher

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Test

class OrientationTest {
    @Test
    fun portraitLeavesIconsUpright() {
        assertEquals(0f, iconFaceRotation(Surface.ROTATION_0))
        assertEquals(0f, iconFaceRotation(Surface.ROTATION_180))
    }

    @Test
    fun landscapeTurnsIconsAQuarterTurn() {
        assertEquals(90f, iconFaceRotation(Surface.ROTATION_90))
        assertEquals(-90f, iconFaceRotation(Surface.ROTATION_270))
    }
}
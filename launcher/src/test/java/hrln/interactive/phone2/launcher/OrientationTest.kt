package hrln.interactive.phone2.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class OrientationTest {
    @Test
    fun portraitLeavesIconsUpright() {
        assertEquals(0f, deviceTurn(0f, 9.8f))
    }

    @Test
    fun upsideDownTurnsIconsAround() {
        assertEquals(180f, deviceTurn(0f, -9.8f))
    }

    @Test
    fun landscapeTurnsIconsAQuarterTurn() {
        assertEquals(90f, deviceTurn(9.8f, 0f))
        assertEquals(-90f, deviceTurn(-9.8f, 0f))
    }
}

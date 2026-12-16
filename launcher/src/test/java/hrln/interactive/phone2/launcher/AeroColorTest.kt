package hrln.interactive.phone2.launcher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test

class AeroColorTest {
    @Test
    fun swatchKeepsItsArgb() {
        assertEquals(0xFF2563FF.toInt(), Color(0xFF2563FF).toArgb())
        assertEquals(0xFFFF0000.toInt(), Color(0xFFFF0000).toArgb())
    }
}

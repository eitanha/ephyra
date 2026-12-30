package ephyra.mobile.ui

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class TextStylesTest {
    @Test
    fun `a line is as high as in the design`() = assertEquals(22.dp, Density(1f).heightOf(TextStyles.Body))

    /** Of a text at 200%, Android makes 15 sp 27 dp, and 22 sp only 35 dp */
    @Test
    fun `a line grows with its letters`() {
        val large = object : Density by Density(1f, fontScale = 2f) {
            override fun TextUnit.toDp(): Dp = if (this == TextStyles.Body.fontSize) 27.dp else 35.dp
        }
        assertEquals(27f * 22 / 15, large.heightOf(TextStyles.Body).value, .01f)
    }
}

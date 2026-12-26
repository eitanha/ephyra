package ephyra.tv.components

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

private val Screen = IntSize(960, 540)
private val Menu = IntSize(280, 200)

class AboveButtonTest {
    @Test
    fun `a button on the left has the menu from its left side`() = assertEquals(300, left(IntRect(300, 440, 420, 468)))

    @Test
    fun `a button on the right has the menu to its right side`() = assertEquals(806 - 280, left(IntRect(680, 440, 806, 480)))

    private fun left(button: IntRect) = AboveButton(gap = 8, margin = 24).calculatePosition(button, Screen, LayoutDirection.Ltr, Menu).x
}

package ephyra.shared.images

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class VisibleCardsTest {
    private fun cards(count: Int) = visibleCards(count, cardWidth = 100.dp, gap = 10.dp, edge = 50.dp, screenWidth = 500.dp)

    @Test
    fun `a row starts with as many cards as fit, also in part`() = assertEquals(0..4, cards(count = 20)) // The last one starts at 490

    @Test
    fun `a short row has all of its cards on the screen`() = assertEquals(0..2, cards(count = 3))

    @Test
    fun `a row without cards has none`() = assertEquals(true, cards(count = 0).isEmpty())
}

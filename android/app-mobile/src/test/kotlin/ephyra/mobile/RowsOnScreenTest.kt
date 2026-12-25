package ephyra.mobile

import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.posterLook
import org.junit.Assert.assertEquals
import org.junit.Test

class RowsOnScreenTest {
    /** 260 dp high, with its pictures from 40 dp on, and 40 dp under it */
    private val row = PictureRow(emptyList(), posterLook(120.dp, TextStyles.PosterTitle), title = 40.dp, texts = 40.dp)

    @Test
    fun `a high window has the pictures of two rows`() = assertEquals(2 to true, shown(rows = 3, top = 720, window = 1280))

    @Test
    fun `a phone has those of one, and another row would not be there`() = assertEquals(1 to true, shown(rows = 1, top = 790, window = 914))

    @Test
    fun `a phone on its side has none`() = assertEquals(0 to true, shown(rows = 3, top = 540, window = 412))

    @Test
    fun `a row whose title only just looks in has no pictures there`() = assertEquals(0 to true, shown(rows = 1, top = 880, window = 914))

    @Test
    fun `there is room for more`() {
        assertEquals(0 to false, shown(rows = 0, top = 790, window = 914))
        assertEquals(1 to false, shown(rows = 1, top = 720, window = 1280))
    }

    private fun shown(rows: Int, top: Int, window: Int) =
        RowsOnScreen(List(rows) { row }, top.dp, between = 40.dp, window.dp).let { it.shown.size to it.isFull }
}

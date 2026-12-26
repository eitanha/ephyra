package ephyra.shared.playback.subtitles

import androidx.media3.common.text.Cue
import org.junit.Assert.assertEquals
import org.junit.Test

/** In a player of 1000 × 500, where nothing may be below 400 */
class SubtitlePositionerTest {
    private val places = SubtitlePositioner(width = 1000, height = 500, floor = 400f)

    @Test
    fun `a text without a place is at the bottom in the middle`() {
        assertEquals(400f to 340f, place(cue()))
    }

    @Test
    fun `no file puts a text below the floor`() {
        for (low in listOf(cue { setLine(.9f, Cue.LINE_TYPE_FRACTION) }, cue { setLine(-1f, Cue.LINE_TYPE_NUMBER) })) {
            assertEquals(340f, SubtitlePositioner(1000, 500, floor = 400f).top(low, TEXT, LINE))
        }
    }

    @Test
    fun `the newer of two texts at the bottom is above the other`() {
        val oldest = places.top(cue { setLine(-1f, Cue.LINE_TYPE_NUMBER) }, TEXT, LINE)
        val newest = places.top(cue { setLine(-2f, Cue.LINE_TYPE_NUMBER) }, TEXT, LINE)

        assertEquals(340f to 280f, oldest to newest)
    }

    @Test
    fun `a text at the top stays there, and takes no room from the one at the bottom`() {
        val above = cue { setLine(.08f, Cue.LINE_TYPE_FRACTION).setLineAnchor(Cue.ANCHOR_TYPE_START) }

        assertEquals(40f to 340f, places.top(above, TEXT, LINE) to places.top(cue(), TEXT, LINE))
        assertEquals(60f, places.top(cue { setLine(2f, Cue.LINE_TYPE_NUMBER) }, TEXT, LINE))
    }

    @Test
    fun `a text at a side begins or ends there, and never leaves the player`() {
        assertEquals(80f, places.left(cue { setPosition(.08f).setPositionAnchor(Cue.ANCHOR_TYPE_START) }, WIDE))
        assertEquals(720f, places.left(cue { setPosition(.92f).setPositionAnchor(Cue.ANCHOR_TYPE_END) }, WIDE))
        assertEquals(800f, places.left(cue { setPosition(.99f).setPositionAnchor(Cue.ANCHOR_TYPE_MIDDLE) }, WIDE))
    }

    private fun place(cue: Cue) = places.left(cue, WIDE) to places.top(cue, TEXT, LINE)

    private fun cue(with: Cue.Builder.() -> Cue.Builder = { this }) = Cue.Builder().setText("A line").with().build()

    private companion object {
        const val WIDE = 200f
        const val TEXT = 60f
        const val LINE = 30f
    }
}

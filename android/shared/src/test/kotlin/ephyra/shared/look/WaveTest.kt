package ephyra.shared.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveTest {
    @Test
    fun `every shape is at rest when the page opens`() {
        for (place in listOf(0f, .5f, 1f)) assertEquals(.34f, waveAlpha(0, left = place, top = place), 0f)
    }

    @Test
    fun `a shape gets bright, goes back to rest, and does so again`() {
        val corner = listOf(672L, 1_344L, 2_000L, 2_400L + 672L).map { waveAlpha(it, left = 0f, top = 0f) }
        assertEquals(listOf(1f, .34f, .34f, 1f), corner)
    }

    @Test
    fun `the wave comes from the left, and from above`() {
        val first = waveAlpha(400, left = 0f, top = 0f)
        assertTrue(first > waveAlpha(400, left = .2f, top = 0f))
        assertTrue(first > waveAlpha(400, left = 0f, top = .2f))
    }
}

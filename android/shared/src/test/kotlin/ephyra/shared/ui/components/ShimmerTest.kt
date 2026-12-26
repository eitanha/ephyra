package ephyra.shared.ui.components

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShimmerTest {
    @Test
    fun `every shape is at rest when the page opens`() {
        for (place in listOf(0f, .5f, 1f)) assertEquals(.34f, shimmerAlpha(Duration.ZERO, left = place, top = place), 0f)
    }

    @Test
    fun `a shape gets bright, goes back to rest, and does so again`() {
        val corner = listOf(672, 1_344, 2_000, 2_400 + 672).map { shimmerAlpha(it.milliseconds, left = 0f, top = 0f) }
        assertEquals(listOf(1f, .34f, .34f, 1f), corner)
    }

    @Test
    fun `the wave comes from the left, and from above`() {
        val first = shimmerAlpha(400.milliseconds, left = 0f, top = 0f)
        assertTrue(first > shimmerAlpha(400.milliseconds, left = .2f, top = 0f))
        assertTrue(first > shimmerAlpha(400.milliseconds, left = 0f, top = .2f))
    }
}

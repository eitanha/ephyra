package ephyra.mobile.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextInTest {
    private val hour = 3_600_000L

    @Test
    fun `the next episode is announced shortly before the end`() {
        assertNull(nextIn(hour - 15_001, hour, speed = 1f))
        assertEquals(15, nextIn(hour - 15_000, hour, speed = 1f))
        assertEquals(1, nextIn(hour - 1, hour, speed = 1f))
        assertEquals(0, nextIn(hour + 50, hour, speed = 1f))
    }

    @Test
    fun `it counts the time that the user waits`() = assertEquals(10, nextIn(hour - 20_000, hour, speed = 2f))

    @Test
    fun `a film of unknown length has no end to announce`() = assertNull(nextIn(5_000, 0, speed = 1f))
}

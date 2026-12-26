package ephyra.mobile.player

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextInTest {
    private val hour = 1.hours

    @Test
    fun `the next episode is announced shortly before the end`() {
        assertNull(nextIn(hour - 15_001.milliseconds, hour, speed = 1f))
        assertEquals(15, nextIn(hour - 15.seconds, hour, speed = 1f))
        assertEquals(1, nextIn(hour - 1.milliseconds, hour, speed = 1f))
        assertEquals(0, nextIn(hour + 50.milliseconds, hour, speed = 1f))
    }

    @Test
    fun `it counts the time that the user waits`() = assertEquals(10, nextIn(hour - 20.seconds, hour, speed = 2f))

    @Test
    fun `a film of unknown length has no end to announce`() = assertNull(nextIn(5.seconds, Duration.ZERO, speed = 1f))
}

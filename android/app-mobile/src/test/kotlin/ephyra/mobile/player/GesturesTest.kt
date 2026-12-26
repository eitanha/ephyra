package ephyra.mobile.player

import androidx.compose.ui.geometry.Offset
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GesturesTest {
    private val player = player()
    private val gestures = Gestures(player, ControlsState(player) { 60.seconds }, emptyMap())

    @Test
    fun `the ripple of a skip lasts as long as its sign`() {
        skip(Side.Right)
        assertEquals(10.seconds, gestures.skipped)
        assertEquals(Side.Right, gestures.ripple?.side)

        gestures.endSkip()
        assertNull(gestures.skipped)
        assertNull(gestures.ripple)
    }

    @Test
    fun `each further tap has a ripple of its own, also at the same place`() {
        skip(Side.Right)
        val first = gestures.ripple
        skip(Side.Right)

        assertEquals(20.seconds, gestures.skipped)
        assertNotEquals(first, gestures.ripple)
    }

    @Test
    fun `a skip the other way counts anew and has its ripple there`() {
        skip(Side.Right)
        skip(Side.Left)

        assertEquals((-10).seconds, gestures.skipped)
        assertEquals(Side.Left, gestures.ripple?.side)
    }

    private fun skip(side: Side) = gestures.skip(side, Offset.Zero, interval = 10.seconds)
}

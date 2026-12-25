package ephyra.mobile.player

import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class GesturesTest {
    private val player = player()
    private val gestures = Gestures(player, ControlsState(player) { 60_000 }, emptyMap())

    @Test
    fun `the ripple of a skip lasts as long as its sign`() {
        assertEquals(listOf("press"), ripples(Side.Right) { skip(Side.Right) })
        assertEquals(listOf("release"), ripples(Side.Right) { gestures.endSkip() })
    }

    @Test
    fun `each further tap has a ripple of its own`() =
        assertEquals(listOf("press", "release", "press"), ripples(Side.Right) { repeat(2) { skip(Side.Right) } })

    @Test
    fun `a skip the other way ends the ripple of the first`() {
        skip(Side.Right)
        assertEquals(listOf("release"), ripples(Side.Right) { skip(Side.Left) })
    }

    private fun skip(side: Side) = gestures.skip(side, Offset.Zero, seconds = 10)

    /** What happens to the ripples at this [side] during [action] */
    private fun ripples(side: Side, action: () -> Unit) = buildList {
        runBlocking {
            val seen = launch(Dispatchers.Unconfined) {
                gestures.skips.getValue(side).interactions.collect { add(if (it is PressInteraction.Press) "press" else "release") }
            }
            action()
            seen.cancel()
        }
    }
}

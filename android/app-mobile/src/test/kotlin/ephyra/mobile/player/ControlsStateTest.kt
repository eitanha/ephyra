package ephyra.mobile.player

import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlsStateTest {
    private val controls = ControlsState(player()) { 60.seconds }

    @Test
    fun `Back leaves the player when nothing is open`() = assertFalse(controls.backStays)

    @Test
    fun `Back closes a panel first`() {
        controls.open(PlayerPanel.Speed)
        assertTrue(controls.backStays)

        controls.back()
        assertNull(controls.panel)
        assertFalse(controls.backStays)
    }

    @Test
    fun `Back does not leave a locked player, but shows how to unlock it`() {
        controls.lock()
        controls.hide()
        controls.back()

        assertTrue(controls.shown)
        assertTrue(controls.locked)
        assertTrue(controls.backStays)
    }

    @Test
    fun `the controls stay under a finger that seeks`() {
        controls.seek(.5f)
        controls.showOrHide()
        controls.hide()

        assertTrue(controls.shown)
        assertEquals(30.seconds, controls.markPosition)
    }

    @Test
    fun `a finger that comes down while the controls go away brings them back`() {
        controls.hide()
        controls.seek(.5f)

        assertTrue(controls.shown)
    }

    @Test
    fun `without a length nobody can seek`() {
        val controls = ControlsState(player()) { null }
        controls.seek(.5f)

        assertFalse(controls.seeking)
    }
}

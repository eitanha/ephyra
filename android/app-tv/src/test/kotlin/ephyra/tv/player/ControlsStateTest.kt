package ephyra.tv.player

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import ephyra.core.Intro
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ControlsStateTest {
    private val player = FakePlayer(position = 60.seconds)
    private var remoteAt: FocusRequester? = null
    private val controls = ControlsState(player, length = { 100.seconds }, moveTo = { remoteAt = it })

    @Test
    fun `OK pauses with the controls, and plays without them`() {
        press(Key.DirectionCenter)
        assertFalse(player.isPlaying)
        assertTrue(controls.shown)
        assertEquals(controls.playButton, remoteAt)

        assertFalse("the button gets it", press(Key.DirectionCenter))
        controls.playOrPause()
        assertTrue(player.isPlaying)
        assertFalse(controls.shown)
    }

    @Test
    fun `the rest of a held OK does nothing more`() {
        press(Key.DirectionCenter)
        assertTrue(press(Key.DirectionCenter, repeats = 1))
        assertFalse(player.isPlaying)
    }

    @Test
    fun `no key does anything before the film is open`() {
        assertTrue(controls.handle(KeyPress(Key.DirectionRight), open = false, next = null))
        assertFalse(controls.shown)
        assertTrue(player.isPlaying)
    }

    @Test
    fun `seeking only moves the mark, until OK goes on from there`() {
        press(Key.DirectionRight)
        assertEquals(70.seconds, controls.markPosition)
        assertEquals(controls.bar, remoteAt)
        assertEquals(60.seconds, player.position)
        assertFalse(player.isPlaying)

        controls.playOrPause()
        assertEquals(70.seconds, player.position)
        assertTrue(player.isPlaying)
        assertFalse(controls.seeking)
    }

    @Test
    fun `Back ends seeking where the film was`() {
        press(Key.DirectionLeft)
        controls.back()

        assertEquals(60.seconds, player.position)
        assertTrue(player.isPlaying)
    }

    @Test
    fun `the mark goes faster while the key is held, and stays in the film`() {
        controls.seek(-1, repeat = 8)
        assertEquals(40.seconds, controls.markPosition)
        controls.seek(-1, repeat = 100)
        assertEquals(Duration.ZERO, controls.markPosition)
    }

    @Test
    fun `the controls go a while after the last key`() = runTest {
        hideLater()
        press(Key.DirectionDown)
        later(4.seconds)
        press(Key.DirectionDown)
        later(4.seconds)
        assertTrue(controls.shown)

        later(2.seconds)
        assertFalse(controls.shown)
    }

    @Test
    fun `the controls stay while the film is paused, and while a menu is open`() = runTest {
        hideLater()
        press(Key.DirectionCenter)
        later(60.seconds)
        assertTrue("paused", controls.shown)

        controls.playOrPause()
        press(Key.DirectionDown)
        controls.inMenu = true
        later(60.seconds)
        assertTrue("in a menu", controls.shown)

        controls.inMenu = false
        later(6.seconds)
        assertFalse(controls.shown)
    }

    @Test
    fun `OK skips the intro while that is offered, and the remote goes on to Play`() = runTest {
        controls.onSkip = true
        backgroundScope.launch { controls.watchIntro(Intro(50.seconds.toJavaDuration(), 90.seconds.toJavaDuration())) }
        runCurrent()
        assertTrue(controls.offersSkip)

        press(Key.DirectionCenter)
        assertEquals(90.seconds, player.position)
        assertFalse(controls.offersSkip)
        assertEquals(controls.playButton, remoteAt)
        assertNull(controls.seekTo)
    }

    private fun press(key: Key, repeats: Int = 0) = controls.handle(KeyPress(key, repeats = repeats), open = true, next = null)

    private fun TestScope.hideLater() {
        backgroundScope.launch { controls.hideLater { player.isPlaying } }
        runCurrent()
    }

    /** Compose tells its state to others once per frame, and there are none here */
    private fun TestScope.later(time: Duration) {
        Snapshot.sendApplyNotifications()
        advanceTimeBy(time)
    }
}

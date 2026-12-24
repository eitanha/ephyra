package ephyra.tv.ui

import androidx.compose.runtime.BroadcastFrameClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val STEP = 300

/** How often a held key comes again, in frames */
private const val REPEAT = 3

@OptIn(ExperimentalCoroutinesApi::class)
class MotionTest {
    private val clock = BroadcastFrameClock()
    private val remote = Remote()
    private var frame = 0L

    @Test
    fun `a single press takes its time`() = runTest {
        val motion = motion()
        motion.go(STEP, STEP, further = true)

        val way = frames(motion, 20)
        assertTrue("$way", way.first() > 0)
        assertTrue("$way", way[9] < STEP)
        assertEquals(STEP, way[13])
    }

    @Test
    fun `a held key moves on evenly, in every frame`() = runTest {
        val motion = motion()
        val moves = hold(motion, steps = 12).zipWithNext { a, b -> b - a }.drop(4 * REPEAT) // It starts slower

        assertTrue("$moves", moves.max() - moves.min() <= 3)
        assertEquals(STEP.toDouble(), moves.average() * REPEAT, STEP * .05)
    }

    @Test
    fun `it slows down when the key is let go, and stops at its place`() = runTest {
        val motion = motion()
        val before = hold(motion, steps = 8)
        remote.up()
        motion.go(8 * STEP, STEP, further = true)

        val way = before.takeLast(1) + frames(motion, 60)
        assertStopsSoftly(way, at = 8 * STEP)
    }

    @Test
    fun `it slows down at the last place, also while the key is held`() = runTest {
        val motion = motion()
        val before = hold(motion, steps = 8)
        press(repeats = 9)
        motion.go(9 * STEP, STEP, further = false)

        val way = before.takeLast(1) + frames(motion, 60)
        assertStopsSoftly(way, at = 9 * STEP)
    }

    @Test
    fun `another press on the way does not start from rest again`() = runTest {
        val motion = motion()
        motion.go(STEP, STEP, further = true)
        val (a, b) = frames(motion, 4).takeLast(2)
        motion.go(2 * STEP, STEP, further = true)

        val next = frames(motion, 1).single()
        assertTrue("${b - a}, then ${next - b}", next - b >= (b - a) * .8f)
    }

    /** No frame moves less than half as far as the one before, as long as that can be seen */
    private fun assertStopsSoftly(way: List<Int>, at: Int) {
        val moves = way.zipWithNext { a, b -> b - a }
        assertTrue("$moves", moves.zipWithNext().all { (a, b) -> a < 20 || b >= a / 2 })
        assertEquals(at, way.max())
        assertEquals(at, way.last())
    }

    /** Holds the key for this many steps. Where it is in every frame of that */
    private fun TestScope.hold(motion: Motion, steps: Int) = (1..steps).flatMap {
        press(repeats = it)
        motion.go(it * STEP, STEP, further = true)
        frames(motion, REPEAT)
    }

    private fun press(repeats: Int) = remote.down(repeats, time = frame * 1000 / 60)

    private fun TestScope.motion() = Motion("test", backgroundScope + clock, remote)

    private fun TestScope.frames(motion: Motion, count: Int) = List(count) {
        runCurrent()
        clock.sendFrame(++frame * 1_000_000_000 / 60)
        motion.place
    }
}

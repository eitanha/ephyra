package ephyra.tv.player

import ephyra.core.Intro
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IntroSkipTest {
    private val player = FakePlayer()
    private var over = 0
    private val skip = IntroSkip(player, over = { over++ })

    @Test
    fun `the offer goes after a few seconds, and comes back once the film has left the intro`() = runTest {
        watch()
        assertNull(skip.to)

        filmIsAt(20.seconds)
        assertEquals(60.seconds, skip.to)
        advanceTimeBy(6.seconds)
        assertNull(skip.to)
        assertEquals(1, over)

        filmIsAt(30.seconds)
        assertNull("still in the intro", skip.to)

        filmIsAt(70.seconds)
        filmIsAt(20.seconds)
        assertEquals(60.seconds, skip.to)
    }

    @Test
    fun `a paused film does not use the offer up`() = runTest {
        watch()
        filmIsAt(20.seconds)
        player.pause()
        advanceTimeBy(60.seconds)

        assertEquals(60.seconds, skip.to)
    }

    @Test
    fun `an offer that was closed stays away for as long as the intro lasts`() = runTest {
        watch()
        filmIsAt(20.seconds)
        skip.close()
        advanceTimeBy(1.seconds)

        assertNull(skip.to)
    }

    private fun TestScope.watch() = backgroundScope.launch { skip.watch(Intro(10.seconds.toJavaDuration(), 60.seconds.toJavaDuration())) }

    private fun TestScope.filmIsAt(time: Duration) {
        player.position = time
        advanceTimeBy(500.milliseconds)
    }
}

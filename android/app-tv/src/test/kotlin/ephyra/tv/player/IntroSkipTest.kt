package ephyra.tv.player

import ephyra.core.Intro
import ephyra.shared.player.IntroSkip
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

        filmIsAt(20_000)
        assertEquals(60_000L, skip.to)
        advanceTimeBy(6_000)
        assertNull(skip.to)
        assertEquals(1, over)

        filmIsAt(30_000)
        assertNull("still in the intro", skip.to)

        filmIsAt(70_000)
        filmIsAt(20_000)
        assertEquals(60_000L, skip.to)
    }

    @Test
    fun `a paused film does not use the offer up`() = runTest {
        watch()
        filmIsAt(20_000)
        player.pause()
        advanceTimeBy(60_000)

        assertEquals(60_000L, skip.to)
    }

    @Test
    fun `an offer that was closed stays away for as long as the intro lasts`() = runTest {
        watch()
        filmIsAt(20_000)
        skip.close()
        advanceTimeBy(1_000)

        assertNull(skip.to)
    }

    private fun TestScope.watch() = backgroundScope.launch { skip.watch(Intro(10_000u, 60_000u)) }

    private fun TestScope.filmIsAt(ms: Long) {
        player.atMs = ms
        advanceTimeBy(500)
    }
}

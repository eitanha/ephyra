package ephyra.shared.home

import ephyra.core.CoreException
import ephyra.core.Kind
import ephyra.core.Query
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.item
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeSourceTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeLibrary()

    private val harbor = item("harbor", Kind.SERIES, "Crime", "Drama")
    private val winter = item("winter", Kind.SERIES, "Drama")
    private val coast = item("coast", Kind.MOVIE, "Comedy")
    private val episode = item("episode", Kind.EPISODE, of = harbor)

    @Test
    fun `an episode is featured with its series, and the genres of movies and shows take turns`() = test {
        core.watching.value = listOf(episode, item("other", Kind.EPISODE, of = winter), coast)
        core.items += listOf(harbor, winter, coast)

        val home = home()

        assertEquals(Featured(about = harbor, play = episode), home.featured)
        val expected = listOf(
            RowTitle.ContinueWatching,
            RowTitle.Added(Kind.MOVIE),
            RowTitle.Added(Kind.SERIES),
            RowTitle.Genre("Comedy", Kind.MOVIE),
            RowTitle.Genre("Drama", Kind.SERIES),
            RowTitle.Genre("Crime", Kind.SERIES),
        )
        assertEquals(expected, home.rows.map { it.title })
        assertEquals(listOf(harbor, winter), home.rows[4].items)
    }

    @Test
    fun `without anything to continue, the newest addition is featured`() = test {
        core.items += coast

        val rows = listOf(RowTitle.Added(Kind.MOVIE), RowTitle.Genre("Comedy", Kind.MOVIE)).map { HomeRow(it, listOf(coast)) }
        assertEquals(Home(Featured(coast, coast), rows), home())
    }

    @Test
    fun `an empty library has nothing to feature`() = test {
        assertEquals(Home(null, emptyList()), home())
    }

    @Test
    fun `waits for the slowest row, then follows every change`() = test {
        val slow = CompletableDeferred<Unit>()
        core.items += listOf(harbor, coast)
        core.before = { query -> if (query is Query.Items && query.v1.kinds == listOf(Kind.MOVIE)) slow.await() }
        val seen = mutableListOf<Home>()
        backgroundScope.launch { source().home().toList(seen) }
        assertEquals(emptyList<Home>(), seen)

        slow.complete(Unit)
        assertEquals(listOf(Kind.MOVIE, Kind.SERIES), seen.single().rows.take(2).map { (it.title as RowTitle.Added).kind })

        core.watching.value = listOf(coast)
        core.version.value++
        assertEquals(RowTitle.ContinueWatching, seen.last().rows.first().title)
        assertEquals(coast, seen.last().featured?.play)
    }

    @Test
    fun `the next episode of a series is in Continue watching too`() = test {
        core.watching.value = listOf(coast)
        core.next.value = listOf(episode)
        core.history.value = listOf(item("the one before", Kind.EPISODE, of = harbor), coast)
        core.items += listOf(harbor, coast)

        val home = home()

        assertEquals(HomeRow(RowTitle.ContinueWatching, listOf(episode, coast), about = listOf(harbor, coast)), home.rows.first())
        assertEquals(Featured(about = harbor, play = episode), home.featured)
    }

    @Test
    fun `an episode whose series is gone is still featured`() = test {
        core.watching.value = listOf(episode)

        val home = home()

        assertEquals(Featured(episode, episode), home.featured)
        assertNull(home.rows.drop(1).firstOrNull())
    }

    @Test
    fun `without the server, the rows that are stored show, and then the problem`() = test {
        val refused = CoreException.Unreachable("refused")
        core.before = { throw refused }
        core.stored[Query.ContinueWatching] = listOf(episode)
        core.stored[Query.Items(RowTitle.Added(Kind.MOVIE).filter())] = listOf(coast)
        val seen = mutableListOf<Home>()

        val problem = runCatching { source().home().toList(seen) }.exceptionOrNull()

        assertEquals(refused, problem)
        assertEquals(listOf(RowTitle.ContinueWatching, RowTitle.Added(Kind.MOVIE)), seen.last().rows.map { it.title })
    }

    @Test
    fun `without the server and anything stored, there is only the problem`() = test {
        core.before = { throw CoreException.Unreachable("refused") }

        assertTrue(runCatching { home() }.exceptionOrNull() is CoreException.Unreachable)
    }

    @Test
    fun `a row that was cut off has more`() = test {
        core.items += List(30) { item("$it", Kind.MOVIE) } + coast + harbor

        assertEquals(listOf(true, false), home().rows.take(2).map { it.hasMore })
    }

    private fun source() = HomeSource(Library(core, main), main)

    private suspend fun home() = source().home().first()

    private fun test(check: suspend TestScope.() -> Unit) = runTest(main) { check() }
}

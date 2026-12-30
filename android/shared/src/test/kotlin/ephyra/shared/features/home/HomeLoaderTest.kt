package ephyra.shared.features.home

import ephyra.core.CoreException
import ephyra.core.Kind
import ephyra.core.Query
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.item
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.UiState
import ephyra.shared.features.filter
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeLoaderTest {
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

        assertEquals(Featured(title = harbor, playItem = episode), home.featured)
        val expected = listOf(
            HomeRowType.ContinueWatching,
            HomeRowType.RecentlyAdded(Kind.MOVIE),
            HomeRowType.RecentlyAdded(Kind.SERIES),
            HomeRowType.Genre("Comedy", Kind.MOVIE),
            HomeRowType.Genre("Drama", Kind.SERIES),
            HomeRowType.Genre("Crime", Kind.SERIES),
        )
        assertEquals(expected, home.rows.map { it.type })
        assertEquals(listOf(harbor, winter), home.rows[4].items)
    }

    @Test
    fun `without anything to continue, the newest addition is featured`() = test {
        core.items += coast

        val rows = listOf(HomeRowType.RecentlyAdded(Kind.MOVIE), HomeRowType.Genre("Comedy", Kind.MOVIE)).map { HomeRow(it, listOf(coast)) }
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
        backgroundScope.launch { source().home().mapNotNull { it.value }.toList(seen) }
        assertEquals(emptyList<Home>(), seen)

        slow.complete(Unit)
        assertEquals(listOf(Kind.MOVIE, Kind.SERIES), seen.single().rows.take(2).map { (it.type as HomeRowType.RecentlyAdded).kind })

        core.watching.value = listOf(coast)
        core.version.value++
        assertEquals(HomeRowType.ContinueWatching, seen.last().rows.first().type)
        assertEquals(coast, seen.last().featured?.playItem)
    }

    @Test
    fun `the next episode of a series is in Continue watching too`() = test {
        core.watching.value = listOf(coast)
        core.next.value = listOf(episode)
        core.history.value = listOf(item("the one before", Kind.EPISODE, of = harbor), coast)
        core.items += listOf(harbor, coast)

        val home = home()

        assertEquals(HomeRow(HomeRowType.ContinueWatching, listOf(episode, coast), titles = listOf(harbor, coast)), home.rows.first())
        assertEquals(Featured(title = harbor, playItem = episode), home.featured)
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
        core.stored[Query.Items(HomeRowType.RecentlyAdded(Kind.MOVIE).filter())] = listOf(coast)

        // On another thread, as in the app
        val home = HomeLoader(Library(core, main), StandardTestDispatcher(testScheduler)).home().first { it.error != null }

        assertEquals(refused, home.error)
        assertEquals(listOf(HomeRowType.ContinueWatching, HomeRowType.RecentlyAdded(Kind.MOVIE)), home.value?.rows?.map { it.type })
    }

    @Test
    fun `without the server and anything stored, there is only the problem`() = test {
        val refused = CoreException.Unreachable("refused")
        core.before = { throw refused }

        assertEquals(UiState<Home>(error = refused), source().home().first())
    }

    @Test
    fun `without the server, each row asks for its items once, and once more after a change`() = test {
        val genres = List(6) { "genre $it" }
        core.stored[Query.Items(HomeRowType.RecentlyAdded(Kind.MOVIE).filter())] = genres.map { item(it, Kind.MOVIE, it) }
        core.stored[Query.ContinueWatching] = listOf(episode)
        val asked = mutableListOf<Query>()
        core.before = { query ->
            asked += query
            delay(10L * asked.size)
            throw CoreException.Unreachable("refused")
        }
        backgroundScope.launch { source().home().collect() }

        repeat(2) {
            asked.clear()
            core.version.value++
            delay(5.seconds)
            assertEquals(asked.distinct(), asked)
            assertTrue("$asked", asked.size > genres.size)
        }
    }

    @Test
    fun `a row that was cut off has more`() = test {
        core.items += List(30) { item("$it", Kind.MOVIE) } + coast + harbor

        assertEquals(listOf(true, false), home().rows.take(2).map { it.hasMore })
    }

    private fun source() = HomeLoader(Library(core, main), main)

    private suspend fun home() = source().home().first().value!!

    private fun test(check: suspend TestScope.() -> Unit) = runTest(main) { check() }
}

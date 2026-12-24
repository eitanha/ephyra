package ephyra.shared.home

import ephyra.core.CoreLibraryInterface
import ephyra.core.Details
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Mark
import ephyra.core.Query
import ephyra.core.Sort
import ephyra.shared.core.Library
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `an episode is featured with its series, and its genres get a row`() = test {
        core.watching.value = listOf(episode, item("other", Kind.EPISODE, of = winter), coast)
        core.items += listOf(harbor, winter, coast)

        val home = home()

        assertEquals(Featured(about = harbor, play = episode), home.featured)
        val expected = listOf(
            RowTitle.ContinueWatching,
            RowTitle.Added(Kind.SERIES),
            RowTitle.Added(Kind.MOVIE),
            RowTitle.Genre("Drama", Kind.SERIES),
            RowTitle.Genre("Crime", Kind.SERIES),
            RowTitle.Genre("Comedy", Kind.MOVIE),
        )
        assertEquals(expected, home.rows.map { it.title })
        assertEquals(listOf(harbor, winter), home.rows[3].items)
    }

    @Test
    fun `without anything to continue, the newest addition is featured`() = test {
        core.items += coast

        assertEquals(Home(Featured(coast, coast), listOf(HomeRow(RowTitle.Added(Kind.MOVIE), listOf(coast)))), home())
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
        assertEquals(2, seen.single().rows.size)

        core.watching.value = listOf(coast)
        core.version.value++
        assertEquals(RowTitle.ContinueWatching, seen.last().rows.first().title)
        assertEquals(coast, seen.last().featured?.play)
    }

    @Test
    fun `an episode whose series is gone is still featured`() = test {
        core.watching.value = listOf(episode)

        val home = home()

        assertEquals(Featured(episode, episode), home.featured)
        assertNull(home.rows.drop(1).firstOrNull())
    }

    private fun source() = HomeSource(Library(core, main), main)

    private suspend fun home() = source().home().first()

    private fun test(check: suspend TestScope.() -> Unit) = runTest(main) { check() }

    /** Answers like a server that has these [items] */
    private class FakeLibrary : CoreLibraryInterface {
        val items = mutableListOf<Item>()
        val watching = MutableStateFlow(emptyList<Item>())
        val version = MutableStateFlow(0UL)
        var before: suspend (Query) -> Unit = {}

        override suspend fun find(query: Query, limit: UInt): List<Item> {
            before(query)
            if (query !is Query.Items) return watching.value

            val filter = query.v1
            return items.filter {
                (filter.ids.isEmpty() || it.id in filter.ids) && it.kind in filter.kinds &&
                    (filter.genre == null || filter.genre in it.genres)
            }
        }

        override fun version() = version.value

        override suspend fun waitForChange(since: ULong) {
            version.first { it > since }
        }

        override suspend fun cached(query: Query, limit: UInt) = null
        override suspend fun cachedDetails(id: ItemId) = null
        override suspend fun details(id: ItemId): Details = error("not asked for here")
        override suspend fun mark(id: ItemId, mark: Mark) = Unit
    }
}

private fun item(id: String, kind: Kind, vararg genres: String, of: Item? = null) = Item(
    id = id, kind = kind, name = id, overview = null, year = null, lastYear = null, rating = null,
    genres = genres.toList(), seasons = null, lengthMs = null, poster = null, backdrop = null, logo = null,
    series = of?.name, seriesId = of?.id, season = null, episode = null,
    watched = false, unwatched = null, favorite = false, positionMs = 0UL,
)

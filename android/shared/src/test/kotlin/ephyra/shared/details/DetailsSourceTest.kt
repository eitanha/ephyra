package ephyra.shared.details

import ephyra.core.AudioTrack
import ephyra.core.CoreException
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.PlaybackTracks
import ephyra.core.Query
import ephyra.core.SubtitleTrack
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.details
import ephyra.shared.core.item
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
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
class DetailsSourceTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeLibrary()
    private val choices = MutableStateFlow(Choices())

    private val harbor = item("harbor", Kind.SERIES)
    private val specials = item("specials", Kind.SEASON, of = harbor).copy(season = 0u)
    private val first = item("first", Kind.SEASON, of = harbor)
    private val second = item("second", Kind.SEASON, of = harbor)
    private val extra = item("extra", Kind.EPISODE, of = harbor, season = specials).copy(season = 0u)
    private val pilot = item("pilot", Kind.EPISODE, of = harbor, season = first).copy(season = 1u)
    private val storm = item("storm", Kind.EPISODE, of = harbor, season = second).copy(season = 2u)

    private val coast = item("coast", Kind.MOVIE)
    private val sound = listOf(1u, 2u).map { AudioTrack(it, "eng", null, "aac", null, 2u) }
    private val words = SubtitleTrack(3u, "eng", null, "subrip", false, false)
    private val file = MediaVersion("v1", "Coast", null, null, null, null, sound, listOf(words), 2u, null, emptyList())

    @Test
    fun `a series opens at the episode to go on with`() = test {
        core.items += listOf(specials, first, second, extra, pilot, storm)
        core.next.value = listOf(storm)

        val page = pages(harbor).last()

        assertEquals(storm, page.play)
        assertEquals(Episodes(listOf(first, second, specials), second, listOf(storm)), page.episodes)
    }

    @Test
    fun `a series that was watched to its end starts again, without the specials`() = test {
        core.items += listOf(specials, first, extra, pilot)

        val page = pages(harbor).last()

        assertEquals(pilot, page.play)
        assertEquals(first, page.episodes?.current)
    }

    @Test
    fun `the old episodes stay until those of another season are here`() = test {
        core.items += listOf(first, second, pilot, storm)
        val pages = pages(harbor)
        val slow = CompletableDeferred<Unit>()
        core.before = { if (it is Query.Items && it.v1.parent == second.id) slow.await() }

        choices.value = Choices(season = second.id)
        assertEquals(Episodes(listOf(first, second), second, listOf(pilot)), pages.last().episodes)

        slow.complete(Unit)
        assertEquals(Episodes(listOf(first, second), second, listOf(storm)), pages.last().episodes)
    }

    @Test
    fun `a movie neither waits for others like it nor fails with them`() = test {
        val slow = CompletableDeferred<Unit>()
        core.before = { if (it is Query.Similar) slow.await() }

        val pages = pages(coast)
        assertEquals(coast, pages.last().play)
        assertNull(pages.last().similar)

        slow.completeExceptionally(CoreException.Unreachable("gone"))
        assertEquals(emptyList<Item>(), pages.last().similar)
    }

    @Test
    fun `coming back to the page shows all of it at once`() = test {
        core.details[coast.id] = details(coast, listOf(file))
        core.watching.value = listOf(harbor)
        val source = DetailsSource(Library(core, main), coast.id)
        source.page(choices).first { it.similar != null }
        core.before = { awaitCancellation() }

        assertEquals(listOf(harbor), source.page(choices).first().similar)
    }

    @Test
    fun `plays the tracks of the account until the user chooses others`() = test {
        val pages = pages(coast)
        assertEquals(ChosenFile(file, PlaybackTracks(2u, null)), pages.last().file)

        choices.value = Choices(tracks = PlaybackTracks(1u, 3u))
        assertEquals(ChosenFile(file, PlaybackTracks(1u, 3u)), pages.last().file)
    }

    @Test
    fun `an episode shows the seasons of its series, and opens at its own`() = test {
        core.items += listOf(first, second, pilot, storm)

        val page = pages(storm).last()

        assertEquals(storm, page.play)
        assertEquals(Episodes(listOf(first, second), second, listOf(storm)), page.episodes)
        assertEquals(emptyList<Item>(), page.similar)
    }

    private fun TestScope.pages(of: Item): List<DetailsPage> {
        val versions = if (of.kind == Kind.MOVIE) listOf(file) else emptyList()
        core.details[of.id] = details(of, versions)

        val seen = mutableListOf<DetailsPage>()
        backgroundScope.launch { DetailsSource(Library(core, main), of.id).page(choices).toList(seen) }
        return seen
    }

    private fun test(check: suspend TestScope.() -> Unit) = runTest(main) { check() }
}

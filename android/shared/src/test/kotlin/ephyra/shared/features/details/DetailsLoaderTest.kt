package ephyra.shared.features.details

import ephyra.core.AudioTrack
import ephyra.core.CoreException
import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.core.Query
import ephyra.core.Sort
import ephyra.core.SubtitleTrack
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.details
import ephyra.shared.core.item
import ephyra.shared.features.SeasonEpisodes
import ephyra.shared.features.UiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailsLoaderTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeLibrary()
    private val choices = MutableStateFlow(DetailsSelection())

    private val harbor = item("harbor", Kind.SERIES)
    private val specials = item("specials", Kind.SEASON, of = harbor).copy(seasonNumber = 0u)
    private val first = item("first", Kind.SEASON, of = harbor)
    private val second = item("second", Kind.SEASON, of = harbor)
    private val extra = item("extra", Kind.EPISODE, of = harbor, season = specials).copy(seasonNumber = 0u)
    private val pilot = item("pilot", Kind.EPISODE, of = harbor, season = first).copy(seasonNumber = 1u)
    private val storm = item("storm", Kind.EPISODE, of = harbor, season = second).copy(seasonNumber = 2u)

    private val coast = item("coast", Kind.MOVIE)
    private val sound = listOf(1u, 2u).map { AudioTrack(it, "eng", null, "aac", null, 2u) }
    private val words = SubtitleTrack(3u, "eng", null, "subrip", false, false)
    private val file = MediaVersion("v1", "Coast", null, null, null, null, sound, listOf(words), 2u, null, emptyList())

    @Test
    fun `a series opens at the episode to go on with`() = test {
        core.items += listOf(specials, first, second, extra, pilot, storm)
        core.next.value = listOf(storm)

        val page = pages(harbor).last()

        assertEquals(storm, page.playItem)
        assertEquals(SeasonEpisodes(listOf(first, second, specials), second, listOf(storm)), page.episodes)
    }

    @Test
    fun `a series that was watched to its end starts again, without the specials`() = test {
        core.items += listOf(specials, first, extra, pilot)

        val page = pages(harbor).last()

        assertEquals(pilot, page.playItem)
        assertEquals(first, page.episodes?.currentSeason)
    }

    @Test
    fun `more than a hundred specials do not hide the first episode`() = test {
        core.items += listOf(specials, first) + List(120) { extra.copy(id = "special-$it") } + pilot

        assertEquals(pilot, pages(harbor).last().playItem)
    }

    @Test
    fun `the old episodes stay until those of another season are here`() = test {
        core.items += listOf(first, second, pilot, storm)
        val pages = pages(harbor)
        val slow = CompletableDeferred<Unit>()
        core.before = { if (it is Query.Items && it.v1.parentId == second.id) slow.await() }

        choices.value = DetailsSelection(seasonId = second.id)
        assertEquals(SeasonEpisodes(listOf(first, second), second, listOf(pilot)), pages.last().episodes)

        slow.complete(Unit)
        assertEquals(SeasonEpisodes(listOf(first, second), second, listOf(storm)), pages.last().episodes)
    }

    @Test
    fun `when a season fails, the others can still be chosen`() = test {
        core.items += listOf(first, second, pilot, storm)
        answer(harbor)
        val states = states(harbor)
        core.before = { if (it is Query.Items && it.v1.parentId == second.id) throw CoreException.Unreachable("gone") }

        choices.value = DetailsSelection(seasonId = second.id)
        assertNotNull(states.last().error)
        assertEquals(second, states.last().value?.episodes?.currentSeason)

        choices.value = DetailsSelection(seasonId = first.id)
        assertNull(states.last().error)
        assertEquals(SeasonEpisodes(listOf(first, second), first, listOf(pilot)), states.last().value?.episodes)
    }

    @Test
    fun `without the server, everything that is stored shows`() = test {
        fun stored(kind: Kind, parent: Item) = Query.Items(Filter(kinds = listOf(kind), parentId = parent.id, sort = Sort.NAME))
        core.storedDetails[harbor.id] = details(harbor)
        core.stored[stored(Kind.SEASON, harbor)] = listOf(first)
        core.stored[stored(Kind.EPISODE, first)] = listOf(pilot)
        core.before = { throw CoreException.Unreachable("refused") }

        val state = states(harbor).last()

        assertNotNull(state.error)
        assertEquals(SeasonEpisodes(listOf(first), first, listOf(pilot)), state.value?.episodes)
    }

    @Test
    fun `a movie neither waits for others like it nor fails with them`() = test {
        val slow = CompletableDeferred<Unit>()
        core.before = { if (it is Query.Similar) slow.await() }

        val pages = pages(coast)
        assertEquals(coast, pages.last().playItem)
        assertNull(pages.last().similar)

        slow.completeExceptionally(CoreException.Unreachable("gone"))
        assertEquals(emptyList<Item>(), pages.last().similar)
    }

    @Test
    fun `coming back to the page shows all of it at once`() = test {
        core.details[coast.id] = details(coast, listOf(file))
        core.watching.value = listOf(harbor)
        val source = DetailsLoader(Library(core, main), coast.id)
        source.page(choices).first { it.value?.similar != null }
        core.before = { awaitCancellation() }

        assertEquals(listOf(harbor), source.page(choices).first().value?.similar)
    }

    @Test
    fun `plays the tracks of the account until the user chooses others`() = test {
        val pages = pages(coast)
        assertEquals(SelectedMedia(file, PlaybackTracks(2u, null)), pages.last().media)

        choices.value = DetailsSelection(audio = PlaybackSelection.Audio(1u))
        assertEquals(SelectedMedia(file, PlaybackTracks(1u, null), listOf(PlaybackSelection.Audio(1u))), pages.last().media)

        choices.value = choices.value.copy(subtitles = PlaybackSelection.Subtitles(3u))
        val both = listOf(PlaybackSelection.Audio(1u), PlaybackSelection.Subtitles(3u))
        assertEquals(SelectedMedia(file, PlaybackTracks(1u, 3u), both), pages.last().media)
    }

    @Test
    fun `turning the subtitles off is a choice too`() = test {
        val subtitled = file.copy(defaultSubtitles = 3u)
        val pages = pages(coast)
        core.details[coast.id] = details(coast, listOf(subtitled))
        core.version.value++
        assertEquals(SelectedMedia(subtitled, PlaybackTracks(2u, 3u)), pages.last().media)

        choices.value = DetailsSelection(subtitles = PlaybackSelection.Subtitles(null))

        assertEquals(SelectedMedia(subtitled, PlaybackTracks(2u, null), listOf(PlaybackSelection.Subtitles(null))), pages.last().media)
    }

    @Test
    fun `an episode shows the seasons of its series, and opens at its own`() = test {
        core.items += listOf(first, second, pilot, storm)

        val page = pages(storm).last()

        assertEquals(storm, page.playItem)
        assertEquals(SeasonEpisodes(listOf(first, second), second, listOf(storm)), page.episodes)
        assertEquals(emptyList<Item>(), page.similar)
    }

    private fun TestScope.pages(of: Item): List<DetailsPage> {
        val seen = mutableListOf<DetailsPage>()
        answer(of)
        backgroundScope.launch { page(of).mapNotNull { it.value }.toList(seen) }
        return seen
    }

    private fun TestScope.states(of: Item): List<UiState<DetailsPage>> {
        val seen = mutableListOf<UiState<DetailsPage>>()
        backgroundScope.launch { page(of).toList(seen) }
        return seen
    }

    private fun answer(about: Item) {
        core.details[about.id] = details(about, if (about.kind == Kind.MOVIE) listOf(file) else emptyList())
    }

    private fun page(of: Item) = DetailsLoader(Library(core, main), of.id).page(choices)

    private fun test(check: suspend TestScope.() -> Unit) = runTest(main) { check() }
}

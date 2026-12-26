package ephyra.shared.features.player

import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Query
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.item
import ephyra.shared.features.SeasonEpisodes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EpisodePickerStateTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeLibrary()

    private val harbor = item("harbor", Kind.SERIES)
    private val first = item("first", Kind.SEASON, of = harbor)
    private val second = item("second", Kind.SEASON, of = harbor)
    private val pilot = item("pilot", Kind.EPISODE, of = harbor, season = first).copy(seasonNumber = 1u)
    private val storm = item("storm", Kind.EPISODE, of = harbor, season = second).copy(seasonNumber = 2u)

    private val currentItem = MutableStateFlow(storm)
    private val picker = EpisodePickerState(Library(core, main), currentItem)

    init {
        core.items += listOf(first, second, pilot, storm)
    }

    @Test
    fun `it starts at the season that plays, each time it opens`() = runTest(main) {
        assertEquals(shown(second, storm), open().last())
        picker.selectSeason(first.id)

        assertEquals(shown(second, storm), open().last())
    }

    @Test
    fun `the old episodes stay until those of the selected season are here`() = runTest(main) {
        val states = open()
        val slow = CompletableDeferred<Unit>()
        core.before = { if (it is Query.Items && it.v1.parentId == first.id) slow.await() }

        picker.selectSeason(first.id)
        assertEquals(shown(first, storm), states.last())

        slow.complete(Unit)
        assertEquals(shown(first, pilot), states.last())
    }

    @Test
    fun `a newer answer about what plays does not load them again`() = runTest(main) {
        val states = open()
        val count = states.size

        currentItem.value = storm.copy(watched = true)

        assertEquals(count, states.size)
    }

    private fun shown(season: Item, episode: Item) = SeasonEpisodes(listOf(first, second), season, listOf(episode))

    private fun TestScope.open(): List<SeasonEpisodes> {
        val states = mutableListOf<SeasonEpisodes>()
        backgroundScope.launch(main) { picker.episodes.mapNotNull { it.value }.toList(states) }
        return states
    }
}

package ephyra.shared.features.details

import androidx.lifecycle.viewModelScope
import ephyra.core.CoreMarksInterface
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Mark
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.FakeTrackMemory
import ephyra.shared.core.Library
import ephyra.shared.core.Marks
import ephyra.shared.core.SelectedTrack
import ephyra.shared.core.TrackMemory
import ephyra.shared.core.details
import ephyra.shared.core.item
import ephyra.shared.features.Retry
import ephyra.shared.images.InitialImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailsViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeLibrary()
    private val memory = FakeTrackMemory()
    private val trackMemory = TrackMemory(memory, main)

    private val harbor = item("harbor", Kind.SERIES)
    private val storm = item("storm", Kind.EPISODE, of = harbor)

    @Before fun start() = Dispatchers.setMain(main)

    @After fun stop() = Dispatchers.resetMain()

    @Test
    fun `a track that the user chooses is remembered, with the version it is in`() = test { viewModel ->
        val off = PlaybackSelection.Subtitles(null)

        viewModel.selectVersion("v2")
        assertEquals(emptyList<Any>(), memory.choices)
        viewModel.select(off)

        assertEquals(listOf(Triple(storm.id, "v2", off)), memory.choices)
        assertEquals(listOf(off), viewModel.selections())
    }

    @Test
    fun `a later choice in the player takes the place of the one on the page`() = test { viewModel ->
        viewModel.select(PlaybackSelection.Subtitles(null))

        trackMemory.choose(SelectedTrack(storm, file("v1"), PlaybackSelection.Subtitles(4u)))

        assertEquals(listOf(PlaybackSelection.Subtitles(4u)), viewModel.selections())
    }

    @Test
    fun `after a later choice in another episode, the page has the defaults again`() = test { viewModel ->
        viewModel.select(PlaybackSelection.Subtitles(null))

        val coast = SelectedTrack(item("coast", Kind.MOVIE), file("v1"), PlaybackSelection.Subtitles(4u))
        trackMemory.choose(coast)
        assertEquals("another title changes nothing", listOf(PlaybackSelection.Subtitles(null)), viewModel.selections())

        trackMemory.choose(coast.copy(item = item("calm", Kind.EPISODE, of = harbor)))
        assertEquals(emptyList<Any>(), viewModel.selections())
    }

    private fun DetailsViewModel.selections() = page.value.value?.media?.selections

    private fun test(check: suspend TestScope.(DetailsViewModel) -> Unit) = runTest(main) {
        core.details[storm.id] = details(storm, listOf(file("v1"), file("v2")))
        val viewModel = DetailsViewModel(Library(core, main), Marks(NoMarks, main), trackMemory, storm.id, Retry()) { InitialImages() }
        backgroundScope.launch(main) { viewModel.page.collect {} }
        check(viewModel)
        viewModel.viewModelScope.cancel()
    }

    private fun file(id: String) = MediaVersion(id, id, null, null, null, null, emptyList(), emptyList(), 1u, 3u, emptyList())
}

private object NoMarks : CoreMarksInterface {
    override suspend fun set(itemId: ItemId, mark: Mark) = error("not asked for")
}

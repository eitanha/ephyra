package ephyra.shared.features.details

import androidx.lifecycle.viewModelScope
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.SelectedTrack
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
    private val library = Library(core, main)

    private val harbor = item("harbor", Kind.SERIES)
    private val storm = item("storm", Kind.EPISODE, of = harbor)

    @Before fun start() = Dispatchers.setMain(main)

    @After fun stop() = Dispatchers.resetMain()

    @Test
    fun `a track that the user chooses is remembered, with the version it is in`() = test { viewModel ->
        val off = PlaybackSelection.Subtitles(null)

        viewModel.selectVersion("v2")
        assertEquals(emptyList<Any>(), core.chosenTracks)
        viewModel.select(off)

        assertEquals(listOf(Triple(storm.id, "v2", off)), core.chosenTracks)
        assertEquals(PlaybackTracks(1u, null), viewModel.chosenTracks())
    }

    @Test
    fun `a later choice in the player takes the place of the one on the page`() = test { viewModel ->
        viewModel.select(PlaybackSelection.Subtitles(null))

        library.chooseTrack(SelectedTrack(storm, file("v1"), PlaybackSelection.Subtitles(4u)))

        assertEquals(PlaybackTracks(1u, 4u), viewModel.chosenTracks())
    }

    @Test
    fun `after a later choice in another episode, the page has the defaults again`() = test { viewModel ->
        viewModel.select(PlaybackSelection.Subtitles(null))

        val coast = SelectedTrack(item("coast", Kind.MOVIE), file("v1"), PlaybackSelection.Subtitles(4u))
        library.chooseTrack(coast)
        assertEquals("another title changes nothing", PlaybackTracks(1u, null), viewModel.chosenTracks())

        library.chooseTrack(coast.copy(item = item("calm", Kind.EPISODE, of = harbor)))
        assertEquals(null, viewModel.chosenTracks())
    }

    private fun DetailsViewModel.chosenTracks() = page.value.value?.media?.chosenTracks

    private fun test(check: suspend TestScope.(DetailsViewModel) -> Unit) = runTest(main) {
        core.details[storm.id] = details(storm, listOf(file("v1"), file("v2")))
        val viewModel = DetailsViewModel(library, storm.id, Retry()) { InitialImages() }
        backgroundScope.launch(main) { viewModel.page.collect {} }
        check(viewModel)
        viewModel.viewModelScope.cancel()
    }

    private fun file(id: String) = MediaVersion(id, id, null, null, null, null, emptyList(), emptyList(), 1u, 3u, emptyList())
}

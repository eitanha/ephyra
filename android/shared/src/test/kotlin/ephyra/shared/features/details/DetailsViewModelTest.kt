package ephyra.shared.features.details

import androidx.lifecycle.viewModelScope
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.details
import ephyra.shared.core.item
import ephyra.shared.features.Retry
import ephyra.shared.images.InitialImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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

    @Before fun start() = Dispatchers.setMain(main)

    @After fun stop() = Dispatchers.resetMain()

    @Test
    fun `a track that the user chooses is remembered, with the version it is in`() = runTest(main) {
        val storm = item("storm", Kind.EPISODE, of = item("harbor", Kind.SERIES))
        core.details[storm.id] = details(storm, listOf(file("v1"), file("v2")))
        val viewModel = DetailsViewModel(Library(core, main), storm.id, Retry()) { InitialImages() }
        backgroundScope.launch(main) { viewModel.page.collect {} }
        val off = PlaybackSelection.Subtitles(null)

        viewModel.selectVersion("v2")
        assertEquals(emptyList<Any>(), core.chosenTracks)
        viewModel.select(off)

        assertEquals(listOf(Triple(storm.id, "v2", off)), core.chosenTracks)
        assertEquals(PlaybackTracks(1u, null), viewModel.page.value.value?.media?.chosenTracks)
        viewModel.viewModelScope.cancel()
    }

    private fun file(id: String) = MediaVersion(id, id, null, null, null, null, emptyList(), emptyList(), 1u, 3u, emptyList())
}

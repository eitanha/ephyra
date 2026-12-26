package ephyra.shared.features.search

import androidx.lifecycle.viewModelScope
import ephyra.core.CoreException
import ephyra.core.Kind
import ephyra.core.Query
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.item
import ephyra.shared.features.Retry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val main = StandardTestDispatcher()
    private val core = FakeLibrary()
    private val asked = mutableListOf<String?>()

    @Before
    fun start() {
        Dispatchers.setMain(main)
        core.items += listOf(item("The Harbour", Kind.MOVIE), item("Harbour Lights", Kind.SERIES), item("Island", Kind.MOVIE))
        core.before = { asked += (it as Query.Items).v1.search }
    }

    @After fun stop() = Dispatchers.resetMain()

    @Test
    fun `it searches once the user stops typing, and only for the whole text`() = test { viewModel ->
        for (text in listOf("h", "ha", " harb ")) {
            viewModel.search(text)
            advanceTimeBy(100)
        }
        assertEquals(emptyList<String>(), asked)

        advanceTimeBy(301)
        assertEquals(listOf("harb"), asked)
        assertEquals(listOf("The Harbour", "Harbour Lights"), viewModel.names())
    }

    @Test
    fun `what was found stays until there is an answer for the new text`() = test { viewModel ->
        search(viewModel, "harb")
        val slow = CompletableDeferred<Unit>()
        core.before = { slow.await() }

        search(viewModel, "isl")
        assertEquals("harb", viewModel.results.value?.query)

        slow.complete(Unit)
        runCurrent()
        assertEquals(listOf("Island"), viewModel.names())
    }

    @Test
    fun `the page goes on with the first answer, and loads only while it shows`() = test { viewModel ->
        search(viewModel, "harb")
        val page = launch { viewModel.results.value!!.items.items.collect {} }
        advanceTimeBy(2_000)
        assertEquals(listOf("harb"), asked)

        page.cancel()
        runCurrent()
        core.version.value++
        runCurrent()
        assertEquals(listOf("harb"), asked)
    }

    @Test
    fun `after a problem it asks again when the page comes back`() = test { viewModel ->
        core.before = { throw CoreException.Unreachable("no Wi-Fi") }
        search(viewModel, "harb")
        advanceTimeBy(2_000)
        assertNull(viewModel.names())

        core.before = {}
        val page = launch { viewModel.results.value!!.items.items.collect {} }
        runCurrent()
        assertEquals(listOf("The Harbour", "Harbour Lights"), viewModel.names())
        page.cancel()
    }

    @Test
    fun `without a text there is nothing at once`() = test { viewModel ->
        search(viewModel, "harb")

        viewModel.search(" ")
        runCurrent()
        assertNull(viewModel.results.value)
    }

    private fun SearchViewModel.names() = results.value?.items?.items?.value?.value?.map { it.name }

    private fun TestScope.search(viewModel: SearchViewModel, text: String) {
        viewModel.search(text)
        advanceTimeBy(301)
    }

    private fun test(check: TestScope.(SearchViewModel) -> Unit) = runTest(main) {
        val viewModel = SearchViewModel(Library(core, main), Retry())
        check(viewModel)
        viewModel.viewModelScope.cancel()
    }
}

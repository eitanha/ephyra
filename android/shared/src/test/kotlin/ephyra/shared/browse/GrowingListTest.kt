package ephyra.shared.browse

import ephyra.core.Filter
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.Retry
import ephyra.shared.core.item
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GrowingListTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeLibrary()

    @Test
    fun `it grows until everything is there`() = runTest(main) {
        core.items += List(250) { item("$it", Kind.MOVIE) }
        val list = open()
        assertEquals(100, list.length())
        assertEquals(250, list.count.value.value)

        val lengths = List(4) { list.more(); list.length() }

        assertEquals(listOf(200, 250, 250, 250), lengths)
    }

    @Test
    fun `asking for more many times is one step, and the shorter list stays meanwhile`() = runTest(main) {
        core.items += List(500) { item("$it", Kind.MOVIE) }
        val list = open()
        val slow = CompletableDeferred<Unit>()
        core.before = { slow.await() }

        repeat(5) { list.more() }
        assertEquals(100, list.length())

        slow.complete(Unit)
        assertEquals(200, list.length())
    }

    private fun GrowingList.length() = items.value.value?.size

    private fun TestScope.open(): GrowingList {
        val movies = Filter(kinds = listOf(Kind.MOVIE), sort = Sort.NAME)
        return GrowingList(Library(core, main), movies, backgroundScope, Retry()).also {
            backgroundScope.launch { it.items.collect() }
            backgroundScope.launch { it.count.collect() }
        }
    }
}

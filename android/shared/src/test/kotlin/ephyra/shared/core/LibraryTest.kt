package ephyra.shared.core

import ephyra.core.CoreException
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Query
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryTest {
    private val core = FakeLibrary()
    private val old = listOf(item("old", Kind.MOVIE))
    private val new = listOf(item("new", Kind.MOVIE))
    private val refused = CoreException.Unreachable("refused")

    @Test
    fun `after a request that failed it asks again once something changes`() = runTest {
        core.stored[Query.ContinueWatching] = old
        core.before = { throw refused }
        val seen = watching()
        assertEquals(listOf(Result.success(old), Result.failure(refused)), seen)

        core.before = {}
        core.watching.value = new
        core.version.value++
        runCurrent()

        assertEquals(Result.success(new), seen.last())
    }

    @Test
    fun `a stored answer that is on the page already does not come again`() = runTest {
        core.watching.value = old
        val seen = watching()
        core.stored[Query.ContinueWatching] = old
        core.before = { throw refused }

        repeat(2) { core.version.value++; runCurrent() }

        assertEquals(listOf(Result.success(old), Result.failure(refused)), seen)
    }

    @Test
    fun `a stored answer comes when it differs from what is on the page`() = runTest {
        core.watching.value = old
        val seen = watching()
        core.before = { throw refused }

        for (stored in listOf(new, old)) {
            core.stored[Query.ContinueWatching] = stored
            core.version.value++
            runCurrent()
        }

        assertEquals(listOf(old, new, old), seen.mapNotNull { it.getOrNull() })
    }

    /** On another thread than the page, as in the app */
    private fun TestScope.watching(): List<Result<List<Item>>> {
        val seen = mutableListOf<Result<List<Item>>>()
        val library = Library(core, StandardTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { library.items(Query.ContinueWatching).toList(seen) }
        runCurrent()
        return seen
    }
}

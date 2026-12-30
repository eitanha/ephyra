package ephyra.shared.features

import ephyra.core.CoreException
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UiStateTest {
    @Test
    fun `trying again keeps the last value until a new one is here`() = runTest(UnconfinedTestDispatcher()) {
        val problem = CoreException.Unreachable("refused")
        val answers = ArrayDeque(listOf({ "first" }, { throw problem }, { "second" }))
        val again = MutableSharedFlow<Unit>()

        val state = flow { emit(answers.removeFirst()()) }.asUiState(backgroundScope, again)
        val seen = mutableListOf<UiState<String>>()
        backgroundScope.launch { state.toList(seen) }
        again.emit(Unit)
        again.emit(Unit)

        assertEquals(UiState("second"), state.value)
        assertEquals(listOf(UiState("first", problem)), seen.filter { it.error != null })
        assertEquals(emptyList<UiState<String>>(), seen.dropWhile { it.value == null }.filter { it.value == null })
    }

    @Test
    fun `a page shows once its first screen has loaded, and what is newer at once`() = page {
        val state = shown(flow { emit("first"); delay(2000); emit("second") }) { delay(500) }

        assertEquals(listOf(0L to UiState(), 500L to UiState("first"), 2000L to UiState("second")), seen(state))
    }

    @Test
    fun `a page does not wait for longer than 3 seconds after its data`() = page {
        val state = shown(flow { delay(100); emit("first") }) { awaitCancellation() }

        assertEquals(listOf(0L to UiState(), 3100L to UiState("first")), seen(state))
    }

    @Test
    fun `what still loads after 3 seconds goes on`() = page {
        var done = 0L
        val state = shown(flow { emit("first"); awaitCancellation() }) { delay(4000); done = currentTime }

        assertEquals(listOf(0L to UiState(), 3000L to UiState("first")), seen(state))
        assertEquals(4000L, done)
    }

    @Test
    fun `newer values that come meanwhile are loaded too, and the newest shows`() = page {
        val state = shown(flow { emit("a part"); delay(400); emit("all"); awaitCancellation() }) { values ->
            values.first { it == "all" }
            delay(300)
        }

        assertEquals(listOf(0L to UiState(), 700L to UiState("all")), seen(state))
    }

    @Test
    fun `a page does not wait for a part that has failed`() = page {
        val problem = CoreException.Unreachable("refused")
        val state = shown(flow { emit("a part"); delay(200); throw problem }) { values -> values.firstOrNull { it == "all" } }

        assertEquals(listOf(0L to UiState(), 200L to UiState("a part", problem)), seen(state))
    }

    @Test
    fun `a page that has shown something does not wait again`() = page {
        val answers = ArrayDeque(listOf("first", "second", "third"))
        val again = MutableSharedFlow<Unit>()
        val state = shown(flow { emit(answers.removeFirst()); awaitCancellation() }, again) { delay(500) }
        backgroundScope.launch { delay(1000); again.emit(Unit) }

        assertEquals(listOf(0L to UiState(), 500L to UiState("first"), 1000L to UiState("second")), seen(state))
        assertEquals(listOf(5000L to UiState("second"), 5000L to UiState("third")), seen(state))
    }

    @Test
    fun `a problem without a value shows at once, and trying again waits again`() = page {
        val problem = CoreException.Unreachable("refused")
        val answers = ArrayDeque(listOf({ throw problem }, { "first" }))
        val again = MutableSharedFlow<Unit>()
        val state = shown(flow { delay(100); emit(answers.removeFirst()()) }, again) { delay(500) }
        backgroundScope.launch { delay(1000); again.emit(Unit) }

        val expected = listOf(0L to UiState(), 100L to UiState(error = problem), 1000L to UiState(), 1600L to UiState("first"))
        assertEquals(expected, seen(state))
    }

    @Test
    fun `after a problem it loads again once something changes`() = page {
        val problem = CoreException.Unreachable("refused")
        val core = FakeLibrary()
        var position = "old"
        val source = flow { delay(10); emit(position); delay(100); throw problem }
        val state = source.asUiState(backgroundScope, library = Library(core, UnconfinedTestDispatcher(testScheduler)))
        backgroundScope.launch { delay(1000); position = "new"; core.version.value++ }

        val before = listOf(0L to UiState(), 10L to UiState("old"), 110L to UiState("old", problem))
        assertEquals(before + listOf(1010L to UiState("new"), 1110L to UiState("new", problem)), seen(state))
    }

    @Test
    fun `coming back shows the last value at once`() = page {
        val state = shown(flow { emit("first"); awaitCancellation() }) { delay(500) }

        assertEquals(listOf(0L to UiState(), 500L to UiState("first")), seen(state))
        assertEquals(listOf(5000L to UiState("first")), seen(state))
    }

    private fun page(test: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher(), testBody = test)

    private fun TestScope.shown(source: Flow<String>, again: Flow<Unit> = emptyFlow(), load: suspend (Flow<String>) -> Unit) =
        source.catchErrors().awaitFirst(load).stateInKeepingLast(backgroundScope, again)

    /** What a page shows that is open for 5 seconds, and when */
    private suspend fun TestScope.seen(state: StateFlow<UiState<String>>): List<Pair<Long, UiState<String>>> {
        val seen = mutableListOf<Pair<Long, UiState<String>>>()
        val open = backgroundScope.launch { state.collect { seen += currentTime to it } }

        delay(5.seconds)
        open.cancel()
        return seen
    }
}

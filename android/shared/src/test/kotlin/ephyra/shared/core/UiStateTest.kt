package ephyra.shared.core

import ephyra.core.CoreException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
}

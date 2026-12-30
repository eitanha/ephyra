package ephyra.shared.core

import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class FlowOnTest {
    @Test
    fun `a value arrives before the problem that follows it at once`() = runTest {
        val failing = flow { emit("stored"); error("refused") }

        val seen = failing.flowOnInOrder(StandardTestDispatcher(testScheduler)).catch { emit(it.message.orEmpty()) }.toList()

        assertEquals(listOf("stored", "refused"), seen)
    }
}

package ephyra.shared.images

import coil3.network.HttpException
import coil3.network.NetworkClient
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import ephyra.core.CoreException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RetryingNetworkClientTest {
    private val server = Server()

    @Test
    fun `what fails for a moment is downloaded again`() = runTest {
        for (problem in listOf(error(500), error(503), IOException("cut off"), CoreException.Unreachable("refused"))) {
            server.answers(problem)
            assertEquals("$problem", "picture", download())
            assertEquals("$problem", 2, server.asked)
        }
    }

    @Test
    fun `it waits longer before the last try, and then the problem comes through`() = runTest {
        server.answers(IOException("cut off"), error(502), error(500))

        assertEquals("${error(500)}", problem())
        assertEquals(3, server.asked)
        assertEquals(2_500, currentTime)
    }

    @Test
    fun `what will not change is asked for once`() = runTest {
        for (problem in listOf(error(404), error(401), CoreException.NotFound("no server"), CancellationException("gone"))) {
            server.answers(problem)
            assertEquals("$problem", problem())
            assertEquals("$problem", 1, server.asked)
        }
        assertEquals(0, currentTime)
    }

    @Test
    fun `a page that closes during a pause ends it`() = runTest {
        server.answers(error(500))
        val page = launch { download() }
        advanceTimeBy(100)

        page.cancelAndJoin()
        assertEquals(1, server.asked)
        assertEquals(100, currentTime)
    }

    private suspend fun TestScope.download() = RetryingNetworkClient(server).executeRequest(NetworkRequest("picture")) { response ->
        if (response.code != 200) throw HttpException(response) // As Coil does
        "picture"
    }

    /** As a text, since coroutines copy what is thrown */
    private suspend fun TestScope.problem() = runCatching { download() }.exceptionOrNull().toString()

    private fun error(code: Int) = HttpException(NetworkResponse(code))
}

/** Fails with each problem in turn, and then has the picture */
private class Server : NetworkClient {
    private val problems = ArrayDeque<Exception>()
    var asked = 0
        private set

    fun answers(vararg next: Exception) {
        problems.clear()
        problems += next
        asked = 0
    }

    override suspend fun <T> executeRequest(request: NetworkRequest, block: suspend (NetworkResponse) -> T): T {
        asked++
        val problem = problems.removeFirstOrNull() ?: return block(NetworkResponse(200))
        if (problem is HttpException) return block(problem.response)
        throw problem
    }
}

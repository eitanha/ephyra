package ephyra.shared.pictures

import coil3.network.HttpException
import coil3.network.NetworkClient
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import ephyra.core.CoreException
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/** How long it waits before each new try */
private val PAUSES = listOf(500.milliseconds, 2.seconds)

/** Downloads again what failed for a moment. That is safe, since asking for a picture changes nothing on the server */
class Retried(private val inner: NetworkClient) : NetworkClient {

    override suspend fun <T> executeRequest(
        request: NetworkRequest,
        block: suspend (NetworkResponse) -> T,
    ): T {
        for (pause in PAUSES) {
            try {
                return inner.executeRequest(request, block)
            } catch (problem: Exception) {
                if (!problem.canPass()) throw problem
            }
            delay(pause)
        }
        return inner.executeRequest(request, block)
    }

    private fun Exception.canPass() = when (this) {
        is HttpException -> response.code >= 500 // Coil throws it inside of block
        is IOException, is CoreException.Unreachable -> true
        else -> false // Also when no page needs the picture any more
    }
}

package ephyra.shared.images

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
private val RETRY_DELAYS = listOf(500.milliseconds, 2.seconds)

/** Downloads again what failed for a moment. That is safe, since asking for a picture changes nothing on the server */
class RetryingNetworkClient(private val client: NetworkClient) : NetworkClient {

    override suspend fun <T> executeRequest(
        request: NetworkRequest,
        block: suspend (NetworkResponse) -> T,
    ): T {
        for (retryDelay in RETRY_DELAYS) {
            try {
                return client.executeRequest(request, block)
            } catch (error: Exception) {
                if (!error.isTransient()) throw error
            }
            delay(retryDelay)
        }
        return client.executeRequest(request, block)
    }

    private fun Exception.isTransient() = when (this) {
        is HttpException -> response.code >= 500 // Coil throws it inside of block
        is IOException, is CoreException.Unreachable -> true
        else -> false // Also when no page needs the picture any more
    }
}

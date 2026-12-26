package ephyra.shared.images

import coil3.network.NetworkClient
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse

/** Where a picture is at this moment. The [headers] can hold the user's token, so they must never reach a log */
class ImageLocation(val url: String, val headers: Map<String, String> = emptyMap())

/** Downloads a picture from the address the server has at that moment */
class ResolvingNetworkClient(
    private val client: NetworkClient,
    private val resolve: suspend () -> ImageLocation,
) : NetworkClient {

    override suspend fun <T> executeRequest(
        request: NetworkRequest,
        block: suspend (NetworkResponse) -> T,
    ): T {
        val location = resolve()
        val headers = request.headers.newBuilder().addAll(location.headers).build()
        return client.executeRequest(request.copy(url = location.url, headers = headers), block)
    }

    private fun NetworkHeaders.Builder.addAll(headers: Map<String, String>) = apply { headers.forEach { (name, value) -> set(name, value) } }
}

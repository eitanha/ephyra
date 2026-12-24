package ephyra.shared.pictures

import coil3.network.NetworkClient
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse

/** Downloads a picture from the address the server has at that moment */
class ImageClient(
    private val http: NetworkClient,
    private val url: suspend () -> String,
) : NetworkClient {

    override suspend fun <T> executeRequest(
        request: NetworkRequest,
        block: suspend (NetworkResponse) -> T,
    ): T = http.executeRequest(request.copy(url = url()), block)
}

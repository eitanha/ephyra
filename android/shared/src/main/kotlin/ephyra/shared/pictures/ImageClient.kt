package ephyra.shared.pictures

import coil3.network.NetworkClient
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse

/** Where a picture is at this moment. The [headers] can hold the user's token, so they must never reach a log */
class Download(val url: String, val headers: Map<String, String> = emptyMap())

/** Downloads a picture from the address the server has at that moment */
class ImageClient(
    private val http: NetworkClient,
    private val where: suspend () -> Download,
) : NetworkClient {

    override suspend fun <T> executeRequest(
        request: NetworkRequest,
        block: suspend (NetworkResponse) -> T,
    ): T {
        val download = where()
        val headers = request.headers.newBuilder().addAll(download.headers).build()
        return http.executeRequest(request.copy(url = download.url, headers = headers), block)
    }

    private fun NetworkHeaders.Builder.addAll(more: Map<String, String>) = apply { more.forEach { (name, value) -> set(name, value) } }
}

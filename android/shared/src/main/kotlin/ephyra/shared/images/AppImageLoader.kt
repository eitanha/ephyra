package ephyra.shared.images

import android.content.Context
import coil3.EventListener
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.fetch.Fetcher
import coil3.intercept.Interceptor
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.network.CacheStrategy
import coil3.network.CacheStrategy.WriteResult
import coil3.network.ConnectivityChecker
import coil3.network.DeDupeConcurrentRequestStrategy
import coil3.network.HttpException
import coil3.network.NetworkClient
import coil3.network.NetworkFetcher
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.Options
import coil3.serviceLoaderEnabled
import ephyra.core.CoreImagesInterface
import ephyra.shared.ByteSize.Companion.mebibytes
import ephyra.shared.core.Log

/** Does not grow with the library */
private val MEMORY_CACHE_SIZE = 48.mebibytes

private const val HTTP_NOT_FOUND = 404

/** Coil, for every page of both apps, also before sign-in */
fun createImageLoader(context: Context, images: CoreImagesInterface, createHttpClient: () -> NetworkClient): ImageLoader =
    ImageLoader.Builder(context)
        .serviceLoaderEnabled(false) // It would only find the downloader that is given here
        .components {
            val fetchers = FetcherFactory(lazy(createHttpClient))
            add(NotFoundInterceptor)
            add(Keyer<SizedImage> { image, _ -> image.key })
            add(Keyer<PreviewSheetImage> { sheet, _ -> sheet.key })
            add(Fetcher.Factory<SizedImage> { image, options, loader ->
                fetchers.createFetcher(image.key, options, loader, image.shouldRetry) { ImageLocation(images.url(image.image, image.width.toUInt())) }
            })
            add(Fetcher.Factory<PreviewSheetImage> { sheet, options, loader -> fetchers.createFetcher(sheet.key, options, loader, resolve = sheet.resolve) })
        }
        .diskCache { DiskCache.Builder().directory(context.cacheDir.resolve("pictures")).build() }
        .memoryCache { MemoryCache.Builder().maxSizeBytes(MEMORY_CACHE_SIZE.inWholeBytes).build() }
        // Not the look into its memory, so that a picture that is there shows in the first frame
        .fetcherCoroutineContext(IMAGE_DISPATCHER)
        .decoderCoroutineContext(IMAGE_DISPATCHER)
        .eventListener(ErrorLogger)
        .build()

/** Coil's own downloader for each picture, which finds out where the picture is when it has to download it */
@OptIn(ExperimentalCoilApi::class)
private class FetcherFactory(private val createHttpClient: Lazy<NetworkClient>) {
    /** So a page that asks for what is still loading ahead waits for that, and does not start again */
    private val concurrentRequests = lazyOf(DeDupeConcurrentRequestStrategy())

    /** [shouldRetry] as in [SizedImage] */
    fun createFetcher(
        key: String,
        options: Options,
        loader: ImageLoader,
        shouldRetry: Boolean = true,
        resolve: suspend () -> ImageLocation,
    ): Fetcher = NetworkFetcher(
        url = key,
        options = options.copy(diskCacheKey = key),
        networkClient = lazy { ResolvingNetworkClient(createHttpClient.value, resolve).let { if (shouldRetry) RetryingNetworkClient(it) else it } },
        diskCache = lazy { loader.diskCache },
        cacheStrategy = lazyOf(SuccessOnlyCacheStrategy),
        connectivityChecker = lazyOf(ConnectivityChecker.ONLINE), // A home server also answers without the internet
        concurrentRequestStrategy = concurrentRequests,
    )
}

/** Coil also stores that a picture was not there, and then never asks for it again */
@OptIn(ExperimentalCoilApi::class)
private object SuccessOnlyCacheStrategy : CacheStrategy by CacheStrategy.DEFAULT {
    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ) = if (networkResponse.code in 200..299) WriteResult(networkResponse) else WriteResult.DISABLED
}

/**
 * Does not ask again for what the server just said it does not have. The page asks for the same picture right after its first screen has
 * loaded, and so a title takes the place of a logo at once
 */
private object NotFoundInterceptor : Interceptor {
    private val notFound = NotFoundCache()

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        if (request.data in notFound) return ErrorResult(image = null, request, HttpException(NetworkResponse(HTTP_NOT_FOUND)))

        val result = chain.proceed()
        val error = (result as? ErrorResult)?.throwable
        if (error is HttpException && error.response.code == HTTP_NOT_FOUND) notFound += request.data
        return result
    }
}

private object ErrorLogger : EventListener() {
    override fun onError(request: ImageRequest, result: ErrorResult) =
        Log.warn("pictures", "${(request.data as? SizedImage)?.key}: ${result.throwable}")
}

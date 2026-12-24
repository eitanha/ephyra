package ephyra.shared.pictures

import android.content.Context
import coil3.EventListener
import coil3.ImageLoader
import coil3.fetch.Fetcher
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.network.CacheStrategy
import coil3.network.ConcurrentRequestStrategy
import coil3.network.ConnectivityChecker
import coil3.network.NetworkClient
import coil3.network.NetworkFetcher
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.serviceLoaderEnabled
import ephyra.core.CoreImagesInterface
import ephyra.shared.core.Log

/** Does not grow with the library */
private const val IN_MEMORY = 48L * 1024 * 1024

/** Coil, for every page of both apps, also before sign-in */
fun pictureLoader(context: Context, images: CoreImagesInterface, http: () -> NetworkClient): ImageLoader =
    ImageLoader.Builder(context)
        .serviceLoaderEnabled(false) // It would only find the downloader that is given here
        .components {
            add(Keyer<Picture> { picture, _ -> picture.key })
            add(PictureFetchers(images, lazy(http)))
        }
        .memoryCache { MemoryCache.Builder().maxSizeBytes(IN_MEMORY).build() }
        .coroutineContext(Background)
        .eventListener(LogProblems)
        .build()

/** Coil's own downloader for each picture, which finds out where the picture is when it has to download it */
private class PictureFetchers(
    private val images: CoreImagesInterface,
    private val http: Lazy<NetworkClient>,
) : Fetcher.Factory<Picture> {

    override fun create(data: Picture, options: Options, imageLoader: ImageLoader): Fetcher = NetworkFetcher(
        url = data.key,
        options = options.copy(diskCacheKey = data.key),
        networkClient = lazy { ImageClient(http.value) { images.url(data.image, data.width.toUInt()) } },
        diskCache = lazy { imageLoader.diskCache },
        cacheStrategy = lazyOf(CacheStrategy.DEFAULT),
        connectivityChecker = lazyOf(ConnectivityChecker.ONLINE), // A home server also answers without the internet
        concurrentRequestStrategy = lazyOf(ConcurrentRequestStrategy.UNCOORDINATED),
    )
}

private object LogProblems : EventListener() {
    override fun onError(request: ImageRequest, result: ErrorResult) =
        Log.warn("pictures", "${(request.data as? Picture)?.key}: ${result.throwable}")
}

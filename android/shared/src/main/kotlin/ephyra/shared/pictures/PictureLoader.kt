package ephyra.shared.pictures

import android.content.Context
import coil3.EventListener
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.fetch.Fetcher
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.network.CacheStrategy
import coil3.network.CacheStrategy.WriteResult
import coil3.network.ConcurrentRequestStrategy
import coil3.network.ConnectivityChecker
import coil3.network.NetworkClient
import coil3.network.NetworkFetcher
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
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
            val downloads = Downloads(lazy(http))
            add(Keyer<Picture> { picture, _ -> picture.key })
            add(Keyer<SheetPicture> { sheet, _ -> sheet.key })
            add(Fetcher.Factory<Picture> { picture, options, loader ->
                downloads.fetcher(picture.key, options, loader) { Download(images.url(picture.image, picture.width.toUInt())) }
            })
            add(Fetcher.Factory<SheetPicture> { sheet, options, loader -> downloads.fetcher(sheet.key, options, loader, sheet.where) })
        }
        .diskCache { DiskCache.Builder().directory(context.cacheDir.resolve("pictures")).build() }
        .memoryCache { MemoryCache.Builder().maxSizeBytes(IN_MEMORY).build() }
        .coroutineContext(Background)
        .eventListener(LogProblems)
        .build()

/** Coil's own downloader for each picture, which finds out where the picture is when it has to download it */
@OptIn(ExperimentalCoilApi::class)
private class Downloads(private val http: Lazy<NetworkClient>) {
    fun fetcher(key: String, options: Options, loader: ImageLoader, where: suspend () -> Download): Fetcher = NetworkFetcher(
        url = key,
        options = options.copy(diskCacheKey = key),
        networkClient = lazy { ImageClient(http.value, where) },
        diskCache = lazy { loader.diskCache },
        cacheStrategy = lazyOf(OnlyPictures),
        connectivityChecker = lazyOf(ConnectivityChecker.ONLINE), // A home server also answers without the internet
        concurrentRequestStrategy = lazyOf(ConcurrentRequestStrategy.UNCOORDINATED),
    )
}

/** Coil also stores that a picture was not there, and then never asks for it again */
@OptIn(ExperimentalCoilApi::class)
private object OnlyPictures : CacheStrategy by CacheStrategy.DEFAULT {
    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ) = if (networkResponse.code in 200..299) WriteResult(networkResponse) else WriteResult.DISABLED
}

private object LogProblems : EventListener() {
    override fun onError(request: ImageRequest, result: ErrorResult) =
        Log.warn("pictures", "${(request.data as? Picture)?.key}: ${result.throwable}")
}

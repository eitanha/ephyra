package ephyra.shared.images

import android.content.Context
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import coil3.Image
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.decode.BlackholeDecoder
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import ephyra.shared.core.Log
import java.io.IOException
import kotlinx.coroutines.withContext

/** Many pictures next to each other in one file */
fun interface ImageSheet {
    /** One of them, in pixels of the sheet. Null when it is not there */
    suspend fun crop(left: Int, top: Int, width: Int, height: Int): Image?
}

/** Stores a sheet of previews on the device, unless it is there. False when that fails */
@OptIn(ExperimentalCoilApi::class)
suspend fun ImageLoader.downloadSheet(context: Context, sheet: PreviewSheetImage): Boolean {
    val request = ImageRequest.Builder(context)
        .data(sheet)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .decoderFactory(BlackholeDecoder.Factory())
        .build()
    return execute(request) is SuccessResult
}

/** Opens a sheet of previews, which is downloaded first if it has to be. Null when that fails */
suspend fun ImageLoader.loadSheet(context: Context, sheet: PreviewSheetImage): ImageSheet? {
    if (!downloadSheet(context, sheet)) return null
    return withContext(IMAGE_DISPATCHER) { readFromDisk(sheet)?.let(::decodeSheet) }
}

private fun ImageLoader.readFromDisk(sheet: PreviewSheetImage): ByteArray? =
    diskCache?.openSnapshot(sheet.key)?.use { it.data.toFile().readBytes() }

private fun decodeSheet(file: ByteArray): ImageSheet? = try {
    EncodedImageSheet(BitmapRegionDecoder.newInstance(file, 0, file.size))
} catch (e: IOException) {
    Log.warn("pictures", "a sheet of previews cannot be read: $e")
    null
}

/** Decodes only the picture that is asked for. The whole sheet takes 23 MB, and too long while a key is held */
private class EncodedImageSheet(private val decoder: BitmapRegionDecoder) : ImageSheet {
    override suspend fun crop(left: Int, top: Int, width: Int, height: Int): Image? = withContext(IMAGE_DISPATCHER) {
        val region = Rect(left, top, left + width, top + height)
        if (region.intersect(0, 0, decoder.width, decoder.height)) decoder.decodeRegion(region, null)?.asImage() else null
    }
}

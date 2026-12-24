package ephyra.shared.pictures

import android.content.Context
import android.graphics.Bitmap
import coil3.Image
import coil3.ImageLoader
import coil3.decode.BlackholeDecoder
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.bitmapConfig
import coil3.size.Dimension
import coil3.size.Size
import ephyra.core.VideoPreviews

/** Stores a sheet of previews on the device, without decoding it */
suspend fun ImageLoader.download(context: Context, sheet: SheetPicture) {
    val request = ImageRequest.Builder(context)
        .data(sheet)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .decoderFactory(BlackholeDecoder.Factory())
        .build()
    execute(request)
}

/** Loads a sheet of previews, each at most [width] pixels wide. Null when that fails */
suspend fun ImageLoader.sheet(context: Context, sheet: SheetPicture, of: VideoPreviews, width: Int): Image? {
    val request = ImageRequest.Builder(context)
        .data(sheet)
        .size(Size(width * of.columns.toInt(), Dimension.Undefined))
        .bitmapConfig(Bitmap.Config.RGB_565) // A sheet is big, and this takes half the memory
        .build()
    return (execute(request) as? SuccessResult)?.image
}

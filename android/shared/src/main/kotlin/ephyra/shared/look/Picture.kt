package ephyra.shared.look

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.roundToIntSize
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import coil3.transform.Transformation
import ephyra.core.Image
import ephyra.shared.pictures.Picture

/** A picture from the server, asked for at the [size] it is drawn. Decoration only: a text says what it is. [change] is made to it once, when it loads */
@Composable
fun Picture(
    image: Image,
    size: DpSize,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    change: Transformation? = null,
    retry: Boolean = true,
    loaded: () -> Unit = {},
    failed: () -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val request = remember(image, size, density, scale, change, retry) {
        context.request(image, size, density, scale, change, retry)
    }

    AsyncImage(
        request,
        contentDescription = null,
        modifier,
        onSuccess = { loaded() },
        onError = { failed() },
        contentScale = scale,
        alignment = alignment,
    )
}

/** What asks Coil for a picture as [Picture] draws it. One that was loaded ahead with the same is found in its memory again */
fun Context.request(
    image: Image,
    size: DpSize,
    density: Density,
    scale: ContentScale = ContentScale.Crop,
    change: Transformation? = null,
    retry: Boolean = true,
): ImageRequest = request(image, with(density) { size.toSize().roundToIntSize() }, scale, change, retry)

/**
 * The same in pixels. The server is asked for a picture as wide as [width]. The request gets the app's context, so none of the work
 * needs the main thread
 */
fun Context.request(
    image: Image,
    size: IntSize,
    scale: ContentScale = ContentScale.Crop,
    change: Transformation? = null,
    retry: Boolean = true,
    width: Int = size.width,
): ImageRequest = ImageRequest.Builder(applicationContext)
    .data(Picture(image, width, retry))
    .size(size.width, size.height)
    .scale(if (scale == ContentScale.Fit) Scale.FIT else Scale.FILL)
    .precision(Precision.INEXACT) // It is fitted while drawing
    .transformations(listOfNotNull(change))
    .build()

/** Null when it cannot be loaded */
suspend fun ImageRequest.load(): ImageBitmap? = (context.imageLoader.execute(this) as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()

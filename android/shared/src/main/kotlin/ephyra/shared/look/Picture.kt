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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.roundToIntSize
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.transformations
import coil3.toBitmap
import coil3.transform.Transformation
import ephyra.core.Image
import ephyra.shared.pictures.Picture

/**
 * A picture from the server, asked for at the [size] it is drawn. Decoration only: a text says what it is. [change] is made to it
 * once, when it loads. [whole] is how wide all of it is, when only a part of that fits.
 */
@Composable
fun Picture(
    image: Image,
    size: DpSize,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    change: Transformation? = null,
    whole: Dp = size.width,
    loaded: () -> Unit = {},
    failed: () -> Unit = {},
) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { size.toSize().roundToIntSize() }
    val ask = with(LocalDensity.current) { whole.roundToPx() }
    val request = remember(image, pixels, ask) {
        context.request(image, pixels, ask).transformations(listOfNotNull(change)).build()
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

/** What asks Coil for a picture, and the server for one that is [whole] pixels wide. It gets the app's context, so none of the work needs the main thread */
fun Context.request(image: Image, size: IntSize, whole: Int = size.width): ImageRequest.Builder = ImageRequest.Builder(applicationContext)
    .data(Picture(image, whole))
    .size(size.width, size.height)

/** Null when it cannot be loaded */
suspend fun ImageRequest.load(): ImageBitmap? = (context.imageLoader.execute(this) as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()

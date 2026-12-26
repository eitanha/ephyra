package ephyra.shared.ui.components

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
import ephyra.shared.images.imageRequest

/** A picture from the server, asked for at the [size] it is drawn. Decoration only: a text says what it is. [transformation] is made to it once, when it loads */
@Composable
fun RemoteImage(
    image: Image,
    size: DpSize,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    transformation: Transformation? = null,
    shouldRetry: Boolean = true,
    onLoaded: () -> Unit = {},
    onFailed: () -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val imageRequest = remember(image, size, density, contentScale, transformation, shouldRetry) {
        context.imageRequest(image, size, density, contentScale, transformation, shouldRetry)
    }

    AsyncImage(
        imageRequest,
        contentDescription = null,
        modifier,
        onSuccess = { onLoaded() },
        onError = { onFailed() },
        contentScale = contentScale,
        alignment = alignment,
    )
}

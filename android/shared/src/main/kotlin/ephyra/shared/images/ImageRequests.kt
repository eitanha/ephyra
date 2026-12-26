package ephyra.shared.images

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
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

/** What asks Coil for a picture as `RemoteImage` draws it. One that was loaded ahead with the same is found in its memory again */
fun Context.imageRequest(
    image: Image,
    size: DpSize,
    density: Density,
    contentScale: ContentScale = ContentScale.Crop,
    transformation: Transformation? = null,
    shouldRetry: Boolean = true,
): ImageRequest = imageRequest(image, with(density) { size.toSize().roundToIntSize() }, contentScale, transformation, shouldRetry)

/**
 * The same in pixels. The server is asked for a picture as wide as [sourceWidth]. The request gets the app's context, so none of the work
 * needs the main thread
 */
fun Context.imageRequest(
    image: Image,
    size: IntSize,
    contentScale: ContentScale = ContentScale.Crop,
    transformation: Transformation? = null,
    shouldRetry: Boolean = true,
    sourceWidth: Int = size.width,
): ImageRequest = ImageRequest.Builder(applicationContext)
    .data(SizedImage(image, sourceWidth, shouldRetry))
    .size(size.width, size.height)
    .scale(if (contentScale == ContentScale.Fit) Scale.FIT else Scale.FILL)
    .precision(Precision.INEXACT) // It is fitted while drawing
    .transformations(listOfNotNull(transformation))
    .build()

/** Null when it cannot be loaded */
suspend fun ImageRequest.loadBitmap(): ImageBitmap? = (context.imageLoader.execute(this) as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()

/** What asks Coil for a logo as `TitleLogo` draws it. It is not retried: the name takes its place at once, and would be missing meanwhile */
fun Context.logoRequest(image: Image, size: DpSize, density: Density) = logoRequest(image, with(density) { size.toSize().roundToIntSize() })

/** The same in pixels */
fun Context.logoRequest(image: Image, size: IntSize): ImageRequest = imageRequest(image, size, ContentScale.Fit, shouldRetry = false)

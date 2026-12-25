package ephyra.mobile.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.roundToIntSize
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import ephyra.core.Image
import ephyra.mobile.ui.Cropped
import ephyra.shared.look.request
import ephyra.shared.pictures.Picture

/**
 * A wide picture behind the text of a page, cut and darkened by its [shades]. Its place, as big as [size], can be higher than wide. So
 * the server is asked for all of its width, and not only for the part that fits, which would be too small.
 */
@Composable
fun Backdrop(image: Image, size: DpSize, shades: Cropped, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val request = remember(image, size, shades, density) { context.backdrop(image, size, shades, density) }

    AsyncImage(request, contentDescription = null, modifier, contentScale = ContentScale.Crop)
}

/** What asks Coil for it */
fun Context.backdrop(image: Image, size: DpSize, shades: Cropped, density: Density): ImageRequest {
    val (shown, whole) = with(density) { size.toSize().roundToIntSize() to maxOf(size.width, size.height * 16 / 9).roundToPx() }
    return request(image, shown).data(Picture(image, whole)).transformations(shades).build()
}

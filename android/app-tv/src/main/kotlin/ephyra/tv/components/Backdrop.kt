package ephyra.tv.components

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage
import coil3.request.transformations
import ephyra.core.Image
import ephyra.shared.look.request
import ephyra.tv.ui.Cropped
import ephyra.tv.ui.leaves

/** The picture behind a page, with the page's own [shades]. [gone] is how far it has faded, from 0 to 1 */
@Composable
fun Backdrop(image: Image, shades: Cropped, gone: () -> Float, loaded: () -> Unit = {}) {
    val context = LocalContext.current
    val size = LocalWindowInfo.current.containerSize
    val request = remember(image, size) { context.backdrop(image, size, shades) }

    AsyncImage(
        request,
        contentDescription = null,
        Modifier.fillMaxSize().leaves(gone),
        onSuccess = { loaded() },
        contentScale = ContentScale.Crop,
    )
}

/** What asks Coil for it. [size] is the screen's */
fun Context.backdrop(image: Image, size: IntSize, shades: Cropped) = request(image, size).transformations(shades).build()

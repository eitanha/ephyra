package ephyra.tv.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import coil3.compose.AsyncImage
import coil3.request.transformations
import ephyra.core.Image
import ephyra.tv.ui.Cropped
import ephyra.tv.ui.request

/** The picture behind a page, with the page's own [shades]. [gone] is how far it has faded, from 0 to 1 */
@Composable
fun Backdrop(image: Image, shades: Cropped, gone: () -> Float, loaded: () -> Unit = {}) {
    val context = LocalContext.current
    val size = LocalWindowInfo.current.containerSize
    val request = remember(image, size) { context.request(image, size).transformations(shades).build() }

    AsyncImage(
        request,
        contentDescription = null,
        Modifier.fillMaxSize().graphicsLayer {
            alpha = 1f - gone()
            // Fades the picture itself. The default fades a copy of the whole screen
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
        onSuccess = { loaded() },
        contentScale = ContentScale.Crop,
    )
}

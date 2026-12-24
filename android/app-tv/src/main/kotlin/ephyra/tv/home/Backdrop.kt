package ephyra.tv.home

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
import ephyra.tv.ui.request

/** Dark at the left, for the text, and at the top and the bottom, for the bar and the cards */
private val ForText = Cropped(
    "backdrop of Home",
    Shade(across = true, 0f to .95f, .3f to .7f, .6f to 0f),
    Shade(across = false, 0f to .6f, .18f to 0f, .45f to 0f, .72f to .9f, 1f to 1f),
)

/** The picture behind a page. [gone] is how far it has faded, from 0 to 1 */
@Composable
fun Backdrop(image: Image, gone: () -> Float, loaded: () -> Unit = {}) {
    val context = LocalContext.current
    val size = LocalWindowInfo.current.containerSize
    val request = remember(image, size) { context.request(image, size).transformations(ForText).build() }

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

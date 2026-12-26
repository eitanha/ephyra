package ephyra.shared.look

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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.roundToIntSize
import coil3.request.ImageRequest
import ephyra.core.Image

/**
 * The logo of a movie or series, or its [name] when there is none or it cannot be loaded. A [tight] logo is only as high as its picture
 * needs, up to [size], and has no height until it is there. [done] when the logo is there, and also when it could not be loaded
 */
@Composable
fun Name(
    name: String,
    logo: Image?,
    size: DpSize,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Colors.Text,
    tight: Boolean = false,
    done: () -> Unit = {},
) {
    var failed by remember(logo) { mutableStateOf(false) }

    if (logo == null || failed) {
        return Label(name, style, color, lines = 2, modifier = modifier.semantics { heading() })
    }
    val space = if (tight) Modifier.width(size.width).heightIn(max = size.height) else Modifier.size(size)
    val described = space.semantics {
        contentDescription = name
        heading()
    }
    Picture(
        logo,
        size,
        described,
        ContentScale.Fit,
        Alignment.BottomStart,
        retry = false,
        loaded = done,
        failed = { failed = true; done() },
    )
}

/** What asks Coil for a logo as [Name] draws it. It is not retried: the name takes its place at once, and would be missing meanwhile */
fun Context.logo(image: Image, size: DpSize, density: Density) = logo(image, with(density) { size.toSize().roundToIntSize() })

/** The same in pixels */
fun Context.logo(image: Image, size: IntSize): ImageRequest = request(image, size, ContentScale.Fit, retry = false)

/**
 * A [Name] with a [label] right above it, whatever the shape of the logo. That is known once the logo is there, so the label waits for it.
 * Only its drawing does: so a logo that was loaded ahead has its label in the same frame
 */
@Composable
fun LabeledName(name: String, logo: Image?, size: DpSize, style: TextStyle, space: Dp, label: @Composable () -> Unit) {
    var known by remember(logo) { mutableStateOf(logo == null) }

    Column(verticalArrangement = Arrangement.spacedBy(space)) {
        Box(Modifier.drawWithContent { if (known) drawContent() }) { label() }
        Name(name, logo, size, style, tight = true, done = { known = true })
    }
}

package ephyra.shared.ui.components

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
import ephyra.shared.ui.theme.Colors

/**
 * The logo of a movie or series, or its [name] when there is none or it cannot be loaded. With [shouldWrapHeight] a logo is only as high as its
 * picture needs, up to [size], and has no height until it is there. [onReady] when the logo is there, and also when it could not be loaded
 */
@Composable
fun TitleLogo(
    name: String,
    logo: Image?,
    size: DpSize,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Colors.Text,
    shouldWrapHeight: Boolean = false,
    onReady: () -> Unit = {},
) {
    var hasFailed by remember(logo) { mutableStateOf(false) }

    if (logo == null || hasFailed) {
        return Label(name, style, color, maxLines = 2, modifier = modifier.semantics { heading() })
    }
    val bounds = if (shouldWrapHeight) Modifier.width(size.width).heightIn(max = size.height) else Modifier.size(size)
    val described = bounds.semantics {
        contentDescription = name
        heading()
    }
    RemoteImage(
        logo,
        size,
        described,
        ContentScale.Fit,
        Alignment.BottomStart,
        shouldRetry = false,
        onLoaded = onReady,
        onFailed = { hasFailed = true; onReady() },
    )
}

/**
 * A [TitleLogo] with a [label] right above it, whatever the shape of the logo. That is known once the logo is there, so the label waits for it.
 * Only its drawing does: so a logo that was loaded ahead has its label in the same frame
 */
@Composable
fun LabeledTitleLogo(name: String, logo: Image?, size: DpSize, style: TextStyle, spacing: Dp, label: @Composable () -> Unit) {
    var isReady by remember(logo) { mutableStateOf(logo == null) }

    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        Box(Modifier.drawWithContent { if (isReady) drawContent() }) { label() }
        TitleLogo(name, logo, size, style, shouldWrapHeight = true, onReady = { isReady = true })
    }
}

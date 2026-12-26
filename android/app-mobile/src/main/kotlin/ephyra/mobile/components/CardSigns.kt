package ephyra.mobile.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.shared.R as Shared
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.theme.Colors

/** For the card of what the page is about, or of what plays. The line is outside of the picture, with a gap */
fun Modifier.lineAroundPicture() = drawBehind {
    val out = 3.dp.toPx()
    drawRoundRect(
        Colors.Eyebrow,
        Offset(-out, -out),
        Size(size.width + 2 * out, size.width * 9 / 16 + 2 * out),
        CornerRadius(11.dp.toPx()),
        Stroke(2.dp.toPx()),
    )
}

@Composable
fun BoxScope.WatchedSign() {
    val says = stringResource(Shared.string.details_watched)

    Box(
        Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).background(Colors.Primary, CircleShape).semantics { contentDescription = says },
        Alignment.Center,
    ) { Icon(Shared.drawable.ic_check, Colors.OnPrimary, Modifier.size(12.dp)) }
}

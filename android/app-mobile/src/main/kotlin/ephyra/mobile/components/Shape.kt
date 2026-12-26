package ephyra.mobile.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.CardLook
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.ui.components.ShimmerState
import ephyra.shared.ui.theme.Colors

/** Grey, as big as its [modifier] says, where something will be once the page has loaded. All shapes of a page have the same [shimmer] of light */
@Composable
fun Shape(shimmer: ShimmerState, modifier: Modifier, color: Color = Colors.Loading, corner: Dp = 5.dp) {
    val window = LocalWindowInfo.current.containerSize
    var place by remember { mutableStateOf(Offset.Zero) }

    Spacer(
        modifier.onPlaced { place = it.positionInWindow() }.drawBehind {
            val alpha = shimmer.alpha(place.x / window.width, place.y / window.height)
            drawRoundRect(color, cornerRadius = CornerRadius(minOf(corner.toPx(), size.minDimension / 2)), alpha = alpha)
        },
    )
}

/** Where a button will be. Its ends are round */
@Composable
fun ButtonShape(shimmer: ShimmerState, modifier: Modifier, color: Color = Colors.Loading) = Shape(shimmer, modifier, color, corner = Dp.Infinity)

/** Where a row of cards will be */
@Composable
fun RowShapes(shimmer: ShimmerState, look: CardLook) {
    Column(Modifier.padding(sideEdges()), Arrangement.spacedBy(sizes().underTitle + 3.dp)) {
        Shape(shimmer, Modifier.size(150.dp, 18.dp))
        // As many as fit on any screen. They are cut off at its side
        Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true), Arrangement.spacedBy(sizes().betweenCards)) {
            repeat(8) { CardShape(shimmer, look) }
        }
    }
}

/** A picture and the two lines under it */
@Composable
fun CardShape(shimmer: ShimmerState, look: CardLook) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Shape(shimmer, Modifier.size(look.picture), corner = 8.dp)
        Shape(shimmer, Modifier.size(look.picture.width * .6f, 13.dp))
        Shape(shimmer, Modifier.size(look.picture.width * .4f, 11.dp))
    }
}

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
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.look.Colors
import ephyra.shared.look.rememberWave

/** Grey, where something will be once the page has loaded. The wave of light goes over it */
@Composable
fun Shape(width: Dp, height: Dp, modifier: Modifier = Modifier, color: Color = Colors.Loading, corner: Dp = 5.dp) {
    val wave = rememberWave()
    val window = LocalWindowInfo.current.containerSize
    var place by remember { mutableStateOf(Offset.Zero) }

    Spacer(
        modifier.size(width, height).onPlaced { place = it.positionInWindow() }.drawBehind {
            val alpha = wave.alpha(place.x / window.width, place.y / window.height)
            drawRoundRect(color, cornerRadius = CornerRadius(corner.toPx()), alpha = alpha)
        },
    )
}

/** Where a button will be */
@Composable
fun ButtonShape(width: Dp, height: Dp, modifier: Modifier = Modifier, color: Color = Colors.Loading) =
    Shape(width, height, modifier, color, corner = height / 2)

/** Where a row of cards will be, each [width] wide and with a picture [height] high */
@Composable
fun RowShapes(width: Dp, height: Dp) {
    Column(Modifier.padding(sideEdges()), Arrangement.spacedBy(sizes().underTitle + 3.dp)) {
        Shape(150.dp, 18.dp)
        // As many as fit on any screen. They are cut off at its side
        Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true), Arrangement.spacedBy(sizes().betweenCards)) {
            repeat(8) { CardShape(width, height) }
        }
    }
}

/** A picture and the two lines under it */
@Composable
fun CardShape(width: Dp, height: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Shape(width, height, corner = 8.dp)
        Shape(width * .6f, 13.dp)
        Shape(width * .4f, 11.dp)
    }
}

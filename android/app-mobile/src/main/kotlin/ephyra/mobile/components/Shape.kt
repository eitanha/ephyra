package ephyra.mobile.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.look.Colors

/** Grey, where something will be once the page has loaded */
@Composable
fun Shape(width: Dp, height: Dp, modifier: Modifier = Modifier, color: Color = Colors.Shape, corner: Dp = 5.dp) =
    Spacer(modifier.size(width, height).background(color, RoundedCornerShape(corner)))

/** Where a row of cards will be, each [width] wide and with a picture [height] high */
@Composable
fun RowShapes(width: Dp, height: Dp) {
    Column(Modifier.padding(sideEdges()), Arrangement.spacedBy(sizes().underTitle + 3.dp)) {
        Shape(160.dp, 18.dp)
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

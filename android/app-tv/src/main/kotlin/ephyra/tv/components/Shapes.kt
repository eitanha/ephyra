package ephyra.tv.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.size
import ephyra.shared.ui.components.ShimmerState
import ephyra.shared.ui.components.rememberShimmerState
import ephyra.shared.ui.theme.Colors

/** A page while it loads: grey where its content will be, with a wave of light over it. The [buttons] have round ends */
@Composable
fun Shapes(texts: List<DpRect>, cards: List<DpRect> = emptyList(), buttons: List<DpRect> = emptyList(), color: Color = Colors.Loading) {
    val shimmer = rememberShimmerState()

    Spacer(
        Modifier.fillMaxSize().drawBehind {
            for (text in texts) shape(text, shimmer, color, corner = 2.5.dp)
            for (card in cards) shape(card, shimmer, color, corner = 6.dp)
            for (button in buttons) shape(button, shimmer, color, corner = button.height / 2)
        },
    )
}

private fun DrawScope.shape(at: DpRect, shimmer: ShimmerState, color: Color, corner: Dp) {
    val place = Offset(at.left.toPx(), at.top.toPx())
    val alpha = shimmer.alpha(place.x / size.width, place.y / size.height)
    drawRoundRect(color, place, at.size.toSize(), CornerRadius(corner.toPx()), alpha = alpha)
}

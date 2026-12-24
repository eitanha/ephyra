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
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.size
import ephyra.shared.look.Colors
import ephyra.shared.texts.line

/** A page while it loads: grey where its content will be. [lines] are texts and buttons, with round ends */
@Composable
fun Shapes(lines: List<DpRect>, pictures: List<DpRect>, color: Color = Colors.Shape) = Spacer(
    Modifier.fillMaxSize().drawBehind {
        for (line in lines) shape(line, color, corner = line.height.toPx() / 2)
        for (picture in pictures) shape(picture, color, corner = 6.dp.toPx())
    },
)

private fun DrawScope.shape(at: DpRect, color: Color, corner: Float) =
    drawRoundRect(color, Offset(at.left.toPx(), at.top.toPx()), at.size.toSize(), CornerRadius(corner))

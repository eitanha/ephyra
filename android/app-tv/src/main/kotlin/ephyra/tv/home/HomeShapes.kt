package ephyra.tv.home

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.size
import ephyra.tv.ui.Colors

/** Where Featured and the first row will be. The small ones are texts and buttons, with round ends */
private val Lines = listOf(
    DpRect(48.dp, 81.dp, 108.dp, 90.dp),
    DpRect(48.dp, 200.dp, 258.dp, 212.dp),
    DpRect(48.dp, 222.dp, 408.dp, 233.dp),
    DpRect(48.dp, 241.dp, 368.dp, 252.dp),
    DpRect(48.dp, 278.dp, 183.dp, 314.dp),
    DpRect(193.dp, 278.dp, 298.dp, 314.dp),
    DpRect(48.dp, 344.dp, 178.dp, 358.dp),
)
private val Pictures = listOf(DpRect(48.dp, 100.dp, 280.dp, 190.dp)) +
    List(9) { DpRect((48 + 108 * it).dp, 368.dp, (144 + 108 * it).dp, 512.dp) }

/** Home while it loads */
@Composable
fun HomeShapes() = Spacer(
    Modifier.fillMaxSize().drawBehind {
        for (line in Lines) shape(line, corner = line.height.toPx() / 2)
        for (picture in Pictures) shape(picture, corner = 6.dp.toPx())
    },
)

private fun DrawScope.shape(at: DpRect, corner: Float) =
    drawRoundRect(Colors.Shape, Offset(at.left.toPx(), at.top.toPx()), at.size.toSize(), CornerRadius(corner))

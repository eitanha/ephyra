package ephyra.tv.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import ephyra.shared.look.Colors

/** How much of something is watched, from 0 to 1 */
@Composable
fun ProgressLine(part: Float, modifier: Modifier = Modifier) = Spacer(
    modifier.height(2.5.dp).drawBehind { drawProgressLine(part, Offset.Zero, size) },
)

fun DrawScope.drawProgressLine(part: Float, at: Offset, size: Size) {
    val corner = CornerRadius(size.height / 2)
    drawRoundRect(Colors.ProgressLine, at, size, corner)
    drawRoundRect(Colors.Progress, at, Size(size.width * part.coerceIn(0f, 1f), size.height), corner)
}

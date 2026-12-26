package ephyra.shared.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import ephyra.shared.ui.theme.Colors

/** The [progress] is how much of something is watched, from 0 to 1. As thick as the [modifier] makes it */
@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier) = Spacer(modifier.drawBehind { drawProgressBar(progress, Offset.Zero, size) })

fun DrawScope.drawProgressBar(progress: Float, topLeft: Offset, size: Size) {
    val corner = CornerRadius(size.height / 2)
    drawRoundRect(Colors.ProgressTrack, topLeft, size, corner)
    drawRoundRect(Colors.Progress, topLeft, Size(size.width * progress.coerceIn(0f, 1f), size.height), corner)
}

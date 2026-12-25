package ephyra.shared.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import coil3.toBitmap
import ephyra.shared.look.Colors
import kotlin.math.roundToInt

private val Shape = RoundedCornerShape(8.dp)

/** The film at the mark, as big as [size]. Grey until its picture is there */
@Composable
fun SeekPicture(preview: Preview, size: DpSize, modifier: Modifier) {
    val picture = remember(preview) { preview.picture?.toBitmap()?.asImageBitmap() }

    Spacer(
        modifier
            .size(size)
            .clip(Shape)
            .background(Colors.NoPreview)
            .drawBehind { if (picture != null) drawFilling(picture) }
            .border(1.dp, Colors.PreviewLine, Shape),
    )
}

/** Fills the place it has, and leaves out what is over at two sides */
private fun DrawScope.drawFilling(picture: ImageBitmap) {
    val scale = minOf(picture.width / size.width, picture.height / size.height)
    val shown = IntSize((size.width * scale).roundToInt(), (size.height * scale).roundToInt())
    val from = IntOffset((picture.width - shown.width) / 2, (picture.height - shown.height) / 2)

    drawImage(picture, srcOffset = from, srcSize = shown, dstSize = size.toIntSize())
}

/** In the middle over the mark on the bar, but never further than its ends. It takes no space of the bar's */
fun Modifier.over(mark: Float, gap: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    layout(0, 0) {
        val left = (constraints.maxWidth * mark - placeable.width / 2f).roundToInt()
        val furthest = (constraints.maxWidth - placeable.width).coerceAtLeast(0) // The bar can be the narrower one, in split screen
        placeable.place(left.coerceIn(0, furthest), -placeable.height - gap.roundToPx())
    }
}

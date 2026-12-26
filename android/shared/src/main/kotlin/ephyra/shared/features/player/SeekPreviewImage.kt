package ephyra.shared.features.player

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
import ephyra.shared.ui.theme.Colors
import kotlin.math.roundToInt

private val SHAPE = RoundedCornerShape(8.dp)

/** The film at the mark, as big as [size]. Grey until its picture is there */
@Composable
fun SeekPreviewImage(preview: SeekPreview, size: DpSize, modifier: Modifier) {
    val image = remember(preview) { preview.image?.toBitmap()?.asImageBitmap() }

    Spacer(
        modifier
            .size(size)
            .clip(SHAPE)
            .background(Colors.NoPreview)
            .drawBehind { if (image != null) drawCropped(image) }
            .border(1.dp, Colors.PreviewLine, SHAPE),
    )
}

/** Fills the place it has, and leaves out what is over at two sides */
private fun DrawScope.drawCropped(image: ImageBitmap) {
    val scale = minOf(image.width / size.width, image.height / size.height)
    val sourceSize = IntSize((size.width * scale).roundToInt(), (size.height * scale).roundToInt())
    val sourceOffset = IntOffset((image.width - sourceSize.width) / 2, (image.height - sourceSize.height) / 2)

    drawImage(image, srcOffset = sourceOffset, srcSize = sourceSize, dstSize = size.toIntSize())
}

/** In the middle over the mark on the bar, but never further than its ends. It takes no space of the bar's */
fun Modifier.centeredAbove(fraction: Float, gap: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    layout(0, 0) {
        val left = (constraints.maxWidth * fraction - placeable.width / 2f).roundToInt()
        val maxLeft = (constraints.maxWidth - placeable.width).coerceAtLeast(0) // The bar can be the narrower one, in split screen
        placeable.place(left.coerceIn(0, maxLeft), -placeable.height - gap.roundToPx())
    }
}

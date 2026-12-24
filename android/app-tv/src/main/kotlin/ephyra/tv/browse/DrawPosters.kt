package ephyra.tv.browse

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import ephyra.tv.components.PosterCorner
import ephyra.tv.components.PosterSize
import ephyra.tv.ui.Colors
import kotlin.math.roundToInt

/** How much bigger the poster with the remote is, as [ephyra.tv.ui.FocusRing] has it */
private const val GROWN = 1.05f

/** One line of posters, with its heading. [parts] is null until they are being made */
fun DrawScope.drawLine(line: GridLine, parts: LineParts?, look: (Int) -> Float) {
    val margin = 48.dp.toPx()
    val step = (size.width - 2 * margin - PosterSize.width.toPx()) / (COLUMNS - 1)
    val top = if (line.heading == null) 0f else 33.dp.toPx()

    parts?.heading?.let { drawText(it, Colors.Text, Offset(margin, 0f)) }
    for (column in line.items.indices) {
        // On whole pixels, so the pictures stay sharp
        translate((margin + column * step).roundToInt().toFloat(), top) {
            drawPoster(parts?.posters?.get(column), look(line.first + column))
        }
    }
}

/** [focused] is how much it shows that the remote is on it, from 0 to 1 */
private fun DrawScope.drawPoster(parts: PosterParts?, focused: Float) {
    val poster = PosterSize.toSize()

    scale(lerp(1f, GROWN, focused), Offset(poster.width / 2, poster.height / 2)) {
        drawPicture(parts, poster)
        parts?.unwatched?.let { drawUnwatched(it, poster) }
        if (focused > 0f) drawRing(poster, focused)
    }
    translate(top = poster.height + lerp(7f, 11f, focused).dp.toPx()) {
        parts?.name?.let { drawText(it, Colors.Text) }
        parts?.detail?.let { drawText(it, Colors.Detail, Offset(0f, 15.dp.toPx())) }
    }
}

/** Dark until its picture is there, or when there is none */
private fun DrawScope.drawPicture(parts: PosterParts?, size: Size) {
    val picture = parts?.picture
    if (picture != null) drawImage(picture) else drawRoundRect(Colors.Shape, size = size, cornerRadius = CornerRadius(PosterCorner.toPx()))
}

/** How many episodes are left, at the top right */
private fun DrawScope.drawUnwatched(count: TextLayoutResult, poster: Size) {
    val height = 13.dp.toPx()
    val width = (count.size.width + 8.dp.toPx()).coerceAtLeast(height)
    val at = Offset(poster.width - 5.dp.toPx() - width, 5.dp.toPx())

    drawRoundRect(Colors.Primary, at, Size(width, height), CornerRadius(height / 2))
    drawText(count, Colors.OnPrimary, at + Offset((width - count.size.width) / 2, (height - count.size.height) / 2))
}

/** Around the picture, not over it */
private fun DrawScope.drawRing(poster: Size, shown: Float) {
    val line = 2.dp.toPx()
    drawRoundRect(
        Colors.Focus,
        Offset(-line / 2, -line / 2),
        Size(poster.width + line, poster.height + line),
        CornerRadius(PosterCorner.toPx() + line / 2),
        Stroke(line),
        alpha = shown,
    )
}

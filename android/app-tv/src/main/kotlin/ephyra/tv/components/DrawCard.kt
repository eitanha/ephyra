package ephyra.tv.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import ephyra.tv.R
import ephyra.tv.ui.Colors

/** How much bigger the picture of the card with the remote is */
private const val GROWN = 1.05f

/** The icons on cards */
class CardIcons(val check: Painter, val play: Painter)

@Composable
fun rememberCardIcons() = CardIcons(painterResource(R.drawable.ic_check), painterResource(R.drawable.ic_play))

/** A card without its [about][drawAbout] text. [parts] is null until they are being made. [focused] is how much it shows that the remote is on it, from 0 to 1 */
fun DrawScope.drawCard(parts: CardParts?, look: CardLook, focused: Float, icons: CardIcons? = null) {
    val picture = look.picture.toSize()

    translate(left = (look.width - look.picture.width).toPx() / 2) {
        scale(lerp(1f, GROWN, focused), Offset(picture.width / 2, picture.height / 2)) {
            drawPicture(parts, look, picture)
            if (parts != null) drawMarks(parts, picture, icons)
            if (focused > 0f) drawRing(picture, look.corner, 2.dp, Colors.Focus, alpha = focused)
        }
    }
    val texts = parts?.texts ?: return
    drawText(texts.title, Colors.Text, Offset(0f, picture.height + dropped(focused)))
    drawText(texts.detail, Colors.Detail, Offset(0f, look.detailTop(this).toPx() + dropped(focused) - 7.dp.toPx()))
}

/** The text under a card, by itself, because it can fade */
fun DrawScope.drawAbout(parts: CardParts?, look: CardLook, focused: Float) {
    parts?.texts?.about?.let { drawText(it, Colors.Label, Offset(0f, look.aboutTop(this).toPx() + dropped(focused) - 7.dp.toPx())) }
}

/** The texts move out of the way of the ring */
private fun DrawScope.dropped(focused: Float) = lerp(7f, 11f, focused).dp.toPx()

/** Dark until its picture is there, or when there is none */
private fun DrawScope.drawPicture(parts: CardParts?, look: CardLook, size: Size) {
    val picture = parts?.picture
    if (picture != null) {
        drawImage(picture)
    } else {
        drawRoundRect(Colors.Shape, size = size, cornerRadius = CornerRadius(look.corner.toPx()))
        parts?.texts?.initials?.let { drawInside(it, Rect(Offset.Zero, size), Colors.Detail) }
    }
    if (look.round) drawCircle(Colors.PanelFocus, size.width / 2 - .5.dp.toPx(), Offset(size.width / 2, size.height / 2), style = Stroke(1.dp.toPx()))
}

private fun DrawScope.drawMarks(parts: CardParts, picture: Size, icons: CardIcons?) {
    val card = parts.card
    if (card.progress > 0f) drawProgress(card.progress, picture)
    if (card.current) drawRing(picture, 6.dp, 1.dp, Colors.Eyebrow, gap = 1.dp)
    parts.texts?.unwatched?.let { drawUnwatched(it, picture) }
    if (icons == null) return
    if (card.watched) drawWatched(icons.check, picture)
    if (card.plays) drawPlays(icons.play, picture)
}

/** How many episodes are left, at the top right */
private fun DrawScope.drawUnwatched(count: TextLayoutResult, picture: Size) {
    val height = 13.dp.toPx()
    val width = (count.size.width + 8.dp.toPx()).coerceAtLeast(height)
    val place = Rect(Offset(picture.width - 5.dp.toPx() - width, 5.dp.toPx()), Size(width, height))

    drawRoundRect(Colors.Primary, place.topLeft, place.size, CornerRadius(height / 2))
    drawInside(count, place, Colors.OnPrimary)
}

/** A check at the top right */
private fun DrawScope.drawWatched(check: Painter, picture: Size) {
    val radius = 7.5.dp.toPx()
    val middle = Offset(picture.width - 6.dp.toPx() - radius, 6.dp.toPx() + radius)

    drawCircle(Colors.Primary, radius, middle)
    drawIcon(check, middle, 9.dp.toPx(), Colors.OnPrimary)
}

/** In the middle of something that plays at once */
private fun DrawScope.drawPlays(play: Painter, picture: Size) {
    val middle = Offset(picture.width / 2, picture.height / 2)

    drawCircle(Colors.Scrim, 15.dp.toPx(), middle)
    drawCircle(Colors.ScrimLine, 14.75.dp.toPx(), middle, style = Stroke(.5.dp.toPx()))
    drawIcon(play, middle, play.intrinsicSize.width, Colors.Text)
}

/** A line at the bottom, with a shade behind it that is much higher */
private fun DrawScope.drawProgress(watched: Float, picture: Size) {
    val shade = picture.height - 45.dp.toPx()
    val corner = CornerRadius(6.dp.toPx())
    val path = Path().apply { addRoundRect(RoundRect(0f, shade, picture.width, picture.height, bottomLeftCornerRadius = corner, bottomRightCornerRadius = corner)) }
    drawPath(path, Brush.verticalGradient(0f to Color.Transparent, 1f to Colors.Scrim, startY = shade, endY = picture.height))

    val line = Size(picture.width - 12.dp.toPx(), 2.5.dp.toPx())
    val at = Offset(6.dp.toPx(), picture.height - 6.dp.toPx() - line.height)
    drawRoundRect(Colors.ProgressLine, at, line, CornerRadius(line.height / 2))
    drawRoundRect(Colors.Progress, at, Size(line.width * watched, line.height), CornerRadius(line.height / 2))
}

/** Around the picture and not over it, with a [gap] to it */
private fun DrawScope.drawRing(picture: Size, corner: Dp, width: Dp, color: Color, gap: Dp = 0.dp, alpha: Float = 1f) {
    val out = (gap + width / 2).toPx()
    drawRoundRect(
        color,
        Offset(-out, -out),
        Size(picture.width + 2 * out, picture.height + 2 * out),
        CornerRadius(corner.toPx() + out),
        Stroke(width.toPx()),
        alpha,
    )
}

private fun DrawScope.drawInside(text: TextLayoutResult, place: Rect, color: Color) {
    val size = text.size.toSize()
    drawText(text, color, place.center - Offset(size.width / 2, size.height / 2))
}

private fun DrawScope.drawIcon(icon: Painter, middle: Offset, size: Float, color: Color) =
    translate(middle.x - size / 2, middle.y - size / 2) {
        with(icon) { draw(Size(size, size), colorFilter = ColorFilter.tint(color)) }
    }

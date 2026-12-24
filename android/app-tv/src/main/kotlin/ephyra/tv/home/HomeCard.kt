package ephyra.tv.home

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import ephyra.tv.ui.Colors
import kotlin.math.roundToInt

/** Draws the cards of a row that are on the screen, with their top at [top]. For [grown], see [RowMotion] */
fun DrawScope.drawCards(motion: RowMotion, parts: RowParts, top: Float, grown: Float) {
    val scale = lerp(motion.small.scale, motion.sizes.scale, grown)

    for (index in motion.visible(grown)) {
        val left = motion.left(index, grown)
        val width = motion.width(index, grown)
        if (left > size.width) break
        if (left + width < 0f) continue

        withTransform({
            translate(left, top)
            scale(scale, scale, Offset.Zero)
        }) {
            drawCard(parts[index], scale, width / scale, motion.open(index), motion.ring(index))
        }
    }
}

/**
 * A tall part of the backdrop, or all of it when [open]. Everything has the size it has on the first screen, and the canvas makes it
 * [scale] times as big. Only the corners and the ring stay the same.
 */
private fun DrawScope.drawCard(parts: HomeCardParts?, scale: Float, width: Float, open: Float, ring: Float) {
    val shown = Size(width, CardHeight.toPx())
    val corner = 6.dp.toPx() / scale
    val outline = Path().apply { addRoundRect(RoundRect(0f, 0f, shown.width, shown.height, CornerRadius(corner))) }

    if (ring > 0f) drawRing(shown, corner, 2.dp.toPx() / scale * ring, alpha = ring)
    clipPath(outline) { drawGround(parts, scale, shown, open) }
    if (parts == null) return

    val watched = parts.progress?.watched
    val up = if (watched == null) 12.dp.toPx() else 20.dp.toPx()
    drawBrand(parts, open, up)
    if (watched != null) drawWatched(watched, open, shown.width)
    if (open > 0f) parts.progress?.text?.let { drawText(it, Colors.CardDetail, beside(it, shown.width, up), alpha = open) }
}

private fun DrawScope.drawRing(card: Size, corner: Float, line: Float, alpha: Float) = drawRoundRect(
    Colors.Focus,
    Offset(-line / 2, -line / 2),
    Size(card.width + line, card.height + line),
    CornerRadius(corner + line / 2),
    Stroke(line),
    alpha,
)

private fun DrawScope.drawGround(parts: HomeCardParts?, scale: Float, shown: Size, open: Float) {
    val picture = parts?.picture ?: return drawRect(Colors.Shape, size = shown)

    if (parts.ground == Ground.Poster) return drawPoster(picture, shown, open)

    drawBackdrop(picture, scale, open)
    if (open > 0f) drawCornerShade(open)
}

/** Always as big as the open card. A narrow one shows its middle */
private fun DrawScope.drawBackdrop(picture: ImageBitmap, scale: Float, open: Float) {
    val whole = IntSize((CardWidth + CardGrowth).roundToPx(), CardHeight.roundToPx())
    val slid = lerp(-CardGrowth.toPx() / 2, 0f, open)

    // Moved by whole pixels of the screen, so the picture stays sharp
    translate(left = (slid * scale).roundToInt() / scale) { drawImage(picture, dstSize = whole) }
}

/** Fills a narrow card, and stays at the right side of an open one */
private fun DrawScope.drawPoster(picture: ImageBitmap, shown: Size, open: Float) {
    val whole = IntSize(CardWidth.roundToPx(), CardHeight.roundToPx())

    if (open > 0f) drawRect(Colors.Shape, size = shown)
    translate(left = shown.width - CardWidth.toPx()) { drawImage(picture, dstSize = whole) }
}

private val CornerShade = arrayOf(0f to .92f, .38f to .78f, .7f to .36f, 1f to 0f)
    .map { (at, covered) -> at to Colors.Ground.copy(alpha = covered) }
    .toTypedArray()

/** One for all the cards, made again only for another density of the screen */
private var cornerShade: Pair<Float, Brush>? = null

/** The soft dark shade behind the logo of the open card, 200 by 125 dp */
private fun DrawScope.drawCornerShade(open: Float) {
    val radius = 200.dp.toPx()
    val brush = cornerShade?.takeIf { it.first == radius }?.second
        ?: Brush.radialGradient(*CornerShade, center = Offset(0f, radius), radius = radius).also { cornerShade = radius to it }

    val top = CardHeight.toPx() - radius

    withTransform({
        translate(top = top)
        scale(1f, .625f, Offset(0f, radius))
    }) {
        drawRect(brush, size = Size(radius, radius), alpha = open)
    }
}

/** The logo, or the title without one. A poster says what it is by itself, so it only gets one beside it when open */
private fun DrawScope.drawBrand(parts: HomeCardParts, open: Float, up: Float) {
    val onPoster = parts.ground == Ground.Poster
    val alpha = if (onPoster) open else 1f
    if (alpha == 0f) return

    val moved = if (onPoster) 1f else open
    parts.logo?.let { drawLogo(it, moved, up, alpha) }
    parts.title?.let { drawTitle(it, moved, up, alpha) }
}

/** At the bottom center, and at the bottom left when open */
private fun DrawScope.drawLogo(logo: ImageBitmap, open: Float, up: Float, alpha: Float) {
    val space = androidx.compose.ui.unit.lerp(LogoBox, OpenLogoBox, open).toSize()
    val fit = minOf(space.width / logo.width, space.height / logo.height)
    val left = 12.dp.toPx() + (space.width - logo.width * fit) * lerp(.5f, 0f, open)
    val top = CardHeight.toPx() - up - logo.height * fit

    // Scaled by the canvas and not to a size in whole pixels, so it grows evenly
    withTransform({
        translate(left, top)
        scale(fit, fit, Offset.Zero)
    }) {
        drawImage(logo, alpha = alpha)
    }
}

/** One line grows with the card. Several lines stand in another way when it is open, so there one title fades into the other */
private fun DrawScope.drawTitle(title: CardTitle, open: Float, up: Float, alpha: Float) {
    val (narrow, wide) = title.narrow.text to title.open.text
    val bottom = CardHeight.toPx() - up

    if (narrow.lineCount == 1 && wide.lineCount == 1) {
        val smallest = narrow.layoutInput.style.fontSize.value / wide.layoutInput.style.fontSize.value
        val grown = lerp(smallest, 1f, open)
        val left = lerp((CardWidth.toPx() - wide.getLineRight(0) * smallest) / 2, 12.dp.toPx(), open)
        return with(title.open) { draw(left, bottom - wide.size.height * grown, grown, alpha) }
    }
    if (open < 1f) with(title.narrow) { draw(6.dp.toPx(), bottom - narrow.size.height, alpha = (1f - open) * alpha) }
    if (open > 0f) with(title.open) { draw(12.dp.toPx(), bottom - wide.size.height, alpha = open * alpha) }
}

private fun DrawScope.drawWatched(watched: Float, open: Float, width: Float) {
    val inset = lerp(8f, 12f, open).dp.toPx()
    val bar = Size(width - 2 * inset, 2.5.dp.toPx())
    val at = Offset(inset, CardHeight.toPx() - 10.dp.toPx() - bar.height)
    val corner = CornerRadius(bar.height / 2)

    drawRoundRect(Colors.ProgressLine, at, bar, corner)
    drawRoundRect(Colors.Progress, at, bar.copy(width = bar.width * watched), corner)
}

/** At the right, across from the logo. [up] is how far both are from the bottom */
private fun DrawScope.beside(text: TextLayoutResult, width: Float, up: Float) =
    Offset(width - 12.dp.toPx() - text.size.width, CardHeight.toPx() - up - text.size.height)

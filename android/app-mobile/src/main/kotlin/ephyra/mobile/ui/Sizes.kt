package ephyra.mobile.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The sizes of the design that a phone and a tablet do not share. [edge] is the space beside a page, and [section] the one between
 * its sections. A [wideCard] is on Home, and a [largeCard] on Details. A [gridCard] is at least this wide.
 */
class Sizes(
    val edge: Dp,
    val bar: Dp,
    val section: Dp,
    val underTitle: Dp,
    val betweenCards: Dp,
    val underPicture: Dp,
    val poster: Dp,
    val wideCard: Dp,
    val largeCard: Dp,
    val chapterCard: Dp,
    val person: Dp,
    val gridCard: Dp,
    val betweenLines: Dp,
    val chip: Dp,
    val sectionTitle: TextStyle,
    val posterTitle: TextStyle,
    val cardTitle: TextStyle,
    val cardDetail: TextStyle,
) {
    /** How many cards of a grid fit next to each other */
    fun columns(space: Dp) = ((space + betweenCards) / (gridCard + betweenCards)).toInt().coerceAtLeast(1)

    /** How wide each of them is then */
    fun gridCard(space: Dp, columns: Int) = (space - betweenCards * (columns - 1)) / columns
}

private val Phone = Sizes(
    edge = 16.dp,
    bar = 114.dp,
    section = 32.dp,
    underTitle = 12.dp,
    betweenCards = 12.dp,
    underPicture = 8.dp,
    poster = 120.dp,
    wideCard = 240.dp,
    largeCard = 240.dp,
    chapterCard = 200.dp,
    person = 96.dp,
    gridCard = 100.dp,
    betweenLines = 20.dp,
    chip = 36.dp,
    TextStyles.SectionTitle,
    TextStyles.PosterTitle,
    TextStyles.CardTitle,
    TextStyles.CardDetail,
)

private val Tablet = Sizes(
    edge = 40.dp,
    bar = 76.dp,
    section = 40.dp,
    underTitle = 14.dp,
    betweenCards = 16.dp,
    underPicture = 10.dp,
    poster = 160.dp,
    wideCard = 276.dp,
    largeCard = 300.dp,
    chapterCard = 240.dp,
    person = 128.dp,
    gridCard = 160.dp,
    betweenLines = 28.dp,
    chip = 44.dp,
    TextStyles.LargeSectionTitle,
    TextStyles.LargeCardTitle,
    TextStyles.LargeCardTitle,
    TextStyles.LargeCardDetail,
)

@Composable
fun sizes() = if (isWide()) Tablet else Phone

/** Keeps what is in a page away from the screen's edges, Android's bars and a camera. [top] is what the page has above it */
@Composable
fun pageEdges(top: Dp = 0.dp) = edges(WindowInsetsSides.Horizontal + WindowInsetsSides.Vertical, top)

/** The same for the lower part of a page, whose upper part does not scroll */
@Composable
fun belowEdges() = edges(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

/** Those at the sides, for a row that scrolls below them */
@Composable
fun sideEdges() = edges(WindowInsetsSides.Horizontal, bottom = 0.dp)

@Composable
private fun edges(sides: WindowInsetsSides, top: Dp = 0.dp, bottom: Dp = 24.dp): PaddingValues {
    val edge = sizes().edge
    return WindowInsets.safeDrawing.only(sides).add(WindowInsets(edge, top, edge, bottom)).asPaddingValues()
}

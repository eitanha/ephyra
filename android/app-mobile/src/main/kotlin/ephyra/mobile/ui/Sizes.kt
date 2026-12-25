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
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.shared.look.HeadAndShoulders

/**
 * The sizes of the design that a phone and a tablet do not share. [edge] is the space beside a page, and [section] the one between
 * its sections. A [wideCard] is on Home. The posters of a grid are at least as wide as [gridCard].
 */
class Sizes(
    val edge: Dp,
    val bar: Dp,
    val section: Dp,
    val underTitle: Dp,
    val betweenCards: Dp,
    val underPicture: Dp,
    val poster: CardLook,
    val wideCard: CardLook,
    val episode: CardLook,
    val chapter: CardLook,
    val person: CardLook,
    val extra: CardLook,
    val gridCard: Dp,
    val betweenLines: Dp,
    val chip: Dp,
    val sectionTitle: TextStyle,
    val cardDetail: TextStyle,
) {
    /** How many cards of a grid fit next to each other */
    fun columns(space: Dp) = ((space + betweenCards) / (gridCard + betweenCards)).toInt().coerceAtLeast(1)

    /** How they look then */
    fun gridPoster(space: Dp, columns: Int) = poster.of((space - betweenCards * (columns - 1)) / columns)
}

private val Phone = Sizes(
    edge = 16.dp,
    bar = 114.dp,
    section = 32.dp,
    underTitle = 12.dp,
    betweenCards = 12.dp,
    underPicture = 8.dp,
    poster = posterLook(120.dp, TextStyles.PosterTitle),
    wideCard = wideLook(240.dp, TextStyles.CardTitle),
    episode = wideLook(240.dp, TextStyles.CardTitle),
    chapter = wideLook(200.dp, TextStyles.CardTitle),
    person = CardLook(DpSize(96.dp, 96.dp), TextStyles.PersonName, HeadAndShoulders),
    extra = wideLook(240.dp, TextStyles.CardTitle),
    gridCard = 100.dp,
    betweenLines = 20.dp,
    chip = 36.dp,
    TextStyles.SectionTitle,
    TextStyles.CardDetail,
)

private val Tablet = Sizes(
    edge = 40.dp,
    bar = 76.dp,
    section = 40.dp,
    underTitle = 14.dp,
    betweenCards = 16.dp,
    underPicture = 10.dp,
    poster = posterLook(160.dp, TextStyles.LargeCardTitle),
    wideCard = wideLook(276.dp, TextStyles.LargeCardTitle),
    episode = wideLook(300.dp, TextStyles.LargeCardTitle),
    chapter = wideLook(240.dp, TextStyles.LargeCardTitle),
    person = CardLook(DpSize(128.dp, 128.dp), TextStyles.PersonName, HeadAndShoulders),
    extra = wideLook(300.dp, TextStyles.LargeCardTitle),
    gridCard = 160.dp,
    betweenLines = 28.dp,
    chip = 44.dp,
    TextStyles.LargeSectionTitle,
    TextStyles.LargeCardDetail,
)

@Composable
fun sizes() = sizes(isWide())

fun sizes(isWide: Boolean) = if (isWide) Tablet else Phone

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

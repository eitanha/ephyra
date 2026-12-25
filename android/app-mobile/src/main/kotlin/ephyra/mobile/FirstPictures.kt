package ephyra.mobile

import android.content.Context
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.mobile.details.episodesHeader
import ephyra.mobile.details.topHeight
import ephyra.mobile.details.topPictures
import ephyra.mobile.home.featuredHeight
import ephyra.mobile.home.featuredPictures
import ephyra.mobile.home.homeTop
import ephyra.mobile.home.wide
import ephyra.mobile.ui.Sizes
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.heightOf
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.pageEdges
import ephyra.mobile.ui.sizes
import ephyra.mobile.ui.windowSize
import ephyra.shared.details.DetailsPage
import ephyra.shared.details.SectionKind
import ephyra.shared.details.SectionPictures
import ephyra.shared.details.sectionPictures
import ephyra.shared.home.Home
import ephyra.shared.home.HomeRow
import ephyra.shared.home.RowTitle
import ephyra.shared.look.FirstScreen
import ephyra.shared.look.HeadAndShoulders
import ephyra.shared.look.cardsOnScreen
import ephyra.shared.look.request
import kotlin.math.ceil

/**
 * The pictures that are on the screen when a page opens, to load them before it is built. They are asked for as the page does it, so
 * the page finds them in Coil's memory. [top] is free above Home, and [start] and [end] beside a page
 */
class FirstPictures(
    private val context: Context,
    private val density: Density,
    private val window: DpSize,
    private val sizes: Sizes,
    private val top: Dp,
    private val start: Dp,
    private val end: Dp,
) {
    private val space = window.width - start - end
    private val title = density.heightOf(sizes.sectionTitle) + sizes.underTitle

    fun home(page: Home): FirstScreen {
        val about = page.featured?.about ?: return FirstScreen()
        val rows = below(top + featuredHeight(window), page.rows.map(::row))
        return FirstScreen(context.featuredPictures(about, space, window, density) + rows.shown.flatMap(::cards))
    }

    private fun row(of: HomeRow) = when (of.title) {
        RowTitle.ContinueWatching -> PictureRow(of.items.map { it.wide }, wide(sizes.wideCard), title, texts(sizes.cardTitle))
        is RowTitle.OfKind -> PictureRow(of.items.map { it.poster }, poster(sizes.poster), title, texts(sizes.posterTitle))
    }

    /** Large text or a long one can move the rows further down, and then this has more of them than are on the screen */
    fun details(page: DetailsPage): FirstScreen {
        val sections = page.sectionPictures()
        val rows = below(topHeight(window), sections.mapNotNull(::row))
        val all = rows.isFull || sections.any { it.kind == SectionKind.About }
        return FirstScreen(context.topPictures(page.details.item, window, density) + rows.shown.flatMap(::cards), all)
    }

    /** Null when it has no cards */
    private fun row(of: SectionPictures) = when (of.kind) {
        SectionKind.Episodes ->
            PictureRow(of.pictures, wide(sizes.largeCard), density.episodesHeader(window.isWide, sizes), texts(sizes.cardTitle), of.opensAt)
        SectionKind.Similar -> PictureRow(of.pictures, poster(sizes.poster), title, texts(sizes.posterTitle))
        SectionKind.Chapters -> PictureRow(of.pictures, wide(sizes.chapterCard), title, texts(sizes.cardTitle))
        SectionKind.Extras -> PictureRow(of.pictures, wide(sizes.largeCard), title, texts(sizes.cardTitle))
        SectionKind.Cast ->
            PictureRow(of.pictures, DpSize(sizes.person, sizes.person), title, texts(TextStyles.PersonName), change = HeadAndShoulders)
        SectionKind.About -> null
    }

    /** As many lines as would fit without their texts and the header, so a few more than are on the screen */
    fun posters(items: List<Item>): FirstScreen {
        val columns = sizes.columns(space)
        val card = poster(sizes.gridCard(space, columns))
        val lines = ceil((window.height - sizes.bar) / (card.height + sizes.betweenLines)).toInt()

        return FirstScreen(items.take(lines * columns).mapNotNull { it.poster }.map { context.request(it, card, density) })
    }

    private fun below(height: Dp, rows: List<PictureRow>) = RowsOnScreen(rows, height + sizes.section, sizes.section, window.height)

    /** Of a card with one line for each. Where some have more, the next row starts a little further down than this says */
    private fun texts(title: TextStyle) = sizes.underPicture + density.heightOf(title, sizes.cardDetail) + 2.dp

    private fun cards(row: PictureRow) = row.pictures
        .slice(cardsOnScreen(row.pictures.size, row.card.width, sizes.betweenCards, start, window.width, row.opensAt))
        .filterNotNull()
        .map { context.request(it, row.card, density, change = row.change) }
}

private fun poster(width: Dp) = DpSize(width, width * 1.5f)
private fun wide(width: Dp) = DpSize(width, width * 9 / 16)

@Composable
fun rememberFirstPictures(): FirstPictures {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val window = windowSize()
    val sizes = sizes()
    val direction = LocalLayoutDirection.current
    val edges = pageEdges(homeTop())
    val top = edges.calculateTopPadding()
    val (start, end) = edges.calculateStartPadding(direction) to edges.calculateEndPadding(direction)

    return remember(context, density, window, sizes, top, start, end) { FirstPictures(context, density, window, sizes, top, start, end) }
}

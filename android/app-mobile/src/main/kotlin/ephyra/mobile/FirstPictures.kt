package ephyra.mobile

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.Sort
import ephyra.mobile.browse.browseHeader
import ephyra.mobile.browse.seeAllHeader
import ephyra.mobile.browse.seeAllTop
import ephyra.mobile.components.gridHeading
import ephyra.mobile.details.episodesHeader
import ephyra.mobile.details.look
import ephyra.mobile.details.topHeight
import ephyra.mobile.details.topPictures
import ephyra.mobile.home.featuredHeight
import ephyra.mobile.home.featuredPictures
import ephyra.mobile.home.homeTop
import ephyra.mobile.home.look
import ephyra.mobile.home.picture
import ephyra.mobile.ui.CardLook
import ephyra.mobile.ui.Sizes
import ephyra.mobile.ui.heightOf
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.pageEdges
import ephyra.mobile.ui.sizes
import ephyra.mobile.ui.windowSize
import ephyra.shared.details.DetailsPage
import ephyra.shared.details.DetailsSection
import ephyra.shared.details.sections
import ephyra.shared.home.Home
import ephyra.shared.home.HomeRow
import ephyra.shared.look.FirstScreen
import ephyra.shared.look.cardsOnScreen
import ephyra.shared.look.request
import ephyra.shared.texts.hasHeadings

/**
 * The pictures that are on the screen when a page opens, to load them before it is built. They are asked for as the page does it, so
 * the page finds them in Coil's memory. [edges] is what every page keeps free, and is only read when a page opens: it changes in
 * every frame while the keyboard comes in
 */
class FirstPictures(
    private val context: Context,
    private val density: Density,
    private val window: DpSize,
    private val sizes: Sizes,
    private val edges: PaddingValues,
    private val direction: LayoutDirection,
) {
    private val title = density.heightOf(sizes.sectionTitle) + sizes.underTitle
    private val start get() = edges.calculateStartPadding(direction)
    private val space get() = window.width - start - edges.calculateEndPadding(direction)

    fun home(page: Home): FirstScreen {
        val about = page.featured?.about ?: return FirstScreen()
        val rows = below(edges.calculateTopPadding() + sizes.homeTop + featuredHeight(window), page.rows.map(::row))
        return FirstScreen(context.featuredPictures(about, space, window, density) + rows.pictures())
    }

    private fun row(of: HomeRow): PictureRow {
        val look = sizes.look(of.title)
        return PictureRow(of.items.map(of.title::picture), look, title, texts(look))
    }

    /** Large text or a long one can move the rows further down, and then this has more of them than are on the screen */
    fun details(page: DetailsPage): FirstScreen {
        val known = page.sections().takeWhile { it.pictures != null }
        val rows = below(topHeight(window), known.mapNotNull(::row))
        val all = rows.isFull || DetailsSection.About in known
        return FirstScreen(context.topPictures(page.details.item, window, density) + rows.pictures(), all)
    }

    /** Null when it has no cards */
    private fun row(of: DetailsSection): PictureRow? {
        val look = sizes.look(of) ?: return null
        val header = if (of is DetailsSection.Seasons) density.episodesHeader(window.isWide, sizes) else title
        return PictureRow(of.pictures.orEmpty(), look, header, texts(look), of.opensAt)
    }

    fun browse(items: List<Item>, sort: Sort) =
        posters(items, sizes.bar + density.browseHeader(window.isWide, sizes), withHeadings = sort.hasHeadings)

    fun seeAll(items: List<Item>) =
        posters(items, sizes.seeAllTop(window.isWide) + density.seeAllHeader(window.isWide), withHeadings = false)

    /** Of a grid that starts below [top]. [With headings][withHeadings], every year starts a new line */
    private fun posters(items: List<Item>, top: Dp, withHeadings: Boolean): FirstScreen {
        val columns = sizes.columns(space)
        val look = sizes.gridPoster(space, columns)
        val heading = density.gridHeading() + sizes.betweenLines

        fun lines(group: List<Item>) = group.chunked(columns).mapIndexed { number, line ->
            PictureRow(line.map { it.poster }, look, if (withHeadings && number == 0) heading else 0.dp, texts(look))
        }

        val groups = if (withHeadings) items.groupBy { it.year }.values else listOf(items)
        return FirstScreen(below(edges.calculateTopPadding() + top, groups.flatMap(::lines), sizes.betweenLines).pictures())
    }

    private fun below(height: Dp, rows: List<PictureRow>, between: Dp = sizes.section) =
        RowsOnScreen(rows, height + between, between, window.height)

    /** Of a card with one line for each. Where some have more, the next row starts a little further down than this says */
    private fun texts(look: CardLook) = sizes.underPicture + density.heightOf(look.title, sizes.cardDetail) + 2.dp

    private fun RowsOnScreen.pictures() = shown.flatMap { row ->
        row.pictures
            .slice(cardsOnScreen(row.pictures.size, row.look.picture.width, sizes.betweenCards, start, window.width, row.opensAt))
            .filterNotNull()
            .map { context.request(it, row.look.picture, density, change = row.look.change) }
    }
}

@Composable
fun rememberFirstPictures(): FirstPictures {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val window = windowSize()
    val sizes = sizes()
    val edges = pageEdges()
    val direction = LocalLayoutDirection.current

    return remember(context, density, window, sizes, edges, direction) { FirstPictures(context, density, window, sizes, edges, direction) }
}

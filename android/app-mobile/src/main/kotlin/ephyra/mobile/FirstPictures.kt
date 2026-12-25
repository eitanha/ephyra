package ephyra.mobile

import android.content.Context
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
import coil3.transform.Transformation
import ephyra.core.Image
import ephyra.core.Item
import ephyra.mobile.details.topPictures
import ephyra.mobile.home.featuredPictures
import ephyra.mobile.home.wide
import ephyra.mobile.ui.Sizes
import ephyra.mobile.ui.sideEdges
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
 * the page finds them in Coil's memory. [start] and [end] are free beside a page
 */
class FirstPictures(
    private val context: Context,
    private val density: Density,
    private val window: DpSize,
    private val sizes: Sizes,
    private val start: Dp,
    private val end: Dp,
) {
    private val space = window.width - start - end

    fun home(page: Home): FirstScreen {
        val about = page.featured?.about ?: return FirstScreen()
        return FirstScreen(context.featuredPictures(about, space, window, density) + page.rows.take(1).flatMap(::cards))
    }

    private fun cards(row: HomeRow) = when (row.title) {
        RowTitle.ContinueWatching -> row(row.items.map { it.wide }, wide(sizes.wideCard))
        is RowTitle.OfKind -> row(row.items.map { it.poster }, poster(sizes.poster))
    }

    fun details(page: DetailsPage): FirstScreen {
        val top = context.topPictures(page.details.item, window, density)
        val first = page.sectionPictures().firstOrNull() ?: return FirstScreen(top, all = false)
        return FirstScreen(top + cards(first))
    }

    private fun cards(section: SectionPictures) = when (section.kind) {
        SectionKind.Episodes, SectionKind.Extras -> row(section.pictures, wide(sizes.largeCard), section.opensAt)
        SectionKind.Similar -> row(section.pictures, poster(sizes.poster))
        SectionKind.Chapters -> row(section.pictures, wide(sizes.chapterCard))
        SectionKind.Cast -> row(section.pictures, DpSize(sizes.person, sizes.person), change = HeadAndShoulders)
        SectionKind.About -> emptyList()
    }

    /** As many lines as would fit without their texts and the header, so a few more than are on the screen */
    fun posters(items: List<Item>): FirstScreen {
        val columns = sizes.columns(space)
        val card = poster(sizes.gridCard(space, columns))
        val lines = ceil((window.height - sizes.bar) / (card.height + sizes.betweenLines)).toInt()

        return FirstScreen(items.take(lines * columns).mapNotNull { it.poster }.map { context.request(it, card, density) })
    }

    private fun row(pictures: List<Image?>, card: DpSize, opensAt: Int = 0, change: Transformation? = null) = pictures
        .slice(cardsOnScreen(pictures.size, card.width, sizes.betweenCards, start, window.width, opensAt))
        .filterNotNull()
        .map { context.request(it, card, density, change = change) }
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
    val edges = sideEdges()
    val (start, end) = edges.calculateStartPadding(direction) to edges.calculateEndPadding(direction)

    return remember(context, density, window, sizes, start, end) { FirstPictures(context, density, window, sizes, start, end) }
}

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
import coil3.request.ImageRequest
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
import ephyra.shared.details.firstSection
import ephyra.shared.home.Home
import ephyra.shared.home.RowTitle
import ephyra.shared.look.HeadAndShoulders
import ephyra.shared.look.cardsOnScreen
import ephyra.shared.look.load
import ephyra.shared.look.request
import kotlin.math.ceil
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Loads the pictures that are on the screen when a page opens, before it is built. It asks for them as the page does, so the page
 * finds them in Coil's memory. Each [load] is done when all are there or could not be loaded. [start] and [end] are free beside a page.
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

    suspend fun load(page: Home) {
        val about = page.featured?.about ?: return
        val first = page.rows.firstOrNull()

        val cards = when (first?.title) {
            null -> emptyList()
            RowTitle.ContinueWatching -> row(first.items.map { it.wide }, wide(sizes.wideCard))
            is RowTitle.OfKind -> row(first.items.map { it.poster }, poster(sizes.poster))
        }
        loadAll(context.featuredPictures(about, space, window, density) + cards)
    }

    /** Goes on until a page comes whose first section is known */
    suspend fun load(page: DetailsPage) = coroutineScope {
        launch { loadAll(context.topPictures(page.details.item, window, density)) }

        val first = page.firstSection() ?: awaitCancellation()
        val cards = when (first.kind) {
            SectionKind.Episodes, SectionKind.Extras -> row(first.pictures, wide(sizes.largeCard), first.opensAt)
            SectionKind.Similar -> row(first.pictures, poster(sizes.poster))
            SectionKind.Chapters -> row(first.pictures, wide(sizes.chapterCard))
            SectionKind.Cast -> row(first.pictures, DpSize(sizes.person, sizes.person), change = HeadAndShoulders)
            SectionKind.About -> emptyList()
        }
        loadAll(cards)
    }

    /** As many lines as would fit without their texts and the header, so a few more than are on the screen */
    suspend fun load(posters: List<Item>) {
        val columns = sizes.columns(space)
        val card = poster(sizes.gridCard(space, columns))
        val lines = ceil((window.height - sizes.bar) / (card.height + sizes.betweenLines)).toInt()

        loadAll(posters.take(lines * columns).mapNotNull { it.poster }.map { context.request(it, card, density) })
    }

    private fun row(pictures: List<Image?>, card: DpSize, opensAt: Int = 0, change: Transformation? = null) = pictures
        .slice(cardsOnScreen(pictures.size, card.width, sizes.betweenCards, start, window.width, opensAt))
        .filterNotNull()
        .map { context.request(it, card, density, change = change) }

    private suspend fun loadAll(pictures: List<ImageRequest>) = coroutineScope { for (picture in pictures) launch { picture.load() } }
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

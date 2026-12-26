package ephyra.tv

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.Sort
import ephyra.shared.features.browse.hasHeadings
import ephyra.shared.features.details.DetailsPage
import ephyra.shared.features.home.Home
import ephyra.shared.images.InitialImages
import ephyra.shared.images.visibleCards
import ephyra.tv.browse.GridPlan
import ephyra.tv.browse.GridSizes
import ephyra.tv.browse.gridLines
import ephyra.tv.components.CardLook
import ephyra.tv.components.backdrop
import ephyra.tv.components.cardPicture
import ephyra.tv.details.shades
import ephyra.tv.details.topLogo
import ephyra.tv.home.CardGap
import ephyra.tv.home.CardWidth
import ephyra.tv.home.featuredPictures
import ephyra.tv.home.homeCardPicture

/** What is free at both ends of a row */
private val Edge = 48.dp

/**
 * The pictures that are on the screen when a page opens, to load them before it is built. They are asked for as the page does it, so
 * the page finds them in Coil's memory
 */
class FirstPictures(private val context: Context, private val density: Density, private val screen: IntSize) {
    private val width = with(density) { screen.width.toDp() }

    /** The logos of the cards are not on the screen yet */
    fun home(page: Home): InitialImages {
        val about = page.featured?.title ?: return InitialImages()
        val row = page.rows.firstOrNull()?.items.orEmpty()

        val shown = row.slice(visibleCards(row.size, CardWidth, CardGap, Edge, width))
        return InitialImages(context.featuredPictures(about, density) + shown.mapNotNull { context.homeCardPicture(it, density) })
    }

    /** Only the top. The first section looks in below it, but the user can already play without it */
    fun details(page: DetailsPage): InitialImages {
        val item = page.details.item
        return InitialImages(listOfNotNull(item.backdrop?.let { context.backdrop(it, screen, item.shades()) }, context.topLogo(item, density)))
    }

    fun posters(items: List<Item>, sort: Sort): InitialImages {
        val lines = gridLines(items) { item -> "${item.year}".takeIf { sort.hasHeadings } }
        val shown = GridPlan(lines, GridSizes(density, screen.height)).atStart.flatMap { it.items }
        return InitialImages(shown.mapNotNull { it.poster }.map { context.cardPicture(it, CardLook.Poster, density) })
    }
}

@Composable
fun rememberFirstPictures(): FirstPictures {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val screen = LocalWindowInfo.current.containerSize

    return remember(context, density, screen) { FirstPictures(context, density, screen) }
}

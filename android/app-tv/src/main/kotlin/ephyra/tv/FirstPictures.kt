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
import ephyra.shared.details.DetailsPage
import ephyra.shared.details.sections
import ephyra.shared.home.Home
import ephyra.shared.look.FirstScreen
import ephyra.shared.look.cardsOnScreen
import ephyra.shared.texts.hasHeadings
import ephyra.tv.browse.GridPlan
import ephyra.tv.browse.GridSizes
import ephyra.tv.browse.gridLines
import ephyra.tv.components.CardLook
import ephyra.tv.components.backdrop
import ephyra.tv.components.cardPicture
import ephyra.tv.details.DetailsLooks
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
    fun home(page: Home): FirstScreen {
        val about = page.featured?.about ?: return FirstScreen()
        val row = page.rows.firstOrNull()?.items.orEmpty()

        val shown = row.slice(cardsOnScreen(row.size, CardWidth, CardGap, Edge, width))
        return FirstScreen(context.featuredPictures(about, density) + shown.mapNotNull { context.homeCardPicture(it, density) })
    }

    /** Only the first section looks in below the top */
    fun details(page: DetailsPage): FirstScreen {
        val item = page.details.item
        val top = listOfNotNull(item.backdrop?.let { context.backdrop(it, screen, item.shades()) }, context.topLogo(item, density))

        val first = page.sections().firstOrNull()
        val pictures = first?.pictures ?: return FirstScreen(top, all = false)
        val look = DetailsLooks.of(first) ?: return FirstScreen(top)
        val shown = cardsOnScreen(pictures.size, look.width, look.gap, Edge, width, first.opensAt)
        return FirstScreen(top + pictures.slice(shown).filterNotNull().map { context.cardPicture(it, look, density) })
    }

    fun posters(items: List<Item>, sort: Sort): FirstScreen {
        val lines = gridLines(items) { item -> "${item.year}".takeIf { sort.hasHeadings } }
        val shown = GridPlan(lines, GridSizes(density, screen.height)).atStart.flatMap { it.items }
        return FirstScreen(shown.mapNotNull { it.poster }.map { context.cardPicture(it, CardLook.Poster, density) })
    }
}

@Composable
fun rememberFirstPictures(): FirstPictures {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val screen = LocalWindowInfo.current.containerSize

    return remember(context, density, screen) { FirstPictures(context, density, screen) }
}

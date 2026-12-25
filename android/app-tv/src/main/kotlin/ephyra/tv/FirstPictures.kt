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
import ephyra.shared.details.DetailsPage
import ephyra.shared.details.SectionKind
import ephyra.shared.details.sectionPictures
import ephyra.shared.home.Home
import ephyra.shared.look.FirstScreen
import ephyra.shared.look.cardsOnScreen
import ephyra.tv.browse.COLUMNS
import ephyra.tv.components.CardLook
import ephyra.tv.components.CardStudio
import ephyra.tv.components.backdrop
import ephyra.tv.components.rememberCardStudio
import ephyra.tv.details.DetailsLooks
import ephyra.tv.details.shades
import ephyra.tv.details.topLogo
import ephyra.tv.home.CardGap
import ephyra.tv.home.CardWidth
import ephyra.tv.home.Studio
import ephyra.tv.home.featuredPictures
import ephyra.tv.home.rememberStudio

/** What is free at both ends of a row */
private val Edge = 48.dp

/** The lines of posters that are on the screen when a list opens */
private const val LINES = 2

/**
 * The pictures that are on the screen when a page opens, to load them before it is built. They are asked for as the page does it, so
 * the page finds them in Coil's memory
 */
class FirstPictures(
    private val context: Context,
    private val density: Density,
    private val screen: IntSize,
    private val home: Studio,
    private val cards: CardStudio,
) {
    private val width = with(density) { screen.width.toDp() }

    /** The logos of the cards are not on the screen yet */
    fun home(page: Home): FirstScreen {
        val about = page.featured?.about ?: return FirstScreen()
        val row = page.rows.firstOrNull()?.items.orEmpty()

        val shown = row.slice(cardsOnScreen(row.size, CardWidth, CardGap, Edge, width))
        return FirstScreen(context.featuredPictures(about, density) + shown.mapNotNull(home::picture))
    }

    /** Only the first section looks in below the top */
    fun details(page: DetailsPage): FirstScreen {
        val item = page.details.item
        val top = listOfNotNull(item.backdrop?.let { context.backdrop(it, screen, item.shades()) }, context.topLogo(item, density))

        val first = page.sectionPictures().firstOrNull() ?: return FirstScreen(top, all = false)
        val look = first.kind.look ?: return FirstScreen(top)
        val shown = cardsOnScreen(first.pictures.size, look.width, look.gap, Edge, width, first.opensAt)
        return FirstScreen(top + first.pictures.slice(shown).filterNotNull().map { cards.picture(it, look) })
    }

    /** By year there can be fewer posters in a line, and then some of these are further down */
    fun posters(items: List<Item>) =
        FirstScreen(items.take(LINES * COLUMNS).mapNotNull { it.poster }.map { cards.picture(it, CardLook.Poster) })
}

/** Null when it has no cards */
private val SectionKind.look
    get() = when (this) {
        SectionKind.Episodes -> DetailsLooks.Episode
        SectionKind.Similar -> CardLook.Poster
        SectionKind.Chapters -> DetailsLooks.Chapter
        SectionKind.Cast -> DetailsLooks.Person
        SectionKind.Extras -> DetailsLooks.Extra
        SectionKind.About -> null
    }

@Composable
fun rememberFirstPictures(): FirstPictures {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val screen = LocalWindowInfo.current.containerSize
    val home = rememberStudio()
    val cards = rememberCardStudio()

    return remember(context, density, screen, home, cards) { FirstPictures(context, density, screen, home, cards) }
}

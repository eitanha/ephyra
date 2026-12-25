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
import ephyra.shared.details.firstSection
import ephyra.shared.home.Home
import ephyra.shared.look.cardsOnScreen
import ephyra.shared.look.load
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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** What is free at both ends of a row */
private val Edge = 48.dp

/** The lines of posters that are on the screen when a list opens */
private const val LINES = 2

/**
 * Loads the pictures that are on the screen when a page opens, before it is built. It asks for them as the page does, so the page
 * finds them in Coil's memory. Each [load] is done when all are there or could not be loaded.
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
    suspend fun load(page: Home) = coroutineScope {
        val about = page.featured?.about ?: return@coroutineScope
        val row = page.rows.firstOrNull()?.items.orEmpty()

        for (picture in context.featuredPictures(about, density)) launch { picture.load() }
        for (card in cardsOnScreen(row.size, CardWidth, CardGap, Edge, width)) launch { home.picture(row[card]) }
    }

    /** Goes on until a page comes whose first section is known */
    suspend fun load(page: DetailsPage) = coroutineScope {
        val item = page.details.item
        item.backdrop?.let { launch { context.backdrop(it, screen, item.shades()).load() } }
        context.topLogo(item, density)?.let { launch { it.load() } }

        val first = page.firstSection() ?: awaitCancellation()
        val look = first.kind.look ?: return@coroutineScope
        val shown = cardsOnScreen(first.pictures.size, look.width, look.gap, Edge, width, first.opensAt)
        for (picture in first.pictures.slice(shown).filterNotNull()) launch { cards.load(picture, look) }
    }

    /** By year there can be fewer posters in a line, and then this loads some that are further down */
    suspend fun load(posters: List<Item>) = coroutineScope {
        for (poster in posters.take(LINES * COLUMNS).mapNotNull { it.poster }) launch { cards.load(poster, CardLook.Poster) }
    }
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

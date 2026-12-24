package ephyra.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.PlaybackTracks
import ephyra.shared.browse.BrowseViewModel
import ephyra.shared.browse.SeeAllViewModel
import ephyra.shared.core.Session
import ephyra.shared.details.DetailsViewModel
import ephyra.shared.home.HomeSource
import ephyra.shared.home.HomeViewModel
import ephyra.shared.home.RowTitle
import ephyra.shared.home.filter
import ephyra.shared.player.Choice
import ephyra.shared.player.PlayerViewModel
import ephyra.shared.player.SeekPreviews
import ephyra.shared.player.VideoPlayer
import ephyra.shared.session.SessionViewModel
import ephyra.tv.browse.BrowseScreen
import ephyra.tv.browse.SeeAllScreen
import ephyra.tv.components.Bar
import ephyra.tv.components.Tab
import ephyra.tv.components.tab
import ephyra.tv.details.DetailsScreen
import ephyra.tv.home.HomeScreen
import ephyra.tv.player.PlayerScreen
import ephyra.tv.player.PreviewSize
import ephyra.tv.ui.Pages
import kotlinx.serialization.Serializable

/** Where a signed-in user can be. Ids, and not items, because the list of open screens is saved */
@Serializable
sealed interface Destination : NavKey {
    @Serializable data object Home : Destination

    /** Each [visit] has its own number, so a page opened again does not remember where the user was in it before */
    @Serializable data class Details(val item: String, val visit: Int) : Destination

    @Serializable data class Player(
        val item: String,
        val version: String? = null,
        val tracks: Tracks? = null,
        val startMs: Long? = null,
    ) : Destination

    /** All movies, or all shows */
    @Serializable data class Browse(val kind: Kind) : Destination

    /** All of a row of Home: the newest of one kind, or of one [genre] of it */
    @Serializable data class SeeAll(val kind: Kind, val genre: String? = null) : Destination
}

/** What the user chose to hear and to read, by the server's numbers */
@Serializable
data class Tracks(val audio: Int?, val subtitles: Int?)

/** Creates every screen of a signed-in user with what it needs, and moves between them */
@Composable
fun Screens(
    user: SessionViewModel,
    videoPlayer: () -> VideoPlayer,
    seekPreviews: (Session, width: Int) -> SeekPreviews,
    switchUser: () -> Unit,
    signIn: () -> Unit,
) {
    val open = rememberNavBackStack(Destination.Home)
    val library = user.session.library
    val previewWidth = with(LocalDensity.current) { PreviewSize.width.roundToPx() }

    fun back() = open.removeAt(open.lastIndex)
    fun play(choice: Choice) = open.add(choice.destination())

    /** A Details page that opens another one starts again, so Back shows it from its top */
    fun details(item: ItemId) {
        (open.last() as? Destination.Details)?.let { open[open.lastIndex] = open.visit(it.item) }
        open.add(open.visit(item))
    }

    /** A series and its episodes take each other's place, so Back leaves them all at once */
    fun inSeries(item: ItemId) {
        open[open.lastIndex] = open.visit(item)
    }

    /** The pages of the bar all lie on Home, so Back always ends there */
    fun goTo(tab: Tab) {
        while (open.size > 1) back()
        when (tab) {
            Tab.Home -> Unit
            Tab.Movies -> open.add(Destination.Browse(Kind.MOVIE))
            Tab.Shows -> open.add(Destination.Browse(Kind.SERIES))
        }
    }

    @Composable
    fun UserBar(current: Tab?, down: FocusRequester, modifier: Modifier) {
        val viewer by user.viewer.collectAsStateWithLifecycle()
        Bar(viewer, current, ::goTo, switchUser, down, modifier)
    }

    Pages(open) {
        entry<Destination.Home> {
            HomeScreen(
                viewModel { HomeViewModel(HomeSource(library)) },
                bar = { down, modifier -> UserBar(Tab.Home, down, modifier) },
                play = { play(Choice(it.id)) },
                open = { details(it.id) },
                seeAll = { row -> if (row is RowTitle.OfKind) open.add(row.destination()) },
                signIn,
            )
        }
        entry<Destination.Details> { page ->
            DetailsScreen(
                viewModel { DetailsViewModel(library, page.item) },
                bar = { tab, down, modifier -> UserBar(tab, down, modifier) },
                play = ::play,
                open = ::details,
                openInSeries = ::inSeries,
                signIn,
            )
        }
        entry<Destination.Player> { page ->
            PlayerScreen(
                viewModel { PlayerViewModel(user.session, page.choice(), videoPlayer(), seekPreviews(user.session, previewWidth)) },
                playNext = { open[open.lastIndex] = Destination.Player(it) },
                leave = ::back,
                signIn,
            )
        }
        entry<Destination.Browse> { page ->
            BrowseScreen(
                viewModel { BrowseViewModel(library, page.kind, createSavedStateHandle()) },
                page.kind,
                bar = { down, modifier -> UserBar(page.kind.tab(), down, modifier) },
                open = ::details,
                signIn,
            )
        }
        entry<Destination.SeeAll> { page ->
            SeeAllScreen(
                viewModel { SeeAllViewModel(library, page.row().filter()) },
                page.row(),
                bar = { down, modifier -> UserBar(page.kind.tab(), down, modifier) },
                open = ::details,
                signIn,
            )
        }
    }
}

private fun List<NavKey>.visit(item: ItemId) =
    Destination.Details(item, visit = 1 + (filterIsInstance<Destination.Details>().maxOfOrNull { it.visit } ?: 0))

private fun RowTitle.OfKind.destination() = Destination.SeeAll(kind, (this as? RowTitle.Genre)?.name)

private fun Destination.SeeAll.row() = if (genre == null) RowTitle.Added(kind) else RowTitle.Genre(genre, kind)

private fun Choice.destination() = Destination.Player(
    item,
    version,
    tracks?.let { Tracks(it.audio?.toInt(), it.subtitles?.toInt()) },
    startMs?.toLong(),
)

private fun Destination.Player.choice() = Choice(
    item,
    version,
    tracks?.let { PlaybackTracks(it.audio?.toUInt(), it.subtitles?.toUInt()) },
    startMs?.toULong(),
)

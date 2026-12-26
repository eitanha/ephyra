package ephyra.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import ephyra.shared.browse.BrowseViewModel
import ephyra.shared.browse.SeeAllViewModel
import ephyra.shared.core.Session
import ephyra.shared.details.DetailsViewModel
import ephyra.shared.features.PlaybackRequest
import ephyra.shared.features.player.PlayerViewModel
import ephyra.shared.features.player.SeekPreviewLoader
import ephyra.shared.home.HomeSource
import ephyra.shared.home.HomeViewModel
import ephyra.shared.home.RowTitle
import ephyra.shared.home.filter
import ephyra.shared.navigation.Pages
import ephyra.shared.navigation.rememberOpenScreens
import ephyra.shared.playback.VideoPlayer
import ephyra.shared.session.Destination
import ephyra.shared.session.SessionViewModel
import ephyra.shared.session.Tab
import ephyra.shared.session.choice
import ephyra.shared.session.destination
import ephyra.shared.session.details
import ephyra.shared.session.goTo
import ephyra.shared.session.inSeries
import ephyra.shared.session.play
import ephyra.shared.session.row
import ephyra.shared.session.tab
import ephyra.tv.browse.BrowseScreen
import ephyra.tv.browse.SeeAllScreen
import ephyra.tv.components.Bar
import ephyra.tv.details.DetailsScreen
import ephyra.tv.home.HomeScreen
import ephyra.tv.player.PlayerScreen
import ephyra.tv.player.PreviewSize
import ephyra.tv.ui.NoMovement

/** Creates every screen of a signed-in user with what it needs, and moves between them */
@Composable
fun Screens(
    user: SessionViewModel,
    videoPlayer: () -> VideoPlayer,
    seekPreviews: (Session, width: Int) -> SeekPreviewLoader,
    switchUser: () -> Unit,
    signIn: () -> Unit,
) {
    val open = rememberOpenScreens(Destination.Home)
    val library = user.session.library
    val retry = user.session.retry
    val pictures = rememberFirstPictures()
    val previewWidth = with(LocalDensity.current) { PreviewSize.width.roundToPx() }

    @Composable
    fun UserBar(page: Destination, current: Tab, down: FocusRequester, modifier: Modifier) {
        val viewer by user.viewer.collectAsStateWithLifecycle()
        Bar(viewer, current, { open.goTo(page, it) }, switchUser, down, modifier)
    }

    Pages(open, NoMovement) {
        entry<Destination.Home> { page ->
            HomeScreen(
                viewModel { HomeViewModel(HomeSource(library), retry, pictures::home) },
                bar = { down, modifier -> UserBar(page, Tab.Home, down, modifier) },
                play = { open.play(page, PlaybackRequest(it.id)) },
                open = { open.details(page, it.id) },
                seeAll = { row -> if (row is RowTitle.OfKind) open.open(page, row.destination()) },
                signIn,
            )
        }
        entry<Destination.Details> { page ->
            DetailsScreen(
                viewModel { DetailsViewModel(library, page.item, retry, pictures::details) },
                play = { open.play(page, it) },
                open = { open.details(page, it) },
                openInSeries = { open.inSeries(page, it) },
                signIn,
            )
        }
        entry<Destination.Player> { page ->
            PlayerScreen(
                viewModel {
                    val previews = seekPreviews(user.session, previewWidth)
                    PlayerViewModel(user.session, page.choice(), videoPlayer(), previews, createSavedStateHandle())
                },
                playNext = { open.replace(page, by = Destination.Player(it)) },
                leave = { open.close(page) },
                signIn,
            )
        }
        entry<Destination.Browse> { page ->
            BrowseScreen(
                viewModel { BrowseViewModel(library, page.kind, createSavedStateHandle(), retry, pictures::posters) },
                page.kind,
                bar = { down, modifier -> UserBar(page, page.kind.tab(), down, modifier) },
                open = { open.details(page, it) },
                signIn,
            )
        }
        entry<Destination.SeeAll> { page ->
            SeeAllScreen(
                viewModel { SeeAllViewModel(library, page.row().filter(), retry, pictures::posters) },
                page.row(),
                bar = { down, modifier -> UserBar(page, page.kind.tab(), down, modifier) },
                open = { open.details(page, it) },
                signIn,
            )
        }
    }
}

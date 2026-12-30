package ephyra.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import ephyra.shared.core.Session
import ephyra.shared.features.Destination
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.PlaybackRequest
import ephyra.shared.features.SessionViewModel
import ephyra.shared.features.Tab
import ephyra.shared.features.browse.BrowseViewModel
import ephyra.shared.features.browse.SeeAllViewModel
import ephyra.shared.features.details.DetailsViewModel
import ephyra.shared.features.filter
import ephyra.shared.features.home.HomeLoader
import ephyra.shared.features.home.HomeViewModel
import ephyra.shared.features.openDetails
import ephyra.shared.features.openPlayer
import ephyra.shared.features.openTab
import ephyra.shared.features.player.PlayerViewModel
import ephyra.shared.features.player.SeekPreviewLoader
import ephyra.shared.features.replaceInSeries
import ephyra.shared.features.tab
import ephyra.shared.features.toDestination
import ephyra.shared.features.toPlaybackRequest
import ephyra.shared.features.toRowType
import ephyra.shared.navigation.NavigationHost
import ephyra.shared.navigation.rememberNavigator
import ephyra.shared.playback.VideoPlayer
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
    val navigator = rememberNavigator(Destination.Home)
    val session = user.session
    val library = session.library
    val retry = user.retry
    val pictures = rememberFirstPictures()
    val previewWidth = with(LocalDensity.current) { PreviewSize.width.roundToPx() }

    @Composable
    fun UserBar(page: Destination, current: Tab, down: FocusRequester, modifier: Modifier) {
        val viewer by user.currentUser.collectAsStateWithLifecycle()
        Bar(viewer, current, { navigator.openTab(page, it) }, switchUser, down, modifier)
    }

    NavigationHost(navigator, NoMovement) {
        entry<Destination.Home> { page ->
            HomeScreen(
                viewModel { HomeViewModel(HomeLoader(library), retry, pictures::home) },
                bar = { down, modifier -> UserBar(page, Tab.Home, down, modifier) },
                play = { navigator.openPlayer(page, PlaybackRequest(it.id)) },
                open = { navigator.openDetails(page, it.id) },
                seeAll = { row -> if (row is HomeRowType.ByKind) navigator.navigate(page, row.toDestination()) },
                signIn,
            )
        }
        entry<Destination.Details> { page ->
            DetailsScreen(
                viewModel { DetailsViewModel(library, session.marks, session.savedTracks, page.itemId, retry, pictures::details) },
                play = { navigator.openPlayer(page, it) },
                open = { navigator.openDetails(page, it) },
                openInSeries = { navigator.replaceInSeries(page, it) },
                signIn,
            )
        }
        entry<Destination.Player> { page ->
            PlayerScreen(
                viewModel {
                    val previews = seekPreviews(session, previewWidth)
                    PlayerViewModel(session, page.toPlaybackRequest(), videoPlayer(), previews, createSavedStateHandle())
                },
                playNext = { navigator.replace(page, Destination.Player(it)) },
                leave = { navigator.goBack(page) },
                signIn,
            )
        }
        entry<Destination.Browse> { page ->
            BrowseScreen(
                viewModel { BrowseViewModel(library, page.kind, createSavedStateHandle(), retry, pictures::posters) },
                page.kind,
                bar = { down, modifier -> UserBar(page, page.kind.tab(), down, modifier) },
                open = { navigator.openDetails(page, it) },
                signIn,
            )
        }
        entry<Destination.SeeAll> { page ->
            SeeAllScreen(
                viewModel { SeeAllViewModel(library, page.toRowType().filter(), retry, pictures::posters) },
                page.toRowType(),
                bar = { down, modifier -> UserBar(page, page.kind.tab(), down, modifier) },
                open = { navigator.openDetails(page, it) },
                signIn,
            )
        }
    }
}

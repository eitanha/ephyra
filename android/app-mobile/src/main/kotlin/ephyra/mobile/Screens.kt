package ephyra.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import ephyra.mobile.browse.BrowseScreen
import ephyra.mobile.browse.SeeAllScreen
import ephyra.mobile.components.Bar
import ephyra.mobile.details.DetailsScreen
import ephyra.mobile.home.HomeScreen
import ephyra.mobile.player.PlayerScreen
import ephyra.mobile.player.playerSizes
import ephyra.mobile.search.SearchScreen
import ephyra.mobile.settings.SettingsScreen
import ephyra.mobile.ui.Fading
import ephyra.mobile.ui.WholeScreen
import ephyra.shared.Wiring
import ephyra.shared.features.Destination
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
import ephyra.shared.features.replaceInSeries
import ephyra.shared.features.search.SearchViewModel
import ephyra.shared.features.settings.SettingsViewModel
import ephyra.shared.features.signin.ManageUserViewModel
import ephyra.shared.features.tab
import ephyra.shared.features.toDestination
import ephyra.shared.features.toPlaybackRequest
import ephyra.shared.features.toRowType
import ephyra.shared.navigation.Pages
import ephyra.shared.navigation.rememberOpenScreens
import ephyra.shared.settings.Settings as AppSettings

/** The ways out of a user's screens */
class Leave(val switchUser: () -> Unit, val signIn: () -> Unit)

/** Creates every screen of a signed-in user with what it needs, and moves between them */
@Composable
fun Screens(user: SessionViewModel, wiring: Wiring, leave: Leave) {
    val open = rememberOpenScreens(Destination.Home)
    val library = user.session.library
    val retry = user.retry
    val pictures by rememberUpdatedState(rememberFirstPictures()) // A view model stays when the screen turns

    @Composable
    fun UserBar(page: Destination, current: Tab?) {
        val viewer by user.currentUser.collectAsStateWithLifecycle()
        Bar(viewer, current, searching = page == Search, { open.openTab(page, it) }, { open.open(page, Search) }, { open.open(page, Settings) })
    }

    val previewWidth = with(LocalDensity.current) { playerSizes().preview.width.roundToPx() }

    if (open.last is Destination.Player) WholeScreen()
    Pages(open, Fading) {
        entry<Destination.Home> { page ->
            HomeScreen(
                viewModel { HomeViewModel(HomeLoader(library), retry) { pictures.home(it) } },
                bar = { UserBar(page, Tab.Home) },
                play = { open.openPlayer(page, PlaybackRequest(it.id)) },
                open = { open.openDetails(page, it.id) },
                seeAll = { open.open(page, it.toDestination()) },
                leave.signIn,
            )
        }
        entry<Destination.Details> { page ->
            DetailsScreen(
                viewModel { DetailsViewModel(library, page.itemId, retry) { pictures.details(it) } },
                play = { open.openPlayer(page, it) },
                open = { open.openDetails(page, it) },
                openInSeries = { open.replaceInSeries(page, it) },
                back = { open.close(page) },
                leave.signIn,
            )
        }
        entry<Destination.Player> { page ->
            val settings by wiring.settings.settings.collectAsStateWithLifecycle(AppSettings())

            PlayerScreen(
                viewModel {
                    val previews = wiring.seekPreviewLoader(user.session, previewWidth)
                    PlayerViewModel(user.session, page.toPlaybackRequest(), wiring.createVideoPlayer(), previews, createSavedStateHandle())
                },
                settings,
                leaves = open.last != page,
                play = { open.replace(page, by = Destination.Player(it)) },
                leave = { open.close(page) },
                leave.signIn,
            )
        }
        entry<Destination.Browse> { page ->
            BrowseScreen(
                viewModel { BrowseViewModel(library, page.kind, createSavedStateHandle(), retry) { items, sort -> pictures.browse(items, sort) } },
                page.kind,
                bar = { UserBar(page, page.kind.tab()) },
                open = { open.openDetails(page, it) },
                leave.signIn,
            )
        }
        entry<Destination.SeeAll> { page ->
            SeeAllScreen(
                viewModel { SeeAllViewModel(library, page.toRowType().filter(), retry) { items, _ -> pictures.seeAll(items) } },
                page.toRowType(),
                bar = { UserBar(page, Tab.Home) },
                open = { open.openDetails(page, it) },
                back = { open.close(page) },
                leave.signIn,
            )
        }
        entry<Search> { page ->
            val viewer by user.currentUser.collectAsStateWithLifecycle()

            SearchScreen(
                viewModel { SearchViewModel(library, retry) },
                viewer.value?.account?.server?.name,
                bar = { UserBar(page, current = null) },
                open = { open.openDetails(page, it) },
                back = { open.close(page) },
                leave.signIn,
            )
        }
        entry<Settings> { page ->
            SettingsScreen(
                viewModel { SettingsViewModel(wiring.settings) },
                viewModel { ManageUserViewModel(wiring.accounts, user.accountId) },
                bar = { UserBar(page, current = null) },
                leave.switchUser,
                back = { open.close(page) },
            )
        }
    }
}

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
import ephyra.shared.AppContainer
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
import ephyra.shared.navigation.NavigationHost
import ephyra.shared.navigation.rememberNavigator
import ephyra.shared.storage.Settings as AppSettings

/** The ways out of a user's screens */
class Leave(val switchUser: () -> Unit, val signIn: () -> Unit)

/** Creates every screen of a signed-in user with what it needs, and moves between them */
@Composable
fun Screens(user: SessionViewModel, appContainer: AppContainer, leave: Leave) {
    val navigator = rememberNavigator(Destination.Home)
    val session = user.session
    val library = session.library
    val retry = user.retry
    val pictures by rememberUpdatedState(rememberFirstPictures()) // A view model stays when the screen turns

    @Composable
    fun UserBar(page: Destination, current: Tab?) {
        val viewer by user.currentUser.collectAsStateWithLifecycle()
        Bar(viewer, current, searching = page == Search, { navigator.openTab(page, it) }, { navigator.navigate(page, Search) }, { navigator.navigate(page, Settings) })
    }

    val previewWidth = with(LocalDensity.current) { playerSizes().preview.width.roundToPx() }

    if (navigator.current is Destination.Player) WholeScreen()
    NavigationHost(navigator, Fading) {
        entry<Destination.Home> { page ->
            HomeScreen(
                viewModel { HomeViewModel(HomeLoader(library), retry) { pictures.home(it) } },
                bar = { UserBar(page, Tab.Home) },
                play = { navigator.openPlayer(page, PlaybackRequest(it.id)) },
                open = { navigator.openDetails(page, it.id) },
                seeAll = { navigator.navigate(page, it.toDestination()) },
                leave.signIn,
            )
        }
        entry<Destination.Details> { page ->
            DetailsScreen(
                viewModel { DetailsViewModel(library, session.marks, session.trackMemory, page.itemId, retry) { pictures.details(it) } },
                play = { navigator.openPlayer(page, it) },
                open = { navigator.openDetails(page, it) },
                openInSeries = { navigator.replaceInSeries(page, it) },
                back = { navigator.goBack(page) },
                leave.signIn,
            )
        }
        entry<Destination.Player> { page ->
            val settings by appContainer.settingsStore.settings.collectAsStateWithLifecycle(AppSettings())

            PlayerScreen(
                viewModel {
                    val previews = appContainer.seekPreviewLoader(session, previewWidth)
                    PlayerViewModel(session, page.toPlaybackRequest(), appContainer.createVideoPlayer(), previews, createSavedStateHandle())
                },
                settings,
                leaves = navigator.current != page,
                play = { navigator.replace(page, Destination.Player(it)) },
                leave = { navigator.goBack(page) },
                leave.signIn,
            )
        }
        entry<Destination.Browse> { page ->
            BrowseScreen(
                viewModel { BrowseViewModel(library, page.kind, createSavedStateHandle(), retry) { items, sort -> pictures.browse(items, sort) } },
                page.kind,
                bar = { UserBar(page, page.kind.tab()) },
                open = { navigator.openDetails(page, it) },
                leave.signIn,
            )
        }
        entry<Destination.SeeAll> { page ->
            SeeAllScreen(
                viewModel { SeeAllViewModel(library, page.toRowType().filter(), retry) { items, _ -> pictures.seeAll(items) } },
                page.toRowType(),
                bar = { UserBar(page, Tab.Home) },
                open = { navigator.openDetails(page, it) },
                back = { navigator.goBack(page) },
                leave.signIn,
            )
        }
        entry<Search> { page ->
            val viewer by user.currentUser.collectAsStateWithLifecycle()

            SearchScreen(
                viewModel { SearchViewModel(library, retry) },
                viewer.value?.account?.server?.name,
                bar = { UserBar(page, current = null) },
                open = { navigator.openDetails(page, it) },
                back = { navigator.goBack(page) },
                leave.signIn,
            )
        }
        entry<Settings> { page ->
            SettingsScreen(
                viewModel { SettingsViewModel(appContainer.settingsStore) },
                viewModel { ManageUserViewModel(appContainer.accounts, user.accountId) },
                bar = { UserBar(page, current = null) },
                leave.switchUser,
                back = { navigator.goBack(page) },
            )
        }
    }
}

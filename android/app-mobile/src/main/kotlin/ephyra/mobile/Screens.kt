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
import ephyra.shared.browse.BrowseViewModel
import ephyra.shared.browse.SeeAllViewModel
import ephyra.shared.details.DetailsViewModel
import ephyra.shared.features.PlaybackRequest
import ephyra.shared.features.player.PlayerViewModel
import ephyra.shared.home.HomeSource
import ephyra.shared.home.HomeViewModel
import ephyra.shared.home.filter
import ephyra.shared.navigation.Pages
import ephyra.shared.navigation.rememberOpenScreens
import ephyra.shared.search.SearchViewModel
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
import ephyra.shared.settings.Settings as AppSettings
import ephyra.shared.settings.SettingsViewModel
import ephyra.shared.signin.ManageViewModel

/** The ways out of a user's screens */
class Leave(val switchUser: () -> Unit, val signIn: () -> Unit)

/** Creates every screen of a signed-in user with what it needs, and moves between them */
@Composable
fun Screens(user: SessionViewModel, wiring: Wiring, leave: Leave) {
    val open = rememberOpenScreens(Destination.Home)
    val library = user.session.library
    val retry = user.session.retry
    val pictures by rememberUpdatedState(rememberFirstPictures()) // A view model stays when the screen turns

    @Composable
    fun UserBar(page: Destination, current: Tab?) {
        val viewer by user.viewer.collectAsStateWithLifecycle()
        Bar(viewer, current, searching = page == Search, { open.goTo(page, it) }, { open.open(page, Search) }, { open.open(page, Settings) })
    }

    val previewWidth = with(LocalDensity.current) { playerSizes().preview.width.roundToPx() }

    if (open.last is Destination.Player) WholeScreen()
    Pages(open, Fading) {
        entry<Destination.Home> { page ->
            HomeScreen(
                viewModel { HomeViewModel(HomeSource(library), retry) { pictures.home(it) } },
                bar = { UserBar(page, Tab.Home) },
                play = { open.play(page, PlaybackRequest(it.id)) },
                open = { open.details(page, it.id) },
                seeAll = { open.open(page, it.destination()) },
                leave.signIn,
            )
        }
        entry<Destination.Details> { page ->
            DetailsScreen(
                viewModel { DetailsViewModel(library, page.item, retry) { pictures.details(it) } },
                play = { open.play(page, it) },
                open = { open.details(page, it) },
                openInSeries = { open.inSeries(page, it) },
                back = { open.close(page) },
                leave.signIn,
            )
        }
        entry<Destination.Player> { page ->
            val settings by wiring.settings.settings.collectAsStateWithLifecycle(AppSettings())

            PlayerScreen(
                viewModel {
                    val previews = wiring.seekPreviewLoader(user.session, previewWidth)
                    PlayerViewModel(user.session, page.choice(), wiring.createVideoPlayer(), previews, createSavedStateHandle())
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
                open = { open.details(page, it) },
                leave.signIn,
            )
        }
        entry<Destination.SeeAll> { page ->
            SeeAllScreen(
                viewModel { SeeAllViewModel(library, page.row().filter(), retry) { items, _ -> pictures.seeAll(items) } },
                page.row(),
                bar = { UserBar(page, Tab.Home) },
                open = { open.details(page, it) },
                back = { open.close(page) },
                leave.signIn,
            )
        }
        entry<Search> { page ->
            val viewer by user.viewer.collectAsStateWithLifecycle()

            SearchScreen(
                viewModel { SearchViewModel(library, retry) },
                viewer.value?.account?.server?.name,
                bar = { UserBar(page, current = null) },
                open = { open.details(page, it) },
                back = { open.close(page) },
                leave.signIn,
            )
        }
        entry<Settings> { page ->
            SettingsScreen(
                viewModel { SettingsViewModel(wiring.settings) },
                viewModel { ManageViewModel(wiring.accounts, user.account) },
                bar = { UserBar(page, current = null) },
                leave.switchUser,
                back = { open.close(page) },
            )
        }
    }
}

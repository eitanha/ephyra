package ephyra.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import ephyra.mobile.browse.BrowseScreen
import ephyra.mobile.browse.SeeAllScreen
import ephyra.mobile.components.Bar
import ephyra.mobile.details.DetailsScreen
import ephyra.mobile.home.HomeScreen
import ephyra.mobile.search.SearchScreen
import ephyra.mobile.ui.Fading
import ephyra.shared.browse.BrowseViewModel
import ephyra.shared.browse.SeeAllViewModel
import ephyra.shared.details.DetailsViewModel
import ephyra.shared.home.HomeSource
import ephyra.shared.home.HomeViewModel
import ephyra.shared.home.filter
import ephyra.shared.navigation.Pages
import ephyra.shared.navigation.rememberOpenScreens
import ephyra.shared.player.Choice
import ephyra.shared.search.SearchViewModel
import ephyra.shared.session.Destination
import ephyra.shared.session.SessionViewModel
import ephyra.shared.session.Tab
import ephyra.shared.session.destination
import ephyra.shared.session.details
import ephyra.shared.session.goTo
import ephyra.shared.session.inSeries
import ephyra.shared.session.play
import ephyra.shared.session.row
import ephyra.shared.session.tab

/** Creates every screen of a signed-in user with what it needs, and moves between them */
@Composable
fun Screens(user: SessionViewModel, switchUser: () -> Unit, signIn: () -> Unit) {
    val open = rememberOpenScreens(Destination.Home)
    val library = user.session.library
    val retry = user.session.retry

    @Composable
    fun UserBar(page: Destination, current: Tab?) {
        val viewer by user.viewer.collectAsStateWithLifecycle()
        Bar(viewer, current, { open.goTo(page, it) }, search = { open.open(page, Search) }, user = switchUser)
    }

    Pages(open, Fading) {
        entry<Destination.Home> { page ->
            HomeScreen(
                viewModel { HomeViewModel(HomeSource(library), retry) },
                bar = { UserBar(page, Tab.Home) },
                play = { open.play(page, Choice(it.id)) },
                open = { open.details(page, it.id) },
                seeAll = { open.open(page, it.destination()) },
                signIn,
            )
        }
        entry<Destination.Details> { page ->
            DetailsScreen(
                viewModel { DetailsViewModel(library, page.item, retry) },
                play = { open.play(page, it) },
                open = { open.details(page, it) },
                openInSeries = { open.inSeries(page, it) },
                back = { open.close(page) },
                signIn,
            )
        }
        entry<Destination.Browse> { page ->
            BrowseScreen(
                viewModel { BrowseViewModel(library, page.kind, createSavedStateHandle(), retry) },
                page.kind,
                bar = { UserBar(page, page.kind.tab()) },
                open = { open.details(page, it) },
                signIn,
            )
        }
        entry<Destination.SeeAll> { page ->
            SeeAllScreen(
                viewModel { SeeAllViewModel(library, page.row().filter(), retry) },
                page.row(),
                bar = { UserBar(page, Tab.Home) },
                open = { open.details(page, it) },
                back = { open.close(page) },
                signIn,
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
                signIn,
            )
        }
    }
}

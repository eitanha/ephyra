package ephyra.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ephyra.mobile.components.Bar
import ephyra.mobile.home.HomeScreen
import ephyra.mobile.ui.Fading
import ephyra.shared.home.HomeSource
import ephyra.shared.home.HomeViewModel
import ephyra.shared.navigation.Pages
import ephyra.shared.navigation.rememberOpenScreens
import ephyra.shared.player.Choice
import ephyra.shared.session.Destination
import ephyra.shared.session.SessionViewModel
import ephyra.shared.session.Tab
import ephyra.shared.session.destination
import ephyra.shared.session.details
import ephyra.shared.session.goTo
import ephyra.shared.session.play

/** Creates every screen of a signed-in user with what it needs, and moves between them */
@Composable
fun Screens(user: SessionViewModel, switchUser: () -> Unit, signIn: () -> Unit) {
    val open = rememberOpenScreens(Destination.Home)
    val library = user.session.library
    val retry = user.session.retry

    @Composable
    fun UserBar(page: Destination, current: Tab) {
        val viewer by user.viewer.collectAsStateWithLifecycle()
        Bar(viewer, current, { open.goTo(page, it) }, search = {}, user = switchUser)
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
    }
}

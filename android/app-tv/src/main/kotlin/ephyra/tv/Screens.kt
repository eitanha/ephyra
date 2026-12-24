package ephyra.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import ephyra.shared.home.HomeSource
import ephyra.shared.home.HomeViewModel
import ephyra.shared.session.SessionViewModel
import ephyra.tv.components.Bar
import ephyra.tv.components.Tab
import ephyra.tv.home.HomeScreen
import ephyra.tv.later.LaterScreen
import ephyra.tv.ui.Pages
import kotlinx.serialization.Serializable

/** Where a signed-in user can be */
@Serializable
sealed interface Destination : NavKey {
    @Serializable data object Home : Destination

    /** Until the page that belongs here exists */
    @Serializable data object Later : Destination
}

/** Creates every screen of a signed-in user with what it needs, and moves between them */
@Composable
fun Screens(user: SessionViewModel, switchUser: () -> Unit, signIn: () -> Unit) {
    val open = rememberNavBackStack(Destination.Home)
    val later = { open.add(Destination.Later); Unit }

    Pages(open) {
        entry<Destination.Home> {
            HomeScreen(
                viewModel { HomeViewModel(HomeSource(user.session.library)) },
                bar = { down, modifier ->
                    val viewer by user.viewer.collectAsStateWithLifecycle()
                    Bar(viewer, Tab.Home, goTo = { if (it != Tab.Home) later() }, switchUser, down, modifier)
                },
                play = { later() },
                open = { later() },
                signIn,
            )
        }
        entry<Destination.Later> { LaterScreen(back = { open.removeAt(open.lastIndex) }) }
    }
}

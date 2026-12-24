package ephyra.tv

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import ephyra.shared.core.Session
import ephyra.shared.home.HomeViewModel
import ephyra.tv.home.HomeScreen
import ephyra.tv.ui.Pages
import kotlinx.serialization.Serializable

/** Where a signed-in user can be */
@Serializable
sealed interface Destination : NavKey {
    @Serializable data object Home : Destination
}

/** Creates every screen of a signed-in user with what it needs, and moves between them */
@Composable
fun Screens(session: Session, switchUser: () -> Unit, signIn: () -> Unit) {
    val open = rememberNavBackStack(Destination.Home)

    Pages(open) {
        entry<Destination.Home> { HomeScreen(viewModel { HomeViewModel(session) }, switchUser, signIn) }
    }
}

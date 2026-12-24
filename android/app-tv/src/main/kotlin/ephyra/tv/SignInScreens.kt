package ephyra.tv

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import ephyra.core.Account
import ephyra.shared.core.Accounts
import ephyra.shared.core.Servers
import ephyra.shared.signin.AddServerViewModel
import ephyra.shared.signin.ManageViewModel
import ephyra.shared.signin.SignInViewModel
import ephyra.shared.signin.UsersViewModel
import ephyra.tv.signin.AddServerScreen
import ephyra.tv.signin.ManageScreen
import ephyra.tv.signin.SignInScreen
import ephyra.tv.signin.UsersScreen
import ephyra.tv.ui.Pages
import kotlinx.serialization.Serializable

/** Where someone can be before they are signed in */
@Serializable
sealed interface SignInDestination : NavKey {
    @Serializable data object Users : SignInDestination
    @Serializable data object AddServer : SignInDestination
    @Serializable data class SignIn(val server: String) : SignInDestination
    @Serializable data class Manage(val account: String) : SignInDestination
}

/** Creates every screen before sign-in with what it needs, and moves between them. [start] is what is open at first */
@Composable
fun SignInScreens(
    accounts: Accounts,
    servers: Servers,
    start: List<SignInDestination>,
    signedIn: (Account) -> Unit,
    leave: () -> Unit,
) {
    val open = rememberNavBackStack(*start.toTypedArray())
    val back = {
        if (open.size == 1) leave() else open.closeLast()
    }

    Pages(open) {
        entry<SignInDestination.Users> {
            UsersScreen(
                viewModel { UsersViewModel(accounts, servers) },
                signedIn,
                manage = { open.add(SignInDestination.Manage(it.id)) },
                addUser = { open.add(SignInDestination.SignIn(it)) },
                addServer = { open[open.lastIndex] = SignInDestination.AddServer },
            )
        }
        entry<SignInDestination.AddServer> {
            AddServerScreen(viewModel { AddServerViewModel(servers) }, added = { open.signIn(it.id) }, back)
        }
        entry<SignInDestination.SignIn> { page ->
            SignInScreen(
                viewModel { SignInViewModel(accounts, servers, page.server) },
                signedIn,
                changeServer = { open.add(SignInDestination.AddServer) },
            )
        }
        entry<SignInDestination.Manage> { page ->
            ManageScreen(viewModel { ManageViewModel(accounts, page.account) }, done = back)
        }
    }
}

/** In place of adding a server, and of signing in to the one before, so Back does not return to those */
private fun NavBackStack<NavKey>.signIn(server: String) {
    removeAll { it is SignInDestination.AddServer || it is SignInDestination.SignIn }
    add(SignInDestination.SignIn(server))
}

private fun NavBackStack<NavKey>.closeLast() {
    removeAt(lastIndex)
}

package ephyra.tv

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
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
import ephyra.tv.ui.OpenScreens
import ephyra.tv.ui.Pages
import ephyra.tv.ui.rememberOpenScreens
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
    val open = rememberOpenScreens(*start.toTypedArray())
    fun close(page: SignInDestination) = if (open.isOnly(page)) leave() else open.close(page)

    Pages(open) {
        entry<SignInDestination.Users> { page ->
            UsersScreen(
                viewModel { UsersViewModel(accounts, servers) },
                signedIn,
                manage = { open.open(page, SignInDestination.Manage(it.id)) },
                addUser = { open.open(page, SignInDestination.SignIn(it)) },
                addServer = { open.replace(page, by = SignInDestination.AddServer) },
            )
        }
        entry<SignInDestination.AddServer> { page ->
            AddServerScreen(viewModel { AddServerViewModel(servers) }, added = { open.signIn(page, it.id) }, cancel = { close(page) })
        }
        entry<SignInDestination.SignIn> { page ->
            SignInScreen(
                viewModel { SignInViewModel(accounts, servers, page.server) },
                signedIn,
                changeServer = { open.open(page, SignInDestination.AddServer) },
            )
        }
        entry<SignInDestination.Manage> { page ->
            ManageScreen(viewModel { ManageViewModel(accounts, page.account) }, done = { close(page) })
        }
    }
}

/** In place of adding a server, and of signing in to the one before, so Back does not return to those */
private fun OpenScreens.signIn(from: SignInDestination, server: String) =
    replace(from, by = SignInDestination.SignIn(server), with = { it is SignInDestination.SignIn })

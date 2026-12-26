package ephyra.tv

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import ephyra.core.Account
import ephyra.shared.core.Accounts
import ephyra.shared.core.Servers
import ephyra.shared.features.signin.AddServerViewModel
import ephyra.shared.features.signin.ManageServerViewModel
import ephyra.shared.features.signin.ManageUserViewModel
import ephyra.shared.features.signin.ServersViewModel
import ephyra.shared.features.signin.SignInDestination
import ephyra.shared.features.signin.SignInViewModel
import ephyra.shared.features.signin.UsersViewModel
import ephyra.shared.features.signin.openAddUser
import ephyra.shared.features.signin.openServerSelection
import ephyra.shared.features.signin.openSignIn
import ephyra.shared.navigation.NavigationHost
import ephyra.shared.navigation.rememberNavigator
import ephyra.tv.signin.AddServerScreen
import ephyra.tv.signin.ManageScreen
import ephyra.tv.signin.ManageServerScreen
import ephyra.tv.signin.ServersScreen
import ephyra.tv.signin.SignInScreen
import ephyra.tv.signin.UsersScreen
import ephyra.tv.ui.NoMovement

/** Creates every screen before sign-in with what it needs, and moves between them. [start] is what is open at first */
@Composable
fun SignInScreens(
    accounts: Accounts,
    servers: Servers,
    start: List<SignInDestination>,
    signedIn: (Account) -> Unit,
    leave: () -> Unit,
) {
    val navigator = rememberNavigator(*start.toTypedArray())
    fun close(page: SignInDestination) = if (navigator.isOnly(page)) leave() else navigator.goBack(page)

    NavigationHost(navigator, NoMovement) {
        entry<SignInDestination.Users> { page ->
            UsersScreen(
                viewModel { UsersViewModel(accounts, servers) },
                signedIn,
                manage = { navigator.navigate(page, SignInDestination.ManageUser(it.id)) },
                addUser = { navigator.openAddUser(page, it) },
                addServer = { navigator.replace(page, SignInDestination.AddServer) },
            )
        }
        entry<SignInDestination.SelectServer> { page ->
            ServersScreen(
                viewModel { ServersViewModel(servers) },
                choose = { navigator.navigate(page, SignInDestination.SignIn(it.id)) },
                manage = { navigator.navigate(page, SignInDestination.ManageServer(it.id)) },
                addServer = { navigator.navigate(page, SignInDestination.AddServer) },
                back = { close(page) },
            )
        }
        entry<SignInDestination.AddServer> { page ->
            AddServerScreen(viewModel { AddServerViewModel(servers) }, added = { navigator.openSignIn(page, it.id) }, cancel = { close(page) })
        }
        entry<SignInDestination.SignIn> { page ->
            SignInScreen(
                viewModel { SignInViewModel(accounts, servers, page.serverId) },
                signedIn,
                changeServer = { navigator.openServerSelection(page) },
            )
        }
        entry<SignInDestination.ManageUser> { page ->
            ManageScreen(viewModel { ManageUserViewModel(accounts, page.accountId) }, done = { close(page) })
        }
        entry<SignInDestination.ManageServer> { page ->
            ManageServerScreen(viewModel { ManageServerViewModel(accounts, servers, page.serverId) }, done = { close(page) })
        }
    }
}

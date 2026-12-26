package ephyra.mobile

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import ephyra.core.Account
import ephyra.mobile.signin.AddServerScreen
import ephyra.mobile.signin.ManageScreen
import ephyra.mobile.signin.ManageServerScreen
import ephyra.mobile.signin.ServersScreen
import ephyra.mobile.signin.SignInScreen
import ephyra.mobile.signin.UsersScreen
import ephyra.mobile.ui.Fading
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

/** Creates every screen before sign-in with what it needs, and moves between them. [start] is what is open at first */
@Composable
fun SignInScreens(
    accounts: Accounts,
    servers: Servers,
    start: List<SignInDestination>,
    signedIn: (Account) -> Unit,
) {
    val navigator = rememberNavigator(*start.toTypedArray())

    NavigationHost(navigator, Fading) {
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
                back = { navigator.goBack(page) },
            )
        }
        entry<SignInDestination.AddServer> { page ->
            AddServerScreen(
                viewModel { AddServerViewModel(servers) },
                added = { navigator.openSignIn(page, it.id) },
                back = if (navigator.isOnly(page)) null else ({ navigator.goBack(page) }),
            )
        }
        entry<SignInDestination.SignIn> { page ->
            SignInScreen(
                viewModel { SignInViewModel(accounts, servers, page.serverId) },
                signedIn,
                changeServer = { navigator.openServerSelection(page) },
                back = { navigator.goBack(page) },
            )
        }
        entry<SignInDestination.ManageUser> { page ->
            ManageScreen(viewModel { ManageUserViewModel(accounts, page.accountId) }, back = { navigator.goBack(page) })
        }
        entry<SignInDestination.ManageServer> { page ->
            ManageServerScreen(viewModel { ManageServerViewModel(accounts, servers, page.serverId) }, back = { navigator.goBack(page) })
        }
    }
}

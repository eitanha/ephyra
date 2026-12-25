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
import ephyra.shared.navigation.Pages
import ephyra.shared.navigation.rememberOpenScreens
import ephyra.shared.signin.AddServerViewModel
import ephyra.shared.signin.ManageServerViewModel
import ephyra.shared.signin.ManageViewModel
import ephyra.shared.signin.ServersViewModel
import ephyra.shared.signin.SignInDestination
import ephyra.shared.signin.SignInViewModel
import ephyra.shared.signin.UsersViewModel
import ephyra.shared.signin.addUser
import ephyra.shared.signin.added
import ephyra.shared.signin.changeServer

/** Creates every screen before sign-in with what it needs, and moves between them. [start] is what is open at first */
@Composable
fun SignInScreens(
    accounts: Accounts,
    servers: Servers,
    start: List<SignInDestination>,
    signedIn: (Account) -> Unit,
) {
    val open = rememberOpenScreens(*start.toTypedArray())

    Pages(open, Fading) {
        entry<SignInDestination.Users> { page ->
            UsersScreen(
                viewModel { UsersViewModel(accounts, servers) },
                signedIn,
                manage = { open.open(page, SignInDestination.Manage(it.id)) },
                addUser = { open.addUser(page, it) },
                addServer = { open.replace(page, by = SignInDestination.AddServer) },
            )
        }
        entry<SignInDestination.ChooseServer> { page ->
            ServersScreen(
                viewModel { ServersViewModel(servers) },
                choose = { open.open(page, SignInDestination.SignIn(it.id)) },
                manage = { open.open(page, SignInDestination.ManageServer(it.id)) },
                addServer = { open.open(page, SignInDestination.AddServer) },
                back = { open.close(page) },
            )
        }
        entry<SignInDestination.AddServer> { page ->
            AddServerScreen(
                viewModel { AddServerViewModel(servers) },
                added = { open.added(page, it.id) },
                back = if (open.isOnly(page)) null else ({ open.close(page) }),
            )
        }
        entry<SignInDestination.SignIn> { page ->
            SignInScreen(
                viewModel { SignInViewModel(accounts, servers, page.server) },
                signedIn,
                changeServer = { open.changeServer(page) },
                back = { open.close(page) },
            )
        }
        entry<SignInDestination.Manage> { page ->
            ManageScreen(viewModel { ManageViewModel(accounts, page.account) }, back = { open.close(page) })
        }
        entry<SignInDestination.ManageServer> { page ->
            ManageServerScreen(viewModel { ManageServerViewModel(accounts, servers, page.server) }, back = { open.close(page) })
        }
    }
}

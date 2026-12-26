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
import ephyra.shared.navigation.Pages
import ephyra.shared.navigation.rememberOpenScreens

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
                manage = { open.open(page, SignInDestination.ManageUser(it.id)) },
                addUser = { open.openAddUser(page, it) },
                addServer = { open.replace(page, by = SignInDestination.AddServer) },
            )
        }
        entry<SignInDestination.SelectServer> { page ->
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
                added = { open.openSignIn(page, it.id) },
                back = if (open.isOnly(page)) null else ({ open.close(page) }),
            )
        }
        entry<SignInDestination.SignIn> { page ->
            SignInScreen(
                viewModel { SignInViewModel(accounts, servers, page.serverId) },
                signedIn,
                changeServer = { open.openServerSelection(page) },
                back = { open.close(page) },
            )
        }
        entry<SignInDestination.ManageUser> { page ->
            ManageScreen(viewModel { ManageUserViewModel(accounts, page.accountId) }, back = { open.close(page) })
        }
        entry<SignInDestination.ManageServer> { page ->
            ManageServerScreen(viewModel { ManageServerViewModel(accounts, servers, page.serverId) }, back = { open.close(page) })
        }
    }
}

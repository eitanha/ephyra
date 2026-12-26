package ephyra.mobile.signin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Account
import ephyra.core.Server
import ephyra.mobile.R
import ephyra.mobile.components.ButtonSize
import ephyra.mobile.components.GlassButton
import ephyra.mobile.components.Page
import ephyra.mobile.components.PrimaryButton
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.shared.R as Shared
import ephyra.shared.features.signin.UsersViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

/** [addUser] gets the servers to sign in to. [addServer] replaces this page while there is none */
@Composable
fun UsersScreen(
    viewModel: UsersViewModel,
    open: (Account) -> Unit,
    manage: (Account) -> Unit,
    addUser: (List<Server>) -> Unit,
    addServer: () -> Unit,
) {
    val state by viewModel.choices.collectAsStateWithLifecycle()

    Page(state, viewModel::retry) { users ->
        when {
            users.servers.isEmpty() -> NavigationEffect(users) { addServer() }
            else -> UsersContent(users.accounts, open, manage, addUser = { addUser(users.servers) })
        }
    }
}

/** While someone manages the users, a tap on one leads to them and not into the app */
@Composable
fun UsersContent(accounts: List<Account>, open: (Account) -> Unit, manage: (Account) -> Unit, addUser: () -> Unit) {
    var wantsToManage by rememberSaveable { mutableStateOf(false) }
    val managing = wantsToManage && accounts.isNotEmpty()

    BackHandler(managing) { wantsToManage = false }
    SignInPage(back = null, buttons = {}) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(36.dp), Alignment.CenterHorizontally) {
            Heading(managing)
            Everyone(accounts, managing, if (managing) manage else open, addUser)
            when {
                accounts.isEmpty() -> {}
                managing -> PrimaryButton(stringResource(Shared.string.manage_done), { wantsToManage = false }, size = ButtonSize.Medium)
                else -> GlassButton(
                    stringResource(Shared.string.users_manage),
                    { wantsToManage = true },
                    Shared.drawable.ic_edit,
                    ButtonSize.Medium,
                )
            }
        }
    }
}

@Composable
private fun Heading(managing: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Title(stringResource(if (managing) R.string.users_manage_title else Shared.string.users_title))
        if (managing) Label(stringResource(R.string.users_manage_hint), TextStyles.UserServer, Colors.Secondary)
    }
}

@Composable
private fun Everyone(accounts: List<Account>, managing: Boolean, press: (Account) -> Unit, addUser: () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(28.dp),
        maxItemsInEachRow = if (isWide()) 5 else 2,
    ) {
        accounts.forEachIndexed { place, account -> User(account, place, managing) { press(account) } }
        AddUser(addUser)
    }
}

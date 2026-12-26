package ephyra.tv.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Account
import ephyra.core.Server
import ephyra.shared.R as Shared
import ephyra.shared.features.signin.SignInChoices
import ephyra.shared.features.signin.UsersViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.Page
import ephyra.tv.ui.Place
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.placed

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

    Page(state, viewModel::retry, loading = { Opening() }) { users ->
        when {
            users.servers.isEmpty() -> NavigationEffect(users) { addServer() }
            else -> UsersContent(users, open, manage, addUser = { addUser(users.servers) })
        }
    }
}

@Composable
fun UsersContent(users: SignInChoices, open: (Account) -> Unit, manage: (Account) -> Unit, addUser: () -> Unit) {
    SignInPage(Modifier.drawBehind { glow() }) {
        Column(verticalArrangement = Arrangement.spacedBy(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Label(stringResource(Shared.string.users_title), TextStyles.PageTitle, Colors.Text, modifier = Modifier.semantics { heading() })
            Everyone(users.accounts, open, manage, addUser)
        }
    }
}

@Composable
private fun Everyone(
    accounts: List<Account>,
    open: (Account) -> Unit,
    manage: (Account) -> Unit,
    addUser: () -> Unit,
) {
    val place = rememberSaveable(saver = Place.Saver) { Place() }
    val start = remember(accounts) { place.startIn(accounts.map(Account::id) + ADD_USER) }

    LazyRow(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
    ) {
        itemsIndexed(accounts, { _, account -> account.id }) { index, account ->
            User(account, index, open, manage, Modifier.placed(place, account.id, index, start))
        }
        item(ADD_USER) {
            AddUser(addUser, Modifier.placed(place, ADD_USER, accounts.size, start))
        }
    }
}

/** Where a server's id would be, which never has a space */
private const val ADD_USER = "add user"

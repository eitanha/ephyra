package ephyra.tv.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Account
import ephyra.shared.signin.Users
import ephyra.shared.signin.UsersViewModel
import ephyra.tv.R
import ephyra.tv.components.Page
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.Place
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.WhenDone
import ephyra.tv.ui.startFocus

/** [addUser] gets the id of the server to sign in to. [addServer] replaces this page while there is no server at all */
@Composable
fun UsersScreen(
    viewModel: UsersViewModel,
    open: (Account) -> Unit,
    manage: (Account) -> Unit,
    addUser: (String) -> Unit,
    addServer: () -> Unit,
) {
    val state by viewModel.users.collectAsStateWithLifecycle()

    Page(state, viewModel::tryAgain) { users ->
        when (val server = users.newest) {
            null -> WhenDone(users) { addServer() }
            else -> UsersContent(users, open, manage, addUser = { addUser(server.id) })
        }
    }
}

@Composable
fun UsersContent(users: Users, open: (Account) -> Unit, manage: (Account) -> Unit, addUser: () -> Unit) {
    Column(
        Modifier.fillMaxSize().drawBehind { glow() },
        Arrangement.spacedBy(40.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Label(stringResource(R.string.users_title), TextStyles.PageTitle, Colors.Text, modifier = Modifier.semantics { heading() })
        Everyone(users.accounts, open, manage, addUser)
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

/** Remembers that the remote is here, and puts it here when the page opens if it was before */
@Composable
private fun Modifier.placed(place: Place, key: String, index: Int, start: Place.Start): Modifier {
    val here = if (index == start.index) startFocus() else this
    return here.onFocusChanged { if (it.hasFocus) place.set(key, index) }
}

/** A light oval in the middle of the page */
private fun DrawScope.glow() {
    val (wide, high) = size.width * .34f to size.height * .42f
    val colors = arrayOf(0f to Colors.Glow, .5f to Colors.GlowEdge, 1f to Colors.Ground)

    scale(scaleX = wide / high, scaleY = 1f) {
        drawRect(Brush.radialGradient(*colors, radius = high))
    }
}

/** Where a server's id would be, which never has a space */
private const val ADD_USER = "add user"

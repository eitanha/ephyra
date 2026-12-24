package ephyra.tv.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Account
import ephyra.shared.home.HomeViewModel
import ephyra.tv.R
import ephyra.tv.components.GlassButton
import ephyra.tv.components.Page
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus

/** Only says who is signed in, until Home has its rows */
@Composable
fun HomeScreen(viewModel: HomeViewModel, switchUser: () -> Unit, signIn: () -> Unit) {
    val state by viewModel.account.collectAsStateWithLifecycle()

    Page(state, viewModel::tryAgain, signIn) { account -> HomeContent(account, switchUser) }
}

@Composable
fun HomeContent(account: Account, switchUser: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(
            stringResource(R.string.home_signed_in, account.name),
            TextStyles.FormTitle,
            Colors.Text,
            modifier = Modifier.semantics { heading() },
        )
        Label(account.server.name, TextStyles.Body, Colors.Secondary)
        GlassButton(stringResource(R.string.home_switch_user), switchUser, modifier = Modifier.startFocus())
    }
}

package ephyra.mobile.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Account
import ephyra.mobile.components.GlassButton
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.features.signin.ManageUserState
import ephyra.shared.features.signin.ManageUserViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Avatar
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.displayAddress
import ephyra.shared.ui.format.joinParts
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors

@Composable
fun ManageScreen(viewModel: ManageUserViewModel, back: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    NavigationEffect(state.takeIf { it.isSignedOut }) { back() }
    ManageContent(state, viewModel::signOut, back)
}

@Composable
fun ManageContent(state: ManageUserState, signOut: () -> Unit, back: () -> Unit) {
    val text = stringResource(Shared.string.manage_sign_out)

    SignInPage(back, { GlassButton(text, signOut, modifier = Modifier.fillMaxWidth()) }) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
            state.account?.let { Who(it, state.index) }
            state.error?.let { Problem(stringResource(it.text())) }
        }
    }
}

@Composable
private fun Who(account: Account, place: Int) {
    Avatar(account, place, LargeAvatar)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Title(account.name)
        Label(joinParts(account.server.name, account.server.displayAddress()), TextStyles.ServerDetail, Colors.Faint, maxLines = 1)
    }
}

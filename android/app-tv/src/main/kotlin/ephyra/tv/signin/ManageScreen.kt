package ephyra.tv.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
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
import ephyra.shared.R as Shared
import ephyra.shared.features.signin.ManageUserState
import ephyra.shared.features.signin.ManageUserViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Avatar
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.AvatarSizes
import ephyra.tv.components.GlassButton
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus

@Composable
fun ManageScreen(viewModel: ManageUserViewModel, done: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    NavigationEffect(state.takeIf { it.isSignedOut }) { done() }
    ManageContent(state, viewModel::signOut, done)
}

@Composable
fun ManageContent(state: ManageUserState, signOut: () -> Unit, done: () -> Unit) {
    SignInPage(Modifier.background(Colors.Ground)) {
        Column(Modifier.width(240.dp), Arrangement.spacedBy(28.dp), Alignment.CenterHorizontally) {
            state.account?.let { Who(it, state.index) }
            state.error?.let { Label(stringResource(it.text()), TextStyles.FieldHint, Colors.Error) }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(stringResource(Shared.string.manage_done), done, modifier = Modifier.fillMaxWidth().startFocus())
                GlassButton(stringResource(Shared.string.manage_sign_out), signOut, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Who(account: Account, place: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(account, place, AvatarSizes.Large)
        Label(account.name, TextStyles.FormTitle, Colors.Text, modifier = Modifier.semantics { heading() }, maxLines = 1)
        ServerLine(account.server, answers = null)
    }
}

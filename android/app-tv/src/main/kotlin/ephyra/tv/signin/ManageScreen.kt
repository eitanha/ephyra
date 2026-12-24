package ephyra.tv.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import ephyra.shared.core.text
import ephyra.shared.signin.ManageState
import ephyra.shared.signin.ManageViewModel
import ephyra.tv.R
import ephyra.tv.components.Avatar
import ephyra.tv.components.GlassButton
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.WhenDone
import ephyra.tv.ui.startFocus

@Composable
fun ManageScreen(viewModel: ManageViewModel, done: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    WhenDone(state.takeIf { it.signedOut }) { done() }
    ManageContent(state, viewModel::signOut, done)
}

@Composable
fun ManageContent(state: ManageState, signOut: () -> Unit, done: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Colors.Ground), Alignment.Center) {
        Column(Modifier.width(240.dp), Arrangement.spacedBy(28.dp), Alignment.CenterHorizontally) {
            state.account?.let { Who(it, state.place) }
            state.problem?.let { Label(stringResource(it.text()), TextStyles.FieldHint, Colors.Problem) }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(stringResource(R.string.manage_done), done, modifier = Modifier.fillMaxWidth().startFocus())
                GlassButton(stringResource(R.string.manage_sign_out), signOut, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Who(account: Account, place: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(account, place)
        Label(account.name, TextStyles.FormTitle, Colors.Text, modifier = Modifier.semantics { heading() }, lines = 1)
        ServerLine(account.server)
    }
}

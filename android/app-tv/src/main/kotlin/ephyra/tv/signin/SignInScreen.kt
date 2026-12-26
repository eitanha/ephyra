package ephyra.tv.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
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
import ephyra.core.Server
import ephyra.shared.features.signin.QuickConnectState
import ephyra.shared.features.signin.SignInState
import ephyra.shared.features.signin.SignInViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.R
import ephyra.tv.ui.TextStyles

@Composable
fun SignInScreen(viewModel: SignInViewModel, open: (Account) -> Unit, changeServer: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    NavigationEffect(state.account, open)
    SignInContent(state, viewModel::signIn, changeServer)
}

@Composable
fun SignInContent(state: SignInState, signIn: (String, String) -> Unit, changeServer: () -> Unit) {
    SignInPage(Modifier.background(Colors.Ground)) {
        Column(verticalArrangement = Arrangement.spacedBy(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.height(51.dp)) { state.server?.let { Title(it, state.isReachable) } }

            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(36.dp)) {
                if (state.quickConnect != QuickConnectState.Disabled) {
                    QuickConnect(state.quickConnect, Modifier.width(260.dp))
                    Or()
                }
                Password(state.password, signIn, changeServer, Modifier.width(260.dp))
            }
        }
    }
}

@Composable
private fun Title(server: Server, answers: Boolean?) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(
            stringResource(R.string.sign_in_title, server.name),
            TextStyles.FormTitle,
            Colors.Text,
            modifier = Modifier.semantics { heading() },
            maxLines = 1,
        )
        ServerLine(server, answers)
    }
}

@Composable
private fun Or() {
    Column(Modifier.fillMaxHeight(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Line()
        Label(stringResource(R.string.sign_in_or), TextStyles.Status, Colors.Faint)
        Line()
    }
}

@Composable
private fun ColumnScope.Line() {
    Box(Modifier.weight(1f).width(.5.dp).background(Colors.Line))
}

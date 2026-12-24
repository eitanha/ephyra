package ephyra.tv.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import ephyra.shared.signin.QuickConnectState
import ephyra.shared.signin.SignInState
import ephyra.shared.signin.SignInViewModel
import ephyra.tv.R
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.WhenDone
import ephyra.tv.ui.aboveKeyboard

@Composable
fun SignInScreen(viewModel: SignInViewModel, open: (Account) -> Unit, changeServer: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    WhenDone(state.account, open)
    SignInContent(state, viewModel::signIn, changeServer)
}

@Composable
fun SignInContent(state: SignInState, signIn: (String, String) -> Unit, changeServer: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Colors.Ground).aboveKeyboard(),
        Arrangement.spacedBy(32.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(51.dp)) { state.server?.let { Title(it) } }

        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(36.dp)) {
            if (state.quickConnect != QuickConnectState.Off) {
                QuickConnect(state.quickConnect, Modifier.width(260.dp))
                Or()
            }
            Password(state.password, signIn, changeServer, Modifier.width(260.dp))
        }
    }
}

@Composable
private fun Title(server: Server) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(
            stringResource(R.string.sign_in_title, server.name),
            TextStyles.FormTitle,
            Colors.Text,
            modifier = Modifier.semantics { heading() },
            lines = 1,
        )
        ServerLine(server)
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

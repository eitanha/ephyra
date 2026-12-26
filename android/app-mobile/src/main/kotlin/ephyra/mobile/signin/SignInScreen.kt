package ephyra.mobile.signin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Account
import ephyra.core.Server
import ephyra.mobile.R
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.press
import ephyra.shared.features.signin.QuickConnectState
import ephyra.shared.features.signin.SignInState
import ephyra.shared.features.signin.SignInViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

@Composable
fun SignInScreen(viewModel: SignInViewModel, open: (Account) -> Unit, changeServer: () -> Unit, back: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    NavigationEffect(state.account, open)
    SignInContent(state, viewModel::signIn, changeServer, back)
}

/** With a password, or with a code when the user asks for it. Back from the code leads to the password */
@Composable
fun SignInContent(state: SignInState, signIn: (String, String) -> Unit, changeServer: () -> Unit, back: () -> Unit) {
    var wantsCode by rememberSaveable { mutableStateOf(false) }
    val username = rememberTextFieldState() // Here, so that it is still there after looking at the code
    val hasCode = state.quickConnect != QuickConnectState.Disabled
    val server: @Composable () -> Unit = { ChosenServer(state.server, state.isReachable, changeServer) }

    BackHandler(wantsCode && hasCode) { wantsCode = false }
    when {
        wantsCode && hasCode -> QuickConnect(state.quickConnect, server, usePassword = { wantsCode = false })
        else -> Password(state.password, username, signIn, if (hasCode) ({ wantsCode = true }) else null, server, back)
    }
}

/** Always as high, so that nothing moves when the server is there */
@Composable
private fun ChosenServer(server: Server?, answers: Boolean?, change: () -> Unit) {
    Column(Modifier.padding(bottom = 24.dp).heightIn(min = 59.dp)) {
        if (server == null) return@Column

        ServerLine(server, answers, Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
            Label(
                stringResource(R.string.sign_in_change_server),
                TextStyles.SmallButton,
                Colors.Text,
                maxLines = 1,
                Modifier.press(change).padding(12.dp, 13.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Colors.Line))
    }
}

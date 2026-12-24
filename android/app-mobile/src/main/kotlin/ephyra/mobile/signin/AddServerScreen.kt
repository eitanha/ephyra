package ephyra.mobile.signin

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Server
import ephyra.mobile.components.PrimaryButton
import ephyra.shared.R as Shared
import ephyra.shared.core.text
import ephyra.shared.navigation.WhenDone
import ephyra.shared.signin.AddServerState
import ephyra.shared.signin.AddServerViewModel

private val AddressKeyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go)

/** [back] is null when there is nothing before this page */
@Composable
fun AddServerScreen(viewModel: AddServerViewModel, added: (Server) -> Unit, back: (() -> Unit)?) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    WhenDone((state as? AddServerState.Added)?.server, added)
    AddServerContent(state, viewModel::connect, back)
}

@Composable
fun AddServerContent(state: AddServerState, connect: (String) -> Unit, back: (() -> Unit)?) {
    val address = rememberTextFieldState()
    val enter = { connect(address.text.toString()) }
    val button = connectText(state)

    SignInPage(back, { PrimaryButton(button, enter, modifier = Modifier.fillMaxWidth()) }) {
        Title(stringResource(Shared.string.add_server_title), Modifier.padding(bottom = 20.dp))
        Field(
            stringResource(Shared.string.add_server_address),
            address,
            AddressKeyboard,
            enter,
            stringResource(Shared.string.add_server_hint),
            problem(state),
        )
    }
}

@Composable
private fun problem(state: AddServerState) = when (state) {
    is AddServerState.Failed -> stringResource(state.problem.text(notFound = Shared.string.problem_no_server))
    else -> null
}

@Composable
private fun connectText(state: AddServerState) = when (state) {
    AddServerState.Connecting, is AddServerState.Added -> stringResource(Shared.string.add_server_connecting)
    else -> stringResource(Shared.string.add_server_connect)
}

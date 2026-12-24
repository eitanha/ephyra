package ephyra.tv.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Server
import ephyra.shared.R as Shared
import ephyra.shared.core.text
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.navigation.WhenDone
import ephyra.shared.signin.AddServerState
import ephyra.shared.signin.AddServerViewModel
import ephyra.tv.components.GlassButton
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus

private val AddressKeyboard = KeyboardOptions(
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Uri,
    imeAction = ImeAction.Go,
)

@Composable
fun AddServerScreen(viewModel: AddServerViewModel, added: (Server) -> Unit, cancel: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    WhenDone((state as? AddServerState.Added)?.server, added)
    AddServerContent(state, viewModel::connect, cancel)
}

@Composable
fun AddServerContent(state: AddServerState, connect: (String) -> Unit, cancel: () -> Unit) {
    val address = rememberTextFieldState()
    val enter = { connect(address.text.toString()) }

    SignInPage(Modifier.background(Colors.Ground)) {
        Column(Modifier.width(320.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
            Label(stringResource(Shared.string.add_server_title), TextStyles.FormTitle, Colors.Text, modifier = Modifier.semantics { heading() })
            Field(
                stringResource(Shared.string.add_server_address),
                address,
                AddressKeyboard,
                enter,
                stringResource(Shared.string.add_server_hint),
                problem(state),
                modifier = Modifier.startFocus(),
            )
            Column(Modifier.padding(top = 2.dp), Arrangement.spacedBy(8.dp)) {
                PrimaryButton(connectText(state), enter, modifier = Modifier.fillMaxWidth())
                GlassButton(stringResource(Shared.string.cancel), cancel, modifier = Modifier.fillMaxWidth())
            }
        }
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

package ephyra.tv.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import ephyra.shared.core.text
import ephyra.shared.signin.AddServerState
import ephyra.shared.signin.AddServerViewModel
import ephyra.tv.R
import ephyra.tv.components.GlassButton
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.WhenDone
import ephyra.tv.ui.startFocus
import ephyra.shared.R as Shared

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

    Box(Modifier.fillMaxSize().background(Colors.Ground), Alignment.Center) {
        Column(Modifier.width(320.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
            Label(stringResource(R.string.add_server_title), TextStyles.FormTitle, Colors.Text, modifier = Modifier.semantics { heading() })
            Field(
                stringResource(R.string.add_server_address),
                address,
                AddressKeyboard,
                enter,
                stringResource(R.string.add_server_hint),
                problem(state),
                modifier = Modifier.startFocus(),
            )
            Column(Modifier.padding(top = 2.dp), Arrangement.spacedBy(8.dp)) {
                PrimaryButton(connectText(state), enter, modifier = Modifier.fillMaxWidth())
                GlassButton(stringResource(R.string.cancel), cancel, modifier = Modifier.fillMaxWidth())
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
    AddServerState.Connecting, is AddServerState.Added -> stringResource(R.string.add_server_connecting)
    else -> stringResource(R.string.add_server_connect)
}

package ephyra.mobile.signin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Server
import ephyra.mobile.components.GlassButton
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.features.signin.ManageServerState
import ephyra.shared.features.signin.ManageServerViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.displayAddress
import ephyra.shared.ui.format.joinLocalized
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors

@Composable
fun ManageServerScreen(viewModel: ManageServerViewModel, back: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    NavigationEffect(state.takeIf { it.isDeleted }) { back() }
    BackHandler(state.isDeleting) {} // The list would still have the server. It takes two seconds at most
    ManageServerContent(state, viewModel::delete, back = { if (!state.isDeleting) back() })
}

@Composable
fun ManageServerContent(state: ManageServerState, delete: () -> Unit, back: () -> Unit) {
    val text = stringResource(if (state.isDeleting) Shared.string.server_deleting else Shared.string.server_delete)

    SignInPage(back, { GlassButton(text, delete, modifier = Modifier.fillMaxWidth()) }) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
            state.server?.let { Which(it) }
            if (state.userNames.isNotEmpty()) {
                val also = stringResource(Shared.string.server_delete_users, state.userNames.joinLocalized(LocalResources.current))
                Label(also, TextStyles.UserServer.copy(textAlign = TextAlign.Center), Colors.Secondary)
            }
            state.error?.let { Problem(stringResource(it.text())) }
        }
    }
}

@Composable
private fun Which(server: Server) {
    Icon(Shared.drawable.ic_server, Colors.Label, Modifier.size(48.dp))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Title(server.name)
        Label(server.displayAddress(), TextStyles.ServerDetail, Colors.Faint, maxLines = 1)
    }
}

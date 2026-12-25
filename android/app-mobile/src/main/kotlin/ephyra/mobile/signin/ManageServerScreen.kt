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
import ephyra.shared.core.text
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.shared.navigation.WhenDone
import ephyra.shared.signin.ManageServerState
import ephyra.shared.signin.ManageServerViewModel
import ephyra.shared.texts.place
import ephyra.shared.texts.together

@Composable
fun ManageServerScreen(viewModel: ManageServerViewModel, back: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    WhenDone(state.takeIf { it.deleted }) { back() }
    BackHandler(state.deleting) {} // The list would still have the server. It takes two seconds at most
    ManageServerContent(state, viewModel::delete, back = { if (!state.deleting) back() })
}

@Composable
fun ManageServerContent(state: ManageServerState, delete: () -> Unit, back: () -> Unit) {
    val text = stringResource(if (state.deleting) Shared.string.server_deleting else Shared.string.server_delete)

    SignInPage(back, { GlassButton(text, delete, modifier = Modifier.fillMaxWidth()) }) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
            state.server?.let { Which(it) }
            if (state.users.isNotEmpty()) {
                val also = stringResource(Shared.string.server_delete_users, state.users.together(LocalResources.current))
                Label(also, TextStyles.UserServer.copy(textAlign = TextAlign.Center), Colors.Secondary)
            }
            state.problem?.let { Problem(stringResource(it.text())) }
        }
    }
}

@Composable
private fun Which(server: Server) {
    Icon(Shared.drawable.ic_server, Colors.Label, Modifier.size(48.dp))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Title(server.name)
        Label(server.place(), TextStyles.ServerDetail, Colors.Faint, lines = 1)
    }
}

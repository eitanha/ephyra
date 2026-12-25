package ephyra.tv.signin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Server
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
import ephyra.tv.components.GlassButton
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus

@Composable
fun ManageServerScreen(viewModel: ManageServerViewModel, done: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    WhenDone(state.takeIf { it.deleted }) { done() }
    BackHandler(state.deleting) {} // The list would still have the server. It takes two seconds at most
    ManageServerContent(state, viewModel::delete, done = { if (!state.deleting) done() })
}

@Composable
fun ManageServerContent(state: ManageServerState, delete: () -> Unit, done: () -> Unit) {
    val text = stringResource(if (state.deleting) Shared.string.server_deleting else Shared.string.server_delete)

    SignInPage(Modifier.background(Colors.Ground)) {
        Column(Modifier.width(240.dp), Arrangement.spacedBy(28.dp), Alignment.CenterHorizontally) {
            state.server?.let { Which(it) }
            if (state.users.isNotEmpty()) {
                val also = stringResource(Shared.string.server_delete_users, state.users.together(LocalResources.current))
                Label(also, TextStyles.FieldHint.copy(textAlign = TextAlign.Center), Colors.Secondary)
            }
            state.problem?.let { Label(stringResource(it.text()), TextStyles.FieldHint, Colors.Problem) }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(stringResource(Shared.string.manage_done), done, modifier = Modifier.fillMaxWidth().startFocus())
                GlassButton(text, delete, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Which(server: Server) {
    Column(verticalArrangement = Arrangement.spacedBy(11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Shared.drawable.ic_server, Colors.Label, Modifier.size(32.dp))
        Label(server.name, TextStyles.FormTitle, Colors.Text, modifier = Modifier.semantics { heading() }, lines = 1)
        Label(server.place(), TextStyles.ServerDetail, Colors.Secondary, lines = 1)
    }
}

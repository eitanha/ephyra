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
import ephyra.shared.features.signin.ManageServerState
import ephyra.shared.features.signin.ManageServerViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.displayAddress
import ephyra.shared.ui.format.joinLocalized
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.GlassButton
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus

@Composable
fun ManageServerScreen(viewModel: ManageServerViewModel, done: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    NavigationEffect(state.takeIf { it.isDeleted }) { done() }
    BackHandler(state.isDeleting) {} // The list would still have the server. It takes two seconds at most
    ManageServerContent(state, viewModel::delete, done = { if (!state.isDeleting) done() })
}

@Composable
fun ManageServerContent(state: ManageServerState, delete: () -> Unit, done: () -> Unit) {
    val text = stringResource(if (state.isDeleting) Shared.string.server_deleting else Shared.string.server_delete)

    SignInPage(Modifier.background(Colors.Ground)) {
        Column(Modifier.width(240.dp), Arrangement.spacedBy(28.dp), Alignment.CenterHorizontally) {
            state.server?.let { Which(it) }
            if (state.userNames.isNotEmpty()) {
                val also = stringResource(Shared.string.server_delete_users, state.userNames.joinLocalized(LocalResources.current))
                Label(also, TextStyles.FieldHint.copy(textAlign = TextAlign.Center), Colors.Secondary)
            }
            state.error?.let { Label(stringResource(it.text()), TextStyles.FieldHint, Colors.Error) }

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
        Label(server.name, TextStyles.FormTitle, Colors.Text, modifier = Modifier.semantics { heading() }, maxLines = 1)
        Label(server.displayAddress(), TextStyles.ServerDetail, Colors.Secondary, maxLines = 1)
    }
}

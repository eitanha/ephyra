package ephyra.mobile.signin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Server
import ephyra.mobile.R
import ephyra.mobile.components.GlassButton
import ephyra.mobile.components.Page
import ephyra.mobile.components.PrimaryButton
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.press
import ephyra.mobile.ui.pressLine
import ephyra.shared.R as Shared
import ephyra.shared.features.signin.ServerStatus
import ephyra.shared.features.signin.ServersViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.displayAddress
import ephyra.shared.ui.theme.Colors

/** The servers that were added before, to sign in to one of them. Without any it leads [back] by itself */
@Composable
fun ServersScreen(
    viewModel: ServersViewModel,
    choose: (Server) -> Unit,
    manage: (Server) -> Unit,
    addServer: () -> Unit,
    back: () -> Unit,
) {
    val state by viewModel.statuses.collectAsStateWithLifecycle()

    Page(state, viewModel::retry) { servers ->
        when {
            servers.isEmpty() -> NavigationEffect(servers) { back() }
            else -> ServersContent(servers, choose, manage, addServer, back)
        }
    }
}

/** While someone manages the servers, a tap on one leads to it and not to Sign in */
@Composable
fun ServersContent(
    servers: List<ServerStatus>,
    choose: (Server) -> Unit,
    manage: (Server) -> Unit,
    addServer: () -> Unit,
    back: () -> Unit,
) {
    var managing by rememberSaveable { mutableStateOf(false) }
    val press = if (managing) manage else choose

    BackHandler(managing) { managing = false }
    SignInPage(
        if (managing) ({ managing = false }) else back,
        { if (managing) Done { managing = false } else Buttons(addServer) { managing = true } },
    ) {
        Column(Modifier.padding(bottom = 20.dp), Arrangement.spacedBy(6.dp)) {
            Title(stringResource(if (managing) R.string.servers_manage_title else Shared.string.servers_title))
            if (managing) Label(stringResource(R.string.servers_manage_hint), TextStyles.UserServer, Colors.Secondary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            servers.forEach { known -> key(known.server.id) { ServerStatus(known, managing) { press(known.server) } } }
        }
    }
}

@Composable
private fun Buttons(addServer: () -> Unit, manage: () -> Unit) {
    GlassButton(stringResource(Shared.string.servers_add), addServer, Shared.drawable.ic_add, modifier = Modifier.fillMaxWidth())
    GlassButton(stringResource(Shared.string.users_manage), manage, Shared.drawable.ic_edit, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Done(done: () -> Unit) = PrimaryButton(stringResource(Shared.string.manage_done), done, modifier = Modifier.fillMaxWidth())

/** One that does not answer can be chosen as well, since it can be back by then. With a pencil when a tap leads to [managing] it */
@Composable
private fun ServerStatus(known: ServerStatus, managing: Boolean, press: () -> Unit) {
    val detail = if (known.isReachable == false) stringResource(Shared.string.servers_off) else known.server.displayAddress()
    val edit = stringResource(R.string.servers_edit, known.server.name)
    val line = Modifier.fillMaxWidth().pressLine(press).heightIn(min = 68.dp)

    ServerLine(known.server, known.isReachable, if (managing) line.semantics { contentDescription = edit } else line, detail) {
        Icon(if (managing) Shared.drawable.ic_edit else Shared.drawable.ic_right, Colors.Faint, Modifier.size(18.dp))
    }
}

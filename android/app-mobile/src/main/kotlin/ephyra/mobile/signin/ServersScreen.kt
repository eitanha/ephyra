package ephyra.mobile.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Server
import ephyra.mobile.components.GlassButton
import ephyra.mobile.components.Page
import ephyra.mobile.ui.PressLook
import ephyra.mobile.ui.press
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.signin.KnownServer
import ephyra.shared.signin.ServersViewModel
import ephyra.shared.texts.place

/** The servers that were added before, to sign in to one of them */
@Composable
fun ServersScreen(viewModel: ServersViewModel, choose: (Server) -> Unit, addServer: () -> Unit, back: () -> Unit) {
    val state by viewModel.known.collectAsStateWithLifecycle()

    Page(state, viewModel::tryAgain) { ServersContent(it, choose, addServer, back) }
}

@Composable
fun ServersContent(servers: List<KnownServer>, choose: (Server) -> Unit, addServer: () -> Unit, back: () -> Unit) {
    val add = stringResource(Shared.string.servers_add)

    SignInPage(back, { GlassButton(add, addServer, Shared.drawable.ic_add, modifier = Modifier.fillMaxWidth()) }) {
        Title(stringResource(Shared.string.servers_title), Modifier.padding(bottom = 20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            servers.forEach { known -> key(known.server.id) { KnownServer(known) { choose(known.server) } } }
        }
    }
}

/** One that does not answer can be chosen as well, since it can be back by then */
@Composable
private fun KnownServer(known: KnownServer, choose: () -> Unit) {
    val detail = if (known.answers == false) stringResource(Shared.string.servers_off) else known.server.place()
    val line = Modifier.fillMaxWidth().press(choose, PressLook.Line).heightIn(min = 68.dp).padding(horizontal = 8.dp)

    ServerLine(known.server, known.answers, line, detail) { Icon(Shared.drawable.ic_right, Colors.Faint, Modifier.size(18.dp)) }
}

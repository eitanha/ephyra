package ephyra.tv.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Server
import ephyra.shared.R as Shared
import ephyra.shared.features.signin.ServerStatus
import ephyra.shared.features.signin.ServersViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.displayAddress
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.GlassButton
import ephyra.tv.components.Page
import ephyra.tv.components.ServerIcon
import ephyra.tv.components.focusedLine
import ephyra.tv.ui.Place
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.placed

/** How wide a server is, and how much room "Manage" has beside it */
private val Line = 390.dp
private val Beside = 104.dp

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
            else -> ServersContent(servers, choose, manage, addServer)
        }
    }
}

@Composable
fun ServersContent(servers: List<ServerStatus>, choose: (Server) -> Unit, manage: (Server) -> Unit, addServer: () -> Unit) {
    val place = rememberSaveable(saver = Place.Saver) { Place() }
    val ids = servers.map { it.server.id }
    val start = remember(ids) { place.startIn(ids + ADD_SERVER) }

    SignInPage(Modifier.background(Colors.Ground)) {
        Column(Modifier.width(Line).padding(vertical = 64.dp)) { // Clear of the logo, however many servers there are
            Label(stringResource(Shared.string.servers_title), TextStyles.FormTitle, Colors.Text, modifier = Modifier.semantics { heading() })
            Column(
                Modifier
                    .requiredWidth(Line + Beside * 2) // The same room at both sides, so that the servers stay in line with the page
                    .padding(top = 18.dp)
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 2.dp),
                Arrangement.spacedBy(5.dp),
            ) {
                servers.forEachIndexed { index, known ->
                    key(known.server.id) {
                        ServerStatus(known, choose, manage, Modifier.placed(place, known.server.id, index, start))
                    }
                }
            }
            Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(.5.dp).background(Colors.Line))
            GlassButton(
                stringResource(Shared.string.servers_add),
                addServer,
                Shared.drawable.ic_add,
                modifier = Modifier.placed(place, ADD_SERVER, servers.size, start),
            )
        }
    }
}

/** A server, with "Manage" beside it while the remote is here */
@Composable
private fun ServerStatus(known: ServerStatus, choose: (Server) -> Unit, manage: (Server) -> Unit, modifier: Modifier) {
    var here by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth().onFocusChanged { here = it.hasFocus }) {
        ServerChoice(known, { choose(known.server) }, modifier.align(Alignment.Center))
        if (here) Manage(known.server.name, Modifier.align(Alignment.CenterEnd)) { manage(known.server) }
    }
}

/** One that does not answer can be chosen as well, since it can be back by then */
@Composable
private fun ServerChoice(known: ServerStatus, choose: () -> Unit, modifier: Modifier) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val off = known.isReachable == false

    Row(
        modifier
            .graphicsLayer {
                scaleX = if (focused) 1.03f else 1f
                scaleY = scaleX
            }
            .width(Line)
            .height(52.dp)
            .drawBehind { if (focused) focusedLine(round = 9.dp) }
            .clickable(remote, indication = null, role = Role.Button, onClick = choose)
            .padding(horizontal = 14.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        ServerIcon(
            known.isReachable,
            if (focused) Colors.Text else Colors.Label,
            ground = if (focused) Colors.PanelFocus.compositeOver(Colors.Ground) else Colors.Ground,
            Modifier.size(15.dp),
        )
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Label(known.server.name, TextStyles.SectionTitle, if (off) Colors.Label else Colors.Text, maxLines = 1)
            Label(if (off) stringResource(Shared.string.servers_off) else known.server.displayAddress(), TextStyles.Status, Colors.Secondary, maxLines = 1)
        }
        Icon(Shared.drawable.ic_right, if (focused) Colors.Text else Colors.Faint)
    }
}

/** Where a server's id would be, which never has a space */
private const val ADD_SERVER = "add server"

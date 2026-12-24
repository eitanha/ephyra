package ephyra.tv.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ephyra.core.Server
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.look.ServerIcon
import ephyra.tv.ui.TextStyles

/** Which server, and where it is */
@Composable
fun ServerLine(server: Server, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        ServerIcon(answers = true)
        Label(server.name, TextStyles.ServerName, Colors.Text, lines = 1)
        Label(server.place(), TextStyles.ServerDetail, Colors.Secondary, lines = 1)
    }
}

/** Its address, as short as a person would say it */
fun Server.place() = addresses.first().substringAfter("://")

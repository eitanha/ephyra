package ephyra.tv.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ephyra.core.Server
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.displayAddress
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.ServerIcon
import ephyra.tv.ui.TextStyles

/** Which server, where it is, and whether it [answers]. Null when nobody knows */
@Composable
fun ServerLine(server: Server, answers: Boolean?, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        ServerIcon(answers)
        Label(server.name, TextStyles.ServerName, Colors.Text, maxLines = 1)
        Label(server.displayAddress(), TextStyles.ServerDetail, Colors.Secondary, maxLines = 1)
    }
}

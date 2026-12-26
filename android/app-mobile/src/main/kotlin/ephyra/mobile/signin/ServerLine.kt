package ephyra.mobile.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ephyra.core.Server
import ephyra.mobile.components.ServerIcon
import ephyra.mobile.ui.TextStyles
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.displayAddress
import ephyra.shared.ui.theme.Colors

/** Which server, whether it [answers], and what there is to say about it. [end] is what can be done with it */
@Composable
fun ServerLine(
    server: Server,
    answers: Boolean?,
    modifier: Modifier = Modifier,
    detail: String = server.displayAddress(),
    end: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(32.dp), Alignment.Center) { ServerIcon(answers, modifier = Modifier.size(18.dp)) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Label(server.name, TextStyles.ServerName, if (answers == false) Colors.Label else Colors.Text, maxLines = 1)
            Label(detail, TextStyles.ServerDetail, Colors.Faint, maxLines = 1)
        }
        end()
    }
}

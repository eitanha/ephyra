package ephyra.tv.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.unit.dp
import ephyra.core.Server
import ephyra.tv.R
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Icon
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles

/** Which server, and where it is */
@Composable
fun ServerLine(server: Server, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Icon(R.drawable.ic_server, Colors.Label, Modifier.drawWithContent { withDot() })
        Label(server.name, TextStyles.ServerName, Colors.Text, lines = 1)
        Label(server.addresses.first().substringAfter("://"), TextStyles.ServerDetail, Colors.Secondary, lines = 1)
    }
}

private fun ContentDrawScope.withDot() {
    val middle = Offset(size.width, size.height)

    drawContent()
    drawCircle(Colors.Ground, 2.5.dp.toPx(), middle)
    drawCircle(Colors.Accent, 1.5.dp.toPx(), middle)
}

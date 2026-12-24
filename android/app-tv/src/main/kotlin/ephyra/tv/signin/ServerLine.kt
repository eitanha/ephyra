package ephyra.tv.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
        ServerIcon(Colors.Label, dot = Colors.Accent)
        Label(server.name, TextStyles.ServerName, Colors.Text, lines = 1)
        Label(server.place(), TextStyles.ServerDetail, Colors.Secondary, lines = 1)
    }
}

/** Its address, as short as a person would say it */
fun Server.place() = addresses.first().substringAfter("://")

/** The [dot] says whether it answers. Null means that nobody knows yet */
@Composable
fun ServerIcon(color: Color, dot: Color?, modifier: Modifier = Modifier) =
    Icon(R.drawable.ic_server, color, modifier.drawWithContent { withDot(dot) })

private fun ContentDrawScope.withDot(color: Color?) {
    val middle = Offset(size.width, size.height)

    drawContent()
    if (color == null) return

    drawCircle(Colors.Ground, 2.5.dp.toPx(), middle)
    drawCircle(color, 1.5.dp.toPx(), middle)
}

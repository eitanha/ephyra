package ephyra.tv.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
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

/** The [dot] says whether it answers. Null means that nobody knows yet. [ground] is what is behind it, to set it apart from the icon */
@Composable
fun ServerIcon(color: Color, dot: Color?, radius: Dp = 2.5.dp, ground: Color = Colors.Ground, modifier: Modifier = Modifier) =
    Icon(
        R.drawable.ic_server,
        color,
        modifier.drawWithContent {
            drawContent()
            if (dot != null) dot(dot, radius.toPx(), ground)
        },
    )

private fun DrawScope.dot(color: Color, radius: Float, ground: Color) {
    val middle = Offset(size.width, size.height) - Offset(.5.dp.toPx(), .5.dp.toPx())

    drawCircle(ground, radius * 1.5f, middle)
    drawCircle(color, radius, middle)
}

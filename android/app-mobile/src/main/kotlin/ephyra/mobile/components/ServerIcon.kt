package ephyra.mobile.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import ephyra.shared.R as Shared
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.theme.Colors

/**
 * A server, with a dot at its corner: purple when it [answers], and grey when it does not. Null means that nobody knows yet, and has no
 * dot. All of it grows with the icon.
 */
@Composable
fun ServerIcon(answers: Boolean?, modifier: Modifier = Modifier) = Icon(
    Shared.drawable.ic_server,
    Colors.Label,
    modifier.drawWithContent {
        drawContent()
        if (answers != null) dot(if (answers) Colors.Accent else Colors.Off)
    },
)

/** With a line of the ground around it, which sets it apart from the icon */
private fun DrawScope.dot(color: Color) {
    val corner = Offset(size.width, size.height)

    drawCircle(Colors.Ground, size.width * .29f, corner)
    drawCircle(color, size.width * .21f, corner)
}

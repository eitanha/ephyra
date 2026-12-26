package ephyra.tv.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import ephyra.shared.R
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.theme.Colors

/**
 * A server, with a dot at its corner: purple when it [answers], and grey when it does not. Null means that nobody knows yet, and has no
 * dot. [ground] is the color behind the icon, which sets the dot apart from it. All of it grows with the icon.
 */
@Composable
fun ServerIcon(answers: Boolean?, color: Color = Colors.Label, ground: Color = Colors.Ground, modifier: Modifier = Modifier) =
    Icon(
        R.drawable.ic_server,
        color,
        modifier.drawWithContent {
            drawContent()
            if (answers != null) dot(if (answers) Colors.Accent else Colors.Off, ground)
        },
    )

private fun DrawScope.dot(color: Color, ground: Color) {
    val corner = Offset(size.width, size.height)

    drawCircle(ground, size.width * .29f, corner)
    drawCircle(color, size.width * .21f, corner)
}

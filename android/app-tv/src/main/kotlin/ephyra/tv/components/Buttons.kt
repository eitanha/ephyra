package ephyra.tv.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles

/** What the page is for. Already white, so the focus enlarges it and adds a halo */
@Composable
fun PrimaryButton(text: String, press: () -> Unit, modifier: Modifier = Modifier) {
    Pill(text, TextStyles.PrimaryButton, { Colors.OnPrimary }, press, modifier) { focused ->
        if (focused) inset(-2.dp.toPx()) { pill(Colors.FocusHalo) }
        pill(Colors.Primary)
    }
}

/** A second choice beside it. Turns white, so the focus is never in doubt */
@Composable
fun GlassButton(text: String, press: () -> Unit, modifier: Modifier = Modifier) {
    val color = { focused: Boolean -> if (focused) Colors.OnPrimary else Colors.OnGlass }

    Pill(text, TextStyles.GlassButton, color, press, modifier) { focused ->
        if (focused) return@Pill pill(Colors.Primary)

        pill(Colors.Glass)
        inset(.25.dp.toPx()) { pill(Colors.GlassLine, Stroke(.5.dp.toPx())) }
    }
}

@Composable
private fun Pill(
    text: String,
    style: TextStyle,
    color: (focused: Boolean) -> Color,
    press: () -> Unit,
    modifier: Modifier,
    look: DrawScope.(focused: Boolean) -> Unit,
) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()

    Box(
        modifier
            .graphicsLayer {
                scaleX = if (focused) 1.05f else 1f
                scaleY = scaleX
            }
            .height(36.dp)
            .drawBehind { look(focused) }
            .clickable(remote, indication = null, role = Role.Button, onClick = press)
            .padding(horizontal = 18.dp),
        Alignment.Center,
    ) {
        Label(text, style, color(focused))
    }
}

private fun DrawScope.pill(color: Color, style: DrawStyle = Fill) {
    val corner = CornerRadius(size.height / 2)
    drawRoundRect(color, Offset.Zero, size, corner, style)
}

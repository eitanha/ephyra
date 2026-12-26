package ephyra.tv.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.ui.TextStyles

/** How big a button is. [gap] is between its icon and its text */
enum class ButtonSize(val height: Dp, val padding: Dp, val gap: Dp, val glass: TextStyle) {
    Small(28.dp, 12.dp, 5.dp, TextStyles.SmallButton),
    Medium(32.dp, 16.dp, 5.dp, TextStyles.MediumButton),
    Large(36.dp, 18.dp, 7.dp, TextStyles.GlassButton),
}

/** What the page is for. Already white, so the focus enlarges it and adds a halo */
@Composable
fun PrimaryButton(text: String, press: () -> Unit, @DrawableRes icon: Int? = null, modifier: Modifier = Modifier) {
    Pill(text, icon, ButtonSize.Large, TextStyles.PrimaryButton, { Colors.OnPrimary }, press, modifier) { focused ->
        if (focused) inset(-2.dp.toPx()) { pill(Colors.FocusHalo) }
        pill(Colors.Primary)
    }
}

/** A second choice beside it. Turns white, so the focus is never in doubt */
@Composable
fun GlassButton(
    text: String,
    press: () -> Unit,
    @DrawableRes icon: Int? = null,
    size: ButtonSize = ButtonSize.Large,
    modifier: Modifier = Modifier,
) {
    val color = { focused: Boolean -> if (focused) Colors.OnPrimary else Colors.OnGlass }

    Pill(text, icon, size, size.glass, color, press, modifier) { focused ->
        if (focused) pill(Colors.Primary) else glass()
    }
}

@Composable
private fun Pill(
    text: String,
    @DrawableRes icon: Int?,
    size: ButtonSize,
    style: TextStyle,
    color: (focused: Boolean) -> Color,
    press: () -> Unit,
    modifier: Modifier,
    look: DrawScope.(focused: Boolean) -> Unit,
) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()

    Row(
        modifier
            .graphicsLayer {
                scaleX = if (focused) 1.05f else 1f
                scaleY = scaleX
            }
            .height(size.height)
            .drawBehind { look(focused) }
            .clickable(remote, indication = null, role = Role.Button, onClick = press)
            .padding(start = if (icon == null) size.padding else size.padding - 3.dp, end = size.padding),
        Arrangement.spacedBy(size.gap, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, color(focused))
        Label(text, style, color(focused))
    }
}

/** The design's glass, without its blur. Purple for something that is [on] */
internal fun DrawScope.glass(on: Boolean = false) {
    pill(if (on) Colors.On else Colors.Glass)
    outline(if (on) Colors.OnLine else Colors.GlassLine, .5.dp)
}

/** Along the inside of a pill */
internal fun DrawScope.outline(color: Color, width: Dp) = inset(width.toPx() / 2) { pill(color, Stroke(width.toPx())) }

internal fun DrawScope.pill(color: Color, style: DrawStyle = Fill) {
    val corner = CornerRadius(size.height / 2)
    drawRoundRect(color, Offset.Zero, size, corner, style)
}

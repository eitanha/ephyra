package ephyra.mobile.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.createRippleModifierNode
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.shared.ui.theme.Colors

/** Of a line that can be pressed, in a list or a panel */
val LineShape = RoundedCornerShape(10.dp)

/** What the user can press. Android's ripple spreads from the finger and fills its [shape], in the [color] of what is written on it */
fun Modifier.press(press: () -> Unit, shape: Shape = CircleShape, color: Color = Colors.Text, role: Role = Role.Button) =
    clip(shape).clickable(interactionSource = null, indication = Ripple(color), role = role, onClick = press)

/** The same for a whole line of a page or a panel. The ripple goes a little [beyond] its text, which stays in line with what is around it */
fun Modifier.pressLine(press: () -> Unit, role: Role = Role.Button, beyond: PaddingValues = BesideText) =
    beyondEdges(beyond).press(press, LineShape, role = role).padding(beyond)

private val BesideText = PaddingValues(horizontal = 10.dp)

/**
 * The same for a picture with texts below it or on it. The ripple is only on the part that has [ripple] with this [touch], and so not over
 * the texts
 */
fun Modifier.press(press: () -> Unit, touch: MutableInteractionSource) =
    clickable(touch, indication = null, role = Role.Button, onClick = press)

fun Modifier.ripple(touch: InteractionSource, shape: Shape) = clip(shape).indication(touch, Ripple(Colors.Text, OnPicture))

/** For what lies over a page or a film. A tap on it, beside its buttons, does not reach what is below */
fun Modifier.keepTaps() = pointerInput(Unit) {}

/** How much of its color is seen: what Material has on a dark ground, and on strong colors. A keyboard's focus and a mouse show too */
private val OnGround = RippleAlpha(pressedAlpha = .1f, focusedAlpha = .1f, hoveredAlpha = .08f, draggedAlpha = .16f)
private val OnPicture = RippleAlpha(pressedAlpha = .24f, focusedAlpha = .24f, hoveredAlpha = .08f, draggedAlpha = .16f)

private data class Ripple(private val color: Color, private val alpha: RippleAlpha = OnGround) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource) =
        createRippleModifierNode(interactionSource, bounded = true, radius = Dp.Unspecified, color = { color }, rippleAlpha = { alpha })
}

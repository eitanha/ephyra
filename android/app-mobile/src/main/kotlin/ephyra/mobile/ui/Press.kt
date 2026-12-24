package ephyra.mobile.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.shared.look.Colors
import kotlinx.coroutines.launch

/** What the user can press. Its [look] is only seen while the finger is down */
fun Modifier.press(press: () -> Unit, look: PressLook, role: Role = Role.Button) =
    clickable(interactionSource = null, indication = look, role = role, onClick = press)

/** A little smaller, by [scale], and with a [veil] over it. The veil's [corner] is that of what it is over, or null for a pill or circle */
data class PressLook(val scale: Float, val veil: Color, val corner: Dp? = null) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource, this)

    companion object {
        val Primary = PressLook(.97f, Colors.PressedLight)
        val Glass = PressLook(.97f, Colors.PressedDark)
        val Line = PressLook(.98f, Colors.PressedDark, 10.dp)
        val Card = PressLook(.96f, Colors.PressedLight, 8.dp)

        /** A round picture with a text below it, which has no edge that a veil could follow */
        val Tile = PressLook(.94f, Color.Transparent)
    }
}

private class PressNode(private val touch: InteractionSource, private val look: PressLook) : Modifier.Node(), DrawModifierNode {
    private var pressed = false

    override fun onAttach() {
        coroutineScope.launch {
            touch.interactions.collect {
                if (it !is PressInteraction) return@collect
                pressed = it is PressInteraction.Press
                invalidateDraw()
            }
        }
    }

    /** A list uses its cards again, and the next one was not pressed */
    override fun onDetach() {
        pressed = false
    }

    override fun ContentDrawScope.draw() {
        if (!pressed) return drawContent()

        scale(look.scale) {
            this@draw.drawContent()
            drawRoundRect(look.veil, cornerRadius = CornerRadius(look.corner?.toPx() ?: (size.minDimension / 2)))
        }
    }
}

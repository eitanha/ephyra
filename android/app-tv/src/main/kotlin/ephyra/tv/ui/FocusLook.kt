package ephyra.tv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** A white ring around what has the focus, which also grows a little */
data class FocusRing(private val corner: Dp, private val grow: Float = 1.05f) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FocusNode(interactionSource) { shown ->
        val content = this
        scale(1f + (grow - 1f) * shown) {
            content.drawContent()
            if (shown > 0f) ring(corner, shown)
        }
    }
}

/** Moves the text under a card out of the way of its [FocusRing] */
data class FocusDrop(private val by: Dp = 4.dp) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FocusNode(interactionSource) { shown ->
        val content = this
        translate(top = by.toPx() * shown) { content.drawContent() }
    }
}

/** Around the picture, not over it */
private fun DrawScope.ring(corner: Dp, shown: Float) {
    val line = 2.dp.toPx()
    val round = CornerRadius(corner.toPx() + line / 2)
    inset(-line / 2) { drawRoundRect(Colors.Focus, alpha = shown, cornerRadius = round, style = Stroke(line)) }
}

/** It only draws, so moving the focus composes and measures nothing. The look gets how much of it shows, from 0 to 1 */
private class FocusNode(
    private val remote: InteractionSource,
    private val look: ContentDrawScope.(shown: Float) -> Unit,
) : Modifier.Node(), DrawModifierNode {
    private val shown = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            remote.interactions.collectLatest { change ->
                when (change) {
                    is FocusInteraction.Focus -> shown.animateTo(1f, tween(MOVE, easing = Move))
                    is FocusInteraction.Unfocus -> shown.animateTo(0f, tween(MOVE, easing = Move))
                }
            }
        }
    }

    override fun ContentDrawScope.draw() = look(shown.value)
}

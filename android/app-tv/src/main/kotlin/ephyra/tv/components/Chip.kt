package ephyra.tv.components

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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.ui.TextStyles

/** A small choice. Purple when it is [on], which its text says too, and with a white ring while the remote is on it */
@Composable
fun Chip(text: String, press: () -> Unit, on: Boolean, height: Dp, modifier: Modifier = Modifier, value: String? = null) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()

    Row(
        modifier
            .graphicsLayer {
                scaleX = if (focused) 1.06f else 1f
                scaleY = scaleX
            }
            .height(height)
            .drawBehind { chip(on, focused) }
            .clickable(remote, indication = null, role = Role.Button, onClick = press)
            .semantics { selected = on }
            .padding(horizontal = 12.dp),
        Arrangement.spacedBy(5.dp),
        Alignment.CenterVertically,
    ) {
        Label(text, TextStyles.SmallButton, chipText(on, focused), maxLines = 1)
        if (value != null) Label(value, TextStyles.SmallButton, Colors.Secondary, maxLines = 1)
    }
}

private fun chipText(on: Boolean, focused: Boolean) = when {
    focused -> Colors.Focus
    on -> Colors.OnText
    else -> Colors.OnGlass
}

private fun DrawScope.chip(on: Boolean, focused: Boolean) {
    glass(on)
    if (focused) outline(Colors.Focus, 1.5.dp)
}

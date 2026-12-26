package ephyra.tv.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.theme.Colors

/**
 * A round button. [name] says what it does. Purple when it is [on], also with the remote on it, so a press shows at once. Without
 * its [glass], only the icon shows.
 */
@Composable
fun IconButton(
    @DrawableRes icon: Int,
    name: String,
    press: () -> Unit,
    size: Dp = 36.dp,
    on: Boolean = false,
    glass: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()

    Box(
        modifier
            .graphicsLayer {
                scaleX = if (focused) 1.05f else 1f
                scaleY = scaleX
            }
            .size(size)
            .drawBehind {
                when {
                    focused && on -> {
                        pill(Colors.Accent)
                        outline(Colors.Focus, 1.5.dp)
                    }
                    focused -> pill(Colors.Primary)
                    glass -> glass(on)
                }
            }
            .clickable(remote, indication = null, role = Role.Button, onClick = press)
            .semantics {
                contentDescription = name
                selected = on
            },
        Alignment.Center,
    ) {
        Icon(icon, iconColor(on, focused))
    }
}

private fun iconColor(on: Boolean, focused: Boolean) = when {
    focused && on -> Colors.Focus
    focused -> Colors.OnPrimary
    on -> Colors.OnText
    else -> Colors.OnGlass
}

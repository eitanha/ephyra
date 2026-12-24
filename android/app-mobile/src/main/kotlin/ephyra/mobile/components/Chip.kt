package ephyra.mobile.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.PressLook
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.press
import ephyra.mobile.ui.sizes
import ephyra.shared.look.Colors
import ephyra.shared.look.Label

/** One of a row, such as a genre or a season, of which one is [on] */
@Composable
fun Chip(text: String, on: Boolean, choose: () -> Unit, modifier: Modifier = Modifier) {
    val wide = isWide()

    Frame(on, choose, Role.Tab, if (wide) 20.dp else 16.dp, modifier.semantics { selected = on }) {
        Label(text, if (wide) TextStyles.LargeBarTab else TextStyles.BarTab, if (on) Colors.OnText else Colors.OnGlass, lines = 1)
    }
}

/** What is set, such as "Audio English". It is on while the place to set it is [open] */
@Composable
fun ValueChip(name: String, value: String, open: Boolean, press: () -> Unit, modifier: Modifier = Modifier) {
    val style = if (isWide()) TextStyles.BarTab else TextStyles.SmallChip

    Frame(open, press, Role.Button, if (isWide()) 16.dp else 14.dp, modifier) {
        Label(name, style, if (open) Colors.OnText else Colors.OnGlass, lines = 1)
        Label(value, style, Colors.Secondary, lines = 1)
    }
}

@Composable
private fun Frame(on: Boolean, press: () -> Unit, role: Role, side: Dp, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.press(press, PressLook.Glass, role).glass(on).heightIn(min = sizes().chip).padding(horizontal = side),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
        content,
    )
}

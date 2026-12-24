package ephyra.mobile.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
    val (style, side) = if (isWide()) TextStyles.LargeBarTab to 20.dp else TextStyles.BarTab to 16.dp

    Box(
        modifier
            .press(choose, PressLook.Glass, Role.Tab)
            .semantics { selected = on }
            .glass(on)
            .heightIn(min = sizes().chip)
            .padding(horizontal = side),
        Alignment.Center,
    ) { Label(text, style, if (on) Colors.OnText else Colors.OnGlass, lines = 1) }
}

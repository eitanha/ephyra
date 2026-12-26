package ephyra.mobile.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.press
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

/** Says what is chosen, and opens the [list] to choose from */
@Composable
fun DropButton(text: String, list: OptionList, @DrawableRes icon: Int? = null, glass: Boolean = true) {
    var open by remember { mutableStateOf(false) }

    Box {
        Row(
            Modifier
                .press({ open = true })
                .then(if (glass) Modifier.glass().padding(horizontal = 16.dp) else Modifier.padding(horizontal = 4.dp))
                .heightIn(min = sizes().chip),
            Arrangement.spacedBy(6.dp),
            Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, Colors.OnGlass, Modifier.size(16.dp))
            Label(text, if (isWide()) TextStyles.LargeBarTab else TextStyles.BarTab, Colors.OnGlass, maxLines = 1, Modifier.weight(1f, fill = false))
            Icon(Shared.drawable.ic_down, Colors.OnGlass, Modifier.size(14.dp))
        }
        OptionsPanel(open, list) { open = false }
    }
}

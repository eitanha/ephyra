package ephyra.mobile.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.PressLook
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.press
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label

/** One of several to choose from */
data class Option(val text: String, val detail: String? = null)

/** What the user chooses from. [selected] and what they [choose] are places in the [options] */
class OptionList(
    val title: String,
    val options: List<Option>,
    val selected: Int,
    val choose: (Int) -> Unit,
    val detail: String? = null,
)

/** A [Panel] to choose in */
@Composable
fun OptionsPanel(open: Boolean, list: OptionList, close: () -> Unit) =
    Panel(open, list.title, list.detail, close) { OptionLines(list, close) }

/** Choosing also [closes][close] what they are in */
@Composable
fun OptionLines(list: OptionList, close: () -> Unit) =
    list.options.forEachIndexed { index, option -> OptionLine(option, index == list.selected) { list.choose(index); close() } }

@Composable
private fun OptionLine(option: Option, selected: Boolean, choose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .press(choose, PressLook.Line, Role.RadioButton)
            .semantics { this.selected = selected }
            .drawBehind { divider() }
            .heightIn(min = 56.dp)
            .padding(vertical = 10.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Label(option.text, TextStyles.PanelLine, Colors.Text)
            option.detail?.let { Label(it, TextStyles.PanelDetail, Colors.Detail) }
        }
        if (selected) Selected()
    }
}

/** At the top of a line */
fun DrawScope.divider() = drawLine(Colors.Divider, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())

@Composable
private fun Selected() {
    Row(
        Modifier.glass(on = true).padding(start = 6.dp, top = 2.dp, end = 10.dp, bottom = 2.dp),
        Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically,
    ) {
        Icon(Shared.drawable.ic_check, Colors.OnText, Modifier.size(12.dp))
        Label(stringResource(Shared.string.menu_selected), TextStyles.Selected, Colors.OnText, lines = 1)
    }
}

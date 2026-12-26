package ephyra.mobile.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import ephyra.mobile.R
import ephyra.mobile.components.IconButton
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.typeAtOnce
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

private val Shape = RoundedCornerShape(12.dp)
private val Keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search)

/** What was typed is searched for at once, so the keyboard's own button only puts it away */
@Composable
fun SearchField(text: TextFieldState, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.bar_search)
    val keyboard = LocalSoftwareKeyboardController.current

    BasicTextField(
        text,
        modifier.typeAtOnce().semantics { contentDescription = label },
        keyboardOptions = Keyboard,
        onKeyboardAction = { keyboard?.hide() },
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = TextStyles.FieldText.copy(color = Colors.Text),
        cursorBrush = SolidColor(Colors.Text),
        decorator = { input -> Around(text) { input() } },
    )
}

@Composable
private fun Around(text: TextFieldState, input: @Composable () -> Unit) {
    val empty = text.text.isEmpty()

    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(Colors.Field, Shape).border(1.dp, Colors.Accent, Shape).padding(start = 14.dp),
        Arrangement.spacedBy(11.dp),
        Alignment.CenterVertically,
    ) {
        Icon(R.drawable.ic_search, Colors.Secondary, Modifier.size(20.dp))
        Box(Modifier.weight(1f)) {
            if (empty) Label(stringResource(R.string.search_field), TextStyles.FieldText, Colors.Faint, maxLines = 1)
            input()
        }
        if (!empty) {
            IconButton(R.drawable.ic_clear, stringResource(R.string.search_clear), { text.clearText() }, side = 48.dp, iconSide = 18.dp, color = Colors.Secondary)
        }
    }
}

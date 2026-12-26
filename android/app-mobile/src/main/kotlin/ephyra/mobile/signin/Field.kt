package ephyra.mobile.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.mobile.R
import ephyra.mobile.components.IconButton
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

private val Shape = RoundedCornerShape(8.dp)
private val Style = TextStyles.FieldText.copy(color = Colors.Text)
private val Cursor = SolidColor(Colors.Text)

/** A text the user types. [enter] is null when the keyboard leads to the next field */
@Composable
fun Field(
    label: String,
    text: TextFieldState,
    keyboard: KeyboardOptions,
    enter: (() -> Unit)? = null,
    hint: String? = null,
    problem: String? = null,
    modifier: Modifier = Modifier,
) = Labeled(label, hint, problem) {
    val touch = remember { MutableInteractionSource() }

    BasicTextField(
        text,
        modifier.semantics { contentDescription = label },
        keyboardOptions = keyboard,
        onKeyboardAction = enter?.let(::action),
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = Style,
        cursorBrush = Cursor,
        interactionSource = touch,
        decorator = box(touch, wrong = problem != null),
    )
}

/** The same for a secret, which only shows when the user asks for it */
@Composable
fun SecretField(
    label: String,
    text: TextFieldState,
    keyboard: KeyboardOptions,
    enter: () -> Unit,
    problem: String? = null,
    modifier: Modifier = Modifier,
) = Labeled(label, hint = null, problem) {
    val touch = remember { MutableInteractionSource() }
    var shown by remember { mutableStateOf(false) }

    Box(contentAlignment = Alignment.CenterEnd) {
        BasicSecureTextField(
            text,
            modifier.semantics { contentDescription = label },
            keyboardOptions = keyboard,
            onKeyboardAction = action(enter),
            textStyle = Style,
            cursorBrush = Cursor,
            interactionSource = touch,
            textObfuscationMode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
            decorator = box(touch, wrong = problem != null, end = 50.dp),
        )
        IconButton(
            if (shown) R.drawable.ic_hide else R.drawable.ic_show,
            stringResource(if (shown) R.string.sign_in_hide_password else R.string.sign_in_show_password),
            { shown = !shown },
            side = 50.dp,
            iconSide = 18.dp,
            color = Colors.Faint,
        )
    }
}

/** What to type is above the field, and a hint or a problem below it */
@Composable
private fun Labeled(label: String, hint: String?, problem: String?, field: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(label, TextStyles.FieldLabel, Colors.Label)
        field()
        when {
            problem != null -> Problem(problem)
            hint != null -> Label(hint, TextStyles.FieldHint, Colors.Detail)
        }
    }
}

private fun action(enter: () -> Unit) = KeyboardActionHandler { enter() }

/** Around the text. [end] is the room for a button after it */
@Composable
private fun box(touch: MutableInteractionSource, wrong: Boolean, end: Dp = 14.dp): TextFieldDecorator {
    val focused by touch.collectIsFocusedAsState()
    val line = when {
        wrong -> Colors.FieldError
        focused -> Colors.Accent
        else -> Colors.FieldLine
    }

    return TextFieldDecorator { input ->
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .background(Colors.Field, Shape)
                .border(1.dp, line, Shape)
                .padding(start = 14.dp, end = end),
            Alignment.CenterStart,
        ) { input() }
    }
}

@Composable
fun Problem(text: String) {
    Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Icon(Shared.drawable.ic_problem, Colors.Error, Modifier.size(16.dp))
        Label(text, TextStyles.FieldHint, Colors.Error)
    }
}

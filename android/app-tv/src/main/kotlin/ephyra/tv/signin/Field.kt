package ephyra.tv.signin

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.shared.R as Shared
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.onOk

/** A text the user types, with what it is above it, and a hint or a problem below it */
@Composable
fun Field(
    label: String,
    text: TextFieldState,
    keyboard: KeyboardOptions,
    enter: () -> Unit,
    hint: String? = null,
    problem: String? = null,
    secret: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Label(label, TextStyles.FieldLabel, Colors.Label)
        Input(label, text, keyboard, enter, wrong = problem != null, secret, modifier)

        when {
            problem != null -> Problem(problem)
            hint != null -> Label(hint, TextStyles.FieldHint, Colors.Detail)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Input(
    label: String,
    text: TextFieldState,
    keyboard: KeyboardOptions,
    enter: () -> Unit,
    wrong: Boolean,
    secret: Boolean,
    modifier: Modifier,
) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val onScreen = LocalSoftwareKeyboardController.current
    val keyboardIsOpen by rememberUpdatedState(WindowInsets.isImeVisible)
    var typing by remember { mutableStateOf(false) }

    val look = modifier
        .onFocusChanged { if (!it.isFocused) typing = false }
        .onOk(unless = { keyboardIsOpen }) {
            typing = true
            onScreen?.show()
        }
        .fillMaxWidth()
        .height(36.dp)
        .drawBehind { box(focused, wrong) }
        .semantics { contentDescription = label }
    // The remote can pass by without opening the keyboard: only OK does
    val options = keyboard.copy(showKeyboardOnFocus = typing)
    val action = KeyboardActionHandler {
        onScreen?.hide()
        enter()
    }
    val style = TextStyles.FieldText.copy(color = Colors.Text)
    val cursor = SolidColor(Colors.Text)
    val inside = TextFieldDecorator { input ->
        Box(Modifier.padding(horizontal = 11.dp), Alignment.CenterStart) { input() }
    }

    when {
        secret -> BasicSecureTextField(
            text,
            look,
            keyboardOptions = options,
            onKeyboardAction = action,
            textStyle = style,
            cursorBrush = cursor,
            interactionSource = remote,
            decorator = inside,
        )
        else -> BasicTextField(
            text,
            look,
            keyboardOptions = options,
            onKeyboardAction = action,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = style,
            cursorBrush = cursor,
            interactionSource = remote,
            decorator = inside,
        )
    }
}

private fun DrawScope.box(focused: Boolean, wrong: Boolean) {
    val corner = 6.dp.toPx()
    val (line, color) = when {
        focused -> 1.5.dp to Colors.Focus
        wrong -> 1.5.dp to Colors.FieldError
        else -> .5.dp to Colors.FieldLine
    }

    drawRoundRect(if (focused || wrong) Colors.FieldInUse else Colors.Field, cornerRadius = CornerRadius(corner))
    inset(line.toPx() / 2) {
        drawRoundRect(color, cornerRadius = CornerRadius(corner - line.toPx() / 2), style = Stroke(line.toPx()))
    }
}

@Composable
private fun Problem(text: String) {
    Row(
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(5.dp),
        Alignment.CenterVertically,
    ) {
        Icon(Shared.drawable.ic_problem, Colors.Error)
        Label(text, TextStyles.FieldHint, Colors.Error)
    }
}

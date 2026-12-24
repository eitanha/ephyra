package ephyra.mobile.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

/** Tells what the user [typed], from the text that is there at first */
@Composable
fun WhenTyped(text: TextFieldState, typed: (String) -> Unit) {
    val latest by rememberUpdatedState(typed)

    LaunchedEffect(text) { snapshotFlow { text.text.toString() }.collect { latest(it) } }
}

/** Opens the keyboard for this field with the page. Not when the user comes back to it */
@Composable
fun Modifier.typeAtOnce(): Modifier {
    val field = remember { FocusRequester() }
    var opened by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!opened) field.requestFocus()
        opened = true
    }
    return focusRequester(field)
}

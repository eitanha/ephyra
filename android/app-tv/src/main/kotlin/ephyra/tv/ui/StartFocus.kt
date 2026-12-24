package ephyra.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Puts the remote on this element when it first shows, except when it should stay [elsewhere].
 *
 * Android may have brought it here already. Then it stays where it is: asking again for something that holds the focus moves it to
 * the nearest thing inside.
 */
@Composable
fun Modifier.startFocus(elsewhere: () -> Boolean = { false }): Modifier {
    val focus = remember { FocusRequester() }
    var here by remember { mutableStateOf(false) }

    LaunchedEffect(focus) {
        withFrameNanos { } // The page exists from the next frame
        if (!here && !elsewhere()) focus.requestFocus()
    }
    return focusRequester(focus).onFocusChanged { here = it.hasFocus }
}

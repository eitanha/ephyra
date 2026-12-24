package ephyra.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

/** Puts the remote on this element when it first shows, except when it should stay [elsewhere] */
@Composable
fun Modifier.startFocus(elsewhere: () -> Boolean = { false }): Modifier {
    val focus = remember { FocusRequester() }

    LaunchedEffect(focus) {
        withFrameNanos { } // The page exists from the next frame
        if (!elsewhere()) focus.requestFocus()
    }
    return focusRequester(focus)
}

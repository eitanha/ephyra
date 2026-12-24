package ephyra.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

/** Puts the remote on this element when the page opens */
@Composable
fun Modifier.startFocus(): Modifier {
    val focus = remember { FocusRequester() }

    LaunchedEffect(focus) {
        withFrameNanos { } // The page exists from the next frame
        focus.requestFocus()
    }
    return focusRequester(focus)
}

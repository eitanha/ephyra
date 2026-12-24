package ephyra.tv.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import ephyra.tv.ui.fade

/** Shows [content] over the page while it is [open], and has the remote for as long. Back closes it, and the remote is where it was */
@Composable
fun FadingPopup(open: Boolean, place: PopupPositionProvider, close: () -> Unit, content: @Composable () -> Unit) {
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = open
    if (!shown.currentState && !open) return

    Popup(place, close, PopupProperties(focusable = open)) {
        AnimatedVisibility(shown, enter = fadeIn(fade()), exit = fadeOut(fade())) { content() }
    }
}

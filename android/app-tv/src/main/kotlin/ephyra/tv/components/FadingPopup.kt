package ephyra.tv.components

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import ephyra.shared.ui.theme.fadeSpec

/**
 * Shows [content] over the page while it is [open], and has the remote for as long. Back closes it, and the remote is where it was.
 * It is a window of its own, so it hands the keys that play and pause to the page
 */
@Composable
fun FadingPopup(open: Boolean, place: PopupPositionProvider, close: () -> Unit, content: @Composable () -> Unit) {
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = open
    if (!shown.currentState && !open) return

    val page = LocalView.current
    val handsOn = Modifier.onPreviewKeyEvent {
        AndroidKeyEvent.isMediaSessionKey(it.nativeKeyEvent.keyCode) && page.dispatchKeyEvent(it.nativeKeyEvent)
    }

    Popup(place, close, PopupProperties(focusable = open)) {
        AnimatedVisibility(shown, handsOn, enter = fadeIn(fadeSpec()), exit = fadeOut(fadeSpec())) { content() }
    }
}

package ephyra.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/** The key in the middle of a remote. Some send the Enter of a keyboard for it */
val KeyEvent.isOk get() = key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter

/** Sent again while the key is down */
val KeyEvent.held get() = nativeKeyEvent.repeatCount > 0

/**
 * For an element that OK would do something else to. It gets none of the key, [unless] it should.
 *
 * As on a button, [press] comes when the key is let go. Otherwise what it opens gets the rest of the press.
 */
@Composable
fun Modifier.onOk(unless: () -> Boolean, press: () -> Unit): Modifier {
    var down by remember { mutableStateOf(false) }

    return onPreviewKeyEvent {
        if (!it.isOk || unless()) return@onPreviewKeyEvent false

        val isUp = it.type == KeyEventType.KeyUp
        if (isUp && down) press()
        down = !isUp
        true
    }
}

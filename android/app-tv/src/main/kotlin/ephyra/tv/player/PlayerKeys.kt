package ephyra.tv.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import ephyra.tv.ui.isOk

/** What the player needs to know of a [KeyEvent]. While a key is held, it comes again and [repeats] counts up */
data class KeyPress(val key: Key, val isDown: Boolean = true, val repeats: Int = 0) {
    constructor(event: KeyEvent) : this(event.key, event.type == KeyEventType.KeyDown, event.nativeKeyEvent.repeatCount)
}

/**
 * Every key comes here before what has the focus gets it. Returns whether it ends here. Until the film is [open] the keys of the
 * player do nothing: the player is at 0 then, and not where the film starts. [next] plays the next episode, if there is one.
 */
fun ControlsState.handle(press: KeyPress, open: Boolean, next: (() -> Unit)?): Boolean {
    if (press.isDown) use()
    if (press.key.presses && press.repeats > 0) return true // Otherwise Play, which has the focus by then, gets the rest of the press that paused

    val action = mediaKey(press, next) ?: (if (shown) null else firstKey(press.key)) ?: return false
    if (press.isDown && open) action()
    return true
}

/** The keys that say what they do, wherever the remote is */
private fun ControlsState.mediaKey(press: KeyPress, next: (() -> Unit)?): (() -> Unit)? = when (press.key) {
    Key.MediaPlayPause -> { { if (press.repeats == 0) playOrPause() } }
    Key.MediaPlay -> ::goOn
    Key.MediaPause -> ::pause
    Key.MediaRewind -> { { seek(-1, press.repeats) } }
    Key.MediaFastForward -> { { seek(1, press.repeats) } }
    Key.MediaNext -> next
    else -> null
}

/** What a key does without the controls. Null for keys that are not for the player, which go on to the system */
private fun ControlsState.firstKey(key: Key): (() -> Unit)? = when {
    key.presses -> { { if (offersSkip) skipIntro() else playOrPause() } }
    key == Key.DirectionLeft -> { { seek(-1) } }
    key == Key.DirectionRight -> { { seek(1) } }
    key == Key.DirectionUp || key == Key.DirectionDown -> ::show
    else -> null
}

/** All keys that press a button in Compose */
private val Key.presses get() = isOk || this == Key.Spacebar

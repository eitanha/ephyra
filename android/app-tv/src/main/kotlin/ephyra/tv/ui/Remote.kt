package ephyra.tv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.util.lerp

private val Arrows = setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown)

/** Moves on in another way when a held key is let go */
interface LetGo {
    fun letGo()
}

/** Knows whether an arrow key is held down, and how fast the remote repeats it */
class Remote {
    var held = false
        private set

    /** Whether any key has been pressed on the page */
    var used by mutableStateOf(false)
        private set

    /** The time between two repeats of a held key, in ms. Android's own is 50, but a TV can have another */
    var repeat = 50f
        private set
    private var last = 0L

    var page: LetGo? = null
    var row: LetGo? = null

    /** For onPreviewKeyEvent. Never handles the key itself */
    fun watch(event: KeyEvent): Boolean {
        used = used || event.type == KeyEventType.KeyDown // The key that opened the page is let go on it
        if (event.key !in Arrows) return false

        if (event.type == KeyEventType.KeyDown) down(event.nativeKeyEvent.repeatCount, event.nativeKeyEvent.eventTime) else up()
        return false
    }

    internal fun down(repeats: Int, time: Long) {
        held = repeats > 0
        val since = time - last
        last = time
        // The first repeat comes after a longer wait. A gap that is much too long is the TV being busy
        if (repeats > 1 && since in 20..200) repeat = lerp(repeat, since.toFloat(), .2f)
    }

    internal fun up() {
        if (!held) return

        held = false
        page?.letGo()
        row?.letGo()
    }
}

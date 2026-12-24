package ephyra.tv.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Which of the parts of a page the remote was in last, also while another page covers it. Coming back to them goes to that one.
 * For things that are always there, such as buttons. A list whose items change uses [Place].
 *
 * Not Compose's `focusRestorer`: that has a memory of its own, and after the focus was lost it went back to an older part.
 */
class Parts(private val saved: MutableIntState) {
    private val requesters = mutableMapOf<Int, FocusRequester>()

    /** The one the remote was in last, or is in */
    val last get() = saved.intValue

    /** For what holds the parts */
    fun Modifier.parts() = focusProperties { onEnter = { requesters[last]?.requestFocus() } }.focusGroup()

    /** For each of them */
    fun Modifier.part(index: Int) = focusRequester(requesters.getOrPut(index, ::FocusRequester))
        .onFocusChanged { if (it.hasFocus) saved.intValue = index }
}

/** The remote always comes in at [start], and not at the nearest one or at the last */
fun Modifier.entersAt(start: FocusRequester) = focusProperties { onEnter = { start.requestFocus() } }.focusGroup()

/** Goes to [to] with Down. While there is nothing in it, the remote goes to what is there */
fun Modifier.entersFromAbove(to: FocusRequester) = focusProperties {
    onEnter = { if (requestedFocusDirection == FocusDirection.Down) to.requestFocus() }
}.focusGroup()

/** Left and Right end at the ends of a row. Otherwise they would go on to whatever is there in another row */
fun Modifier.staysInRow() = focusProperties {
    onExit = {
        val sideways = requestedFocusDirection == FocusDirection.Left || requestedFocusDirection == FocusDirection.Right
        if (sideways) cancelFocusChange()
    }
}

/** [first] is the one to start in. When another one is, they start again */
@Composable
fun rememberParts(first: Int = 0): Parts {
    val saved = rememberSaveable(first) { mutableIntStateOf(first) }
    return remember(saved) { Parts(saved) }
}

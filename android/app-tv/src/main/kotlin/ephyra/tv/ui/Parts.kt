package ephyra.tv.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Which of the parts of a page the remote was in last, also while the page is closed. Coming back to them goes to that one.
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

/** [first] is the one to start in */
@Composable
fun rememberParts(first: Int = 0): Parts {
    val saved = rememberSaveable { mutableIntStateOf(first) }
    return remember { Parts(saved) }
}

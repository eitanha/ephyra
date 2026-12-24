package ephyra.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack

/**
 * The open screens, the one the user sees last, and the only way to change them. Two rules hold whatever a screen does:
 *
 * - Only the screen that the user sees changes something, so each change says which one it comes [from][change]. One that was left
 *   already can still get a second press, or be done with its work.
 * - No screen is open twice. Two that are equal share one state, so going from one to the other would show nothing.
 */
class OpenScreens(internal val list: MutableList<NavKey>) {
    val last get() = list.last()

    fun isOnly(screen: NavKey) = list.singleOrNull() == screen

    /** Back leads to [from] again. A screen that is open already comes back instead */
    fun open(from: NavKey, to: NavKey) = change(from) {
        if (to in this) goBackTo(to) else add(to)
    }

    /** Back leads to where it would have from [from]. This closes others too that go [with] it */
    fun replace(from: NavKey, by: NavKey, with: (NavKey) -> Boolean = { false }) = change(from) {
        removeAt(lastIndex)
        removeAll(with)
        if (by in this) goBackTo(by) else add(by)
    }

    /** The first one never closes */
    fun close(from: NavKey) = change(from) { if (size > 1) removeAt(lastIndex) }

    /** Closes all but the first one, and opens [to] on it */
    fun goToFirst(from: NavKey, to: NavKey?) = change(from) {
        goBackTo(first())
        if (to != null) add(to)
    }

    private fun change(from: NavKey, change: MutableList<NavKey>.() -> Unit) {
        if (from == last) list.change()
    }

    private fun MutableList<NavKey>.goBackTo(screen: NavKey) {
        while (last() != screen) removeAt(lastIndex)
    }
}

/** They stay open when Android stops the app. At first it is [start] */
@Composable
fun rememberOpenScreens(vararg start: NavKey): OpenScreens {
    val list = rememberNavBackStack(*start)
    return remember(list) { OpenScreens(list) }
}

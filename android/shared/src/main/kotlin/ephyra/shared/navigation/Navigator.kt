package ephyra.shared.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.runtime.serialization.NavKeySerializer
import kotlinx.serialization.Serializable

/** One time that a [destination] was opened. What its page remembers belongs to the [id], so it ends with the entry */
@Serializable
data class BackStackEntry(val id: Int, @Serializable(DestinationSerializer::class) val destination: NavKey) : NavKey

/** Any of the app's destinations */
internal object DestinationSerializer : NavKeySerializer<NavKey>()

/**
 * The back stack, whose last entry is the page the user sees, and the only way to change it. Three rules hold whatever a page does:
 *
 * - A page that is opened starts from its beginning, also when it was open before. Only Back returns to where the user was.
 * - Only the page that the user sees changes something, so each change says which one it comes from. One that was left already
 *   can still get a second press, or be done with its work.
 * - Opening the page that the user sees does nothing.
 */
class Navigator(private val backStack: MutableList<BackStackEntry>) {
    private var lastId = backStack.maxOf { it.id }

    /** To show and to test them. A page gets none of it */
    val entries: List<BackStackEntry> get() = backStack

    val current get() = entries.last().destination

    fun isOnly(destination: NavKey) = entries.singleOrNull()?.destination == destination

    /** Back leads to [from], where the user was in it, or to its beginning with [shouldResetFrom] */
    fun navigate(from: NavKey, to: NavKey, shouldResetFrom: Boolean = false) = change(from, to) {
        if (shouldResetFrom) this[lastIndex] = newEntry(from)
        add(newEntry(to))
    }

    /** Back leads to where it would have from [from] */
    fun replace(from: NavKey, to: NavKey) = change(from, to) { this[lastIndex] = newEntry(to) }

    /** Goes back to [to], where the user was in it, and closes what was opened after it. When it is not open, it replaces [from] */
    fun popTo(from: NavKey, to: NavKey) {
        if (entries.none { it.destination == to }) return replace(from, to)
        change(from, to) { while (last().destination != to) removeAt(lastIndex) }
    }

    /** Back leads to the first page. [to] can also be that one itself */
    fun navigateFromRoot(from: NavKey, to: NavKey) = change(from, to) {
        val root = if (to == first().destination) newEntry(to) else first()
        clear()
        add(root)
        if (to != root.destination) add(newEntry(to))
    }

    /** The first page never closes */
    fun goBack(from: NavKey) {
        if (from == current && entries.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    private fun change(from: NavKey, to: NavKey, change: MutableList<BackStackEntry>.() -> Unit) {
        if (from == current && to != from) backStack.change()
    }

    private fun newEntry(destination: NavKey) = BackStackEntry(++lastId, destination)
}

/** Its back stack stays when Android stops the app. At first it has the [start] */
@Composable
fun rememberNavigator(vararg start: NavKey): Navigator {
    val backStack = rememberSerializable(serializer = NavBackStackSerializer(BackStackEntry.serializer())) { NavBackStack(*initialEntries(*start)) }
    return remember(backStack) { Navigator(backStack) }
}

fun initialEntries(vararg destinations: NavKey) = Array(destinations.size) { BackStackEntry(it, destinations[it]) }

package ephyra.shared.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.runtime.serialization.NavKeySerializer
import kotlinx.serialization.Serializable

/** One time that a screen was opened. What the screen remembers belongs to its [number], so it ends with the visit */
@Serializable
data class Visit(val number: Int, @Serializable(AnyScreen::class) val screen: NavKey) : NavKey

/** Any of the app's destinations */
internal object AnyScreen : NavKeySerializer<NavKey>()

/**
 * The open screens, the one the user sees last, and the only way to change them. Three rules hold whatever a screen does:
 *
 * - A screen that is opened starts from its beginning, also when it was open before. Only Back returns to where the user was.
 * - Only the screen that the user sees changes something, so each change says which one it comes from. One that was left already
 *   can still get a second press, or be done with its work.
 * - Opening the screen that the user sees does nothing.
 */
class OpenScreens(private val visits: MutableList<Visit>) {
    private var newest = visits.maxOf { it.number }

    /** To show and to test them. A screen gets none of it */
    val list: List<Visit> get() = visits

    val last get() = list.last().screen

    fun isOnly(screen: NavKey) = list.singleOrNull()?.screen == screen

    /** Back leads to [from], where the user was in it, or to its beginning when it [startsAgain] */
    fun open(from: NavKey, to: NavKey, startsAgain: Boolean = false) = change(from, to) {
        if (startsAgain) this[lastIndex] = visit(from)
        add(visit(to))
    }

    /** Back leads to where it would have from [from] */
    fun replace(from: NavKey, by: NavKey) = change(from, by) { this[lastIndex] = visit(by) }

    /** Goes back to [to], where the user was in it, and closes what was opened after it. When it is not open, it replaces [from] */
    fun returnTo(from: NavKey, to: NavKey) {
        if (list.none { it.screen == to }) return replace(from, by = to)
        change(from, to) { while (last().screen != to) removeAt(lastIndex) }
    }

    /** Back leads to the first one. [to] can also be that one itself */
    fun openOnFirst(from: NavKey, to: NavKey) = change(from, to) {
        val first = if (to == first().screen) visit(to) else first()
        clear()
        add(first)
        if (to != first.screen) add(visit(to))
    }

    /** The first one never closes */
    fun close(from: NavKey) {
        if (from == last && list.size > 1) visits.removeAt(visits.lastIndex)
    }

    private fun change(from: NavKey, to: NavKey, change: MutableList<Visit>.() -> Unit) {
        if (from == last && to != from) visits.change()
    }

    private fun visit(screen: NavKey) = Visit(++newest, screen)
}

/** They stay open when Android stops the app. At first it is [start] */
@Composable
fun rememberOpenScreens(vararg start: NavKey): OpenScreens {
    val list = rememberSerializable(serializer = NavBackStackSerializer(Visit.serializer())) { NavBackStack(*firstVisits(*start)) }
    return remember(list) { OpenScreens(list) }
}

/** What is open at first */
fun firstVisits(vararg screens: NavKey) = Array(screens.size) { Visit(it, screens[it]) }

package ephyra.tv.ui

import androidx.compose.ui.util.lerp

/** How much each card of a list shows that the remote is on it, from 0 to 1. Not a state: the list gives it to what draws a card */
class Looks {
    private class Look(val index: Int, var shown: Float)

    private var looks = emptyList<Look>()

    operator fun get(index: Int) = looks.firstOrNull { it.index == index }?.shown ?: 0f

    /** Only [index] has the remote, or none */
    fun jump(index: Int?) {
        looks = listOfNotNull(index?.let { Look(it, 1f) })
    }

    /**
     * For [Motion.move]: the look goes over to [index], or away from all when the list is not [focused]. When it is [quick], at
     * once: while a key is held, the next one comes before it could move.
     */
    fun change(index: Int, focused: Boolean, quick: Boolean): (Float) -> Unit {
        if (looks.none { it.index == index }) looks += Look(index, 0f)
        val from = looks.map { it to it.shown }

        return { progress ->
            for ((look, before) in from) {
                val goal = if (focused && look.index == index) 1f else 0f
                look.shown = if (quick) goal else lerp(before, goal, progress)
            }
            looks = looks.filter { it.shown > 0f || it.index == index }
        }
    }
}

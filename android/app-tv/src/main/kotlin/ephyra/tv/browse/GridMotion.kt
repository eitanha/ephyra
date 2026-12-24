package ephyra.tv.browse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.util.lerp
import ephyra.tv.ui.LetGo
import ephyra.tv.ui.Motion
import ephyra.tv.ui.Remote
import kotlinx.coroutines.CoroutineScope

/** Moves the remote through the grid, and the grid under the line with the remote */
class GridMotion(scope: CoroutineScope, private val remote: Remote, private val sizes: GridSizes) : LetGo {
    /** How much a poster shows that the remote is on it, from 0 to 1 */
    private data class Look(val index: Int, val shown: Float)

    private val motion = Motion("grid", scope, remote)
    private var focused = false
    private var looks by mutableStateOf(emptyList<Look>())

    /** Where the user wants to be, also while a line is too short for it */
    private var column = 0

    var plan by mutableStateOf(GridPlan(emptyList(), sizes))
        private set
    var selected by mutableIntStateOf(0)
        private set

    /** How far the grid has moved up, in pixels. Read only while drawing */
    val scroll get() = motion.place
    val line get() = plan.lineOf(selected)

    init {
        remote.page = this
    }

    fun look(index: Int) = looks.firstOrNull { it.index == index }?.shown ?: 0f

    /** The grid is another now, and the remote is at [selected] of it. When it only got longer, it moves on */
    fun show(plan: GridPlan, selected: Int) {
        val same = selected == this.selected && this.plan.lines.isNotEmpty()
        this.plan = plan
        if (same) return start()

        this.selected = selected
        looks = if (focused) listOf(Look(selected, 1f)) else emptyList()
        column = selected - plan.lines[line].first
        motion.jump(plan.scroll(line))
    }

    /** To the poster beside it. The ends of a line are ends */
    fun step(by: Int) {
        val line = plan.lines[line]
        if (selected + by !in line.first..line.first + line.items.lastIndex) return

        column = selected + by - line.first
        select(selected + by)
    }

    /** One line up or down. False when there is none */
    fun change(by: Int): Boolean {
        val to = plan.lines.getOrNull(line + by) ?: return false
        select(to.first + column.coerceAtMost(to.items.lastIndex))
        return true
    }

    fun enter() {
        focused = true
        start()
    }

    fun leave() {
        focused = false
        start()
    }

    override fun letGo() = start()

    private fun select(index: Int) {
        selected = index
        start()
    }

    private fun start() {
        val to = plan.scroll(line)
        val spec = when {
            remote.held && to != motion.place && plan.movesOn(line) -> motion.steady(to, sizes.step)
            remote.held || motion.place != to && motion.isMoving -> motion.slowDown(to)
            else -> motion.once()
        }
        motion.move(to, spec, change(selected, quick = remote.held))
    }

    /** The look goes over to [card]. When it is [quick], at once: the next one comes before it could move */
    private fun change(card: Int, quick: Boolean): (Float) -> Unit {
        val from = if (looks.any { it.index == card }) looks else looks + Look(card, 0f)

        return { progress ->
            looks = from.mapNotNull { look ->
                val goal = if (focused && look.index == card) 1f else 0f
                val shown = if (quick) goal else lerp(look.shown, goal, progress)
                look.copy(shown = shown).takeIf { it.shown > 0f }
            }
        }
    }
}

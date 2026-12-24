package ephyra.tv.browse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ephyra.tv.ui.LetGo
import ephyra.tv.ui.Looks
import ephyra.tv.ui.Motion
import ephyra.tv.ui.Remote
import kotlinx.coroutines.CoroutineScope

/** Moves the remote through the grid, and the grid under the line with the remote. [moved] is called in every frame of it */
class GridMotion(
    scope: CoroutineScope,
    private val remote: Remote,
    private val sizes: GridSizes,
    private val moved: () -> Unit,
) : LetGo {
    private val motion = Motion("grid", scope, remote)
    private var focused = false
    private val looks = Looks()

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

    fun look(index: Int) = looks[index]

    /** The grid is another now, and the remote is at [selected] of it. When it only got longer, it moves on */
    fun show(plan: GridPlan, selected: Int) {
        val same = selected == this.selected && this.plan.lines.isNotEmpty()
        this.plan = plan
        if (same) {
            moved()
            return start()
        }

        this.selected = selected
        looks.jump(selected.takeIf { focused })
        column = selected - plan.lines[line].first
        motion.jump(plan.scroll(line))
        moved()
    }

    /** To the poster beside it. False when there is none, since the ends of a line are ends */
    fun step(by: Int): Boolean {
        val line = plan.lines.getOrNull(line) ?: return false
        if (selected + by !in line.first..line.first + line.items.lastIndex) return false

        column = selected + by - line.first
        select(selected + by)
        return true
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
        val change = looks.change(selected, focused, quick = remote.held)
        motion.move(to, spec, each = { progress ->
            change(progress)
            moved()
        })
    }
}

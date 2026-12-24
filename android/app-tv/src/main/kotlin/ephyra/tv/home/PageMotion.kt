package ephyra.tv.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import ephyra.tv.ui.LetGo
import ephyra.tv.ui.Motion
import ephyra.tv.ui.Remote
import kotlinx.coroutines.CoroutineScope

/** Moves Home between its first screen, which is 0, and the rows under it, from 1 on. One of them takes [step] pixels of movement */
class PageMotion(scope: CoroutineScope, private val remote: Remote, private val step: Int) : LetGo {
    private val motion = Motion("page", scope, remote)
    private var rows = 0

    var selected by mutableIntStateOf(0)
        private set

    /** Where Home is now. 1.5 is halfway from the first row to the second */
    val at get() = motion.place / step.toFloat()

    /** The rows are others now, and Home is at [selected] of them */
    fun show(rows: Int, selected: Int) {
        this.rows = rows
        if (selected == this.selected) return

        this.selected = selected
        motion.jump(selected * step)
    }

    fun select(index: Int) {
        if (index == selected) return
        selected = index

        val to = index * step
        motion.move(
            to,
            when {
                !remote.held -> motion.once()
                index in 1 until rows -> motion.steady(to, step)
                else -> motion.slowDown(to)
            },
        )
    }

    override fun letGo() {
        val to = selected * step
        if (motion.place != to) motion.move(to, motion.slowDown(to))
    }
}

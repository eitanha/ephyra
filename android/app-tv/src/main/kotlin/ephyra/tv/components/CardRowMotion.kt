package ephyra.tv.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import ephyra.tv.ui.LetGo
import ephyra.tv.ui.Looks
import ephyra.tv.ui.Motion
import ephyra.tv.ui.Remote
import kotlinx.coroutines.CoroutineScope

/** In pixels. The row is [width] wide, with [margin] free at both ends */
class CardRowSizes(density: Density, look: CardLook, private val width: Int, margin: Dp) {
    private val card = with(density) { look.width.roundToPx() }
    private val edge = with(density) { margin.roundToPx() }
    private val gap = with(density) { look.gap.roundToPx() }
    val step = card + gap

    /** One more than can be on the screen at once */
    val layers = (width + card) / step + 2

    /** Where a card is when the row has moved this far */
    fun left(index: Int, scroll: Int) = edge + index * step - scroll

    /** The first card that is not gone */
    fun firstShown(scroll: Int) = (Math.floorDiv(scroll - edge - card, step) + 1).coerceAtLeast(0)

    fun furthest(count: Int) = (count * step - gap - (width - 2 * edge)).coerceAtLeast(0)
}

/**
 * Moves the remote along a row of cards. The card with the remote stays at the left, and the row slides under it. At its end the
 * row stops, and the remote goes on to the last card. [moved] is called in every frame of it.
 */
class CardRowMotion(
    scope: CoroutineScope,
    private val remote: Remote,
    private val sizes: CardRowSizes,
    private val moved: () -> Unit,
) : LetGo {
    private val motion = Motion("row", scope, remote)
    private val looks = Looks()
    private var count = 0
    private var focused = false

    var selected by mutableIntStateOf(0)
        private set
    val scroll get() = motion.place

    fun look(index: Int) = looks[index]

    /** The row has [count] cards now, and is at [selected] of them */
    fun show(count: Int, selected: Int) {
        this.count = count
        this.selected = selected
        looks.jump(selected.takeIf { focused })
        motion.jump(place(selected))
        moved()
    }

    /** The ends of the row are ends */
    fun step(by: Int) {
        if (selected + by !in 0 until count) return
        selected += by
        start()
    }

    fun enter() {
        if (focused) return
        focused = true
        remote.row = this
        start()
    }

    fun leave() {
        if (!focused) return
        focused = false
        if (remote.row === this) remote.row = null
        start()
    }

    override fun letGo() = start()

    private fun place(index: Int) = (index * sizes.step).coerceAtMost(sizes.furthest(count))

    private fun start() {
        val to = place(selected)
        val spec = when {
            remote.held && to != motion.place && to in 1 until sizes.furthest(count) -> motion.steady(to, sizes.step)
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

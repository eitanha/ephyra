package ephyra.tv.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import ephyra.tv.ui.LetGo
import ephyra.tv.ui.Motion
import ephyra.tv.ui.Remote
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope

val CardWidth = 96.dp
val CardHeight = 144.dp
private val CardGap = 12.dp

/** How much wider the selected card is, so that it shows its whole backdrop */
val CardGrowth = 160.dp

/** In pixels, for cards that are [scale] times as big as on the first screen. [margin] is the space at both ends of the row, [width] all of the row */
class RowSizes(density: Density, val scale: Float, val width: Int) {
    val card = with(density) { (CardWidth * scale).roundToPx() }
    val gap = with(density) { CardGap.roundToPx() }
    val growth = with(density) { (CardGrowth * scale).roundToPx() }
    val margin = with(density) { 48.dp.roundToPx() }
    val step = card + gap
}

/**
 * Moves a row of Home cards. The selected card opens at the left and the row slides under it. When the row has no more cards
 * to bring in, it stops and the selection moves right instead.
 *
 * While a key is held the cards stay narrow, because the next one comes before a card could open. The one it stops at opens.
 *
 * It moves at the size of the current row, [sizes]. A row that is not the current one is drawn at [small], and between the two
 * while it changes: that is what grown means, from 0 to 1.
 */
class RowMotion(
    scope: CoroutineScope,
    private val remote: Remote,
    val sizes: RowSizes,
    val small: RowSizes,
) : LetGo {
    /** How a card looks right now, from 0 to 1. Setting the same looks again does not draw the row again */
    private data class Look(val index: Int, val open: Float, val ring: Float)

    private val motion = Motion("row", scope, remote)
    private var count = 0
    private var focused = false
    private var held = false
    private var looks by mutableStateOf(emptyList<Look>())
    private var textLeft by mutableFloatStateOf(0f)

    var selected by mutableIntStateOf(0)
        private set

    /** How visible the text under the selected card is. It is not there while a key is held, like the open card */
    var textShown by mutableFloatStateOf(0f)
        private set

    /** The row has [count] cards now, and is at [selected] of them */
    fun show(count: Int, selected: Int) {
        this.count = count
        this.selected = selected
        looks = if (focused) listOf(Look(selected, 1f, 1f)) else emptyList()
        textLeft = textPlace(selected, focused)
        textShown = if (focused) 1f else 0f
        motion.jump(place(selected, focused))
    }

    fun open(index: Int) = looks.firstOrNull { it.index == index }?.open ?: 0f
    fun ring(index: Int) = looks.firstOrNull { it.index == index }?.ring ?: 0f

    /** Where the card is on the screen. Each open card before it pushes it to the right */
    fun left(index: Int, grown: Float): Float {
        var left = sizes.margin + index * sizes.step - motion.place
        for (look in looks) if (look.index < index) left += growth(look.open)
        return if (grown == 1f) left.toFloat() else lerp(smallLeft(index), left.toFloat(), grown)
    }

    /** How wide the card is on the screen */
    fun width(index: Int, grown: Float) =
        lerp(small.card.toFloat(), (sizes.card + growth(open(index))).toFloat(), grown)

    /** Where the text under the selected card is on the screen */
    fun textLeft(grown: Float) = lerp(smallLeft(selected), textLeft, grown)

    /** The cards that can be on the screen while the row is somewhere between small and current */
    fun visible(grown: Float): IntRange {
        if (grown == 1f) return visibleCurrent()
        val (current, small) = visibleCurrent() to visibleSmall()
        return minOf(current.first, small.first)..maxOf(current.last, small.last)
    }

    /** The first can be the one before it, when that one is open */
    fun visibleCurrent() = visible(sizes, motion.place, before = sizes.growth)
    fun visibleSmall() = visible(small, smallScroll(), before = 0)

    private fun visible(sizes: RowSizes, scroll: Int, before: Int): IntRange {
        if (count == 0) return IntRange.EMPTY
        val start = scroll - sizes.margin
        val first = ((start - before) / sizes.step).coerceIn(0, count - 1)
        val last = ((start + sizes.width) / sizes.step).coerceIn(0, count - 1)
        return first..last
    }

    private fun growth(open: Float) = (sizes.growth * open).roundToInt()
    private fun smallLeft(index: Int) = (small.margin + index * small.step - smallScroll()).toFloat()

    /** The same cards at the left, as far as the small row goes */
    private fun smallScroll() =
        (motion.place.toLong() * small.step / sizes.step).toInt().coerceAtMost(furthest(open = false, small))

    /** Moves the selection. False when there is no card there */
    fun step(by: Int): Boolean {
        if (selected + by !in 0 until count) return false
        selected += by
        start(open = !remote.held)
        return true
    }

    fun enter() {
        if (focused || count == 0) return
        focused = true
        remote.row = this
        start(open = !remote.held)
    }

    fun leave() {
        if (!focused) return
        focused = false
        if (remote.row === this) remote.row = null
        // While a key is held the card had no time to open, so there is nothing to close
        if (textShown == 0f && looks.all { it.open == 0f }) looks = emptyList() else start(open = false)
    }

    override fun letGo() = start(open = true)

    private fun furthest(open: Boolean, sizes: RowSizes = this.sizes): Int {
        val all = count * sizes.step - sizes.gap + if (open) sizes.growth else 0
        return (all - (sizes.width - 2 * sizes.margin)).coerceAtLeast(0)
    }

    private fun place(index: Int, open: Boolean) = (index * sizes.step).coerceIn(0, furthest(open))
    private fun textPlace(index: Int, open: Boolean) = (sizes.margin + index * sizes.step - place(index, open)).toFloat()

    private fun start(open: Boolean) {
        val card = selected
        val opens = focused && open
        val wasHeld = held
        held = focused && !open

        val to = place(card, open)
        val spec = when {
            held && to in 1 until furthest(open) -> motion.steady(to, sizes.step)
            held || wasHeld -> motion.slowDown(to)
            else -> motion.once()
        }
        motion.move(to, spec, change(card, opens, quick = held)) {
            if (focused && !open) start(open = true) // Still held, but there is nowhere further to go
        }
    }

    /** What happens to the cards and the text on the way: [card] opens or not, and all others close. [quick] moves the ring at once */
    private fun change(card: Int, opens: Boolean, quick: Boolean): (Float) -> Unit {
        val from = if (looks.any { it.index == card }) looks else looks + Look(card, 0f, 0f)
        val fromLeft = textLeft
        val fromShown = textShown

        return { progress ->
            textLeft = lerp(fromLeft, textPlace(card, opens), progress)
            textShown = lerp(fromShown, if (opens) 1f else 0f, progress)
            looks = from
                .map { it.towards(selected = focused && it.index == card, opens, progress, quick) }
                .filter { it.index == card || it.open > 0f || it.ring > 0f }
        }
    }

    private fun Look.towards(selected: Boolean, opens: Boolean, progress: Float, quick: Boolean): Look {
        val ringed = if (selected) 1f else 0f
        return Look(
            index,
            open = lerp(open, if (selected && opens) 1f else 0f, progress),
            ring = if (quick) ringed else lerp(ring, ringed, progress),
        )
    }
}

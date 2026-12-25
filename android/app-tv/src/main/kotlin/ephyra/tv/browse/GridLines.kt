package ephyra.tv.browse

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ephyra.core.Item

const val COLUMNS = 7

/** Where the first line is, under the header */
val GridTop = 114.dp

/** Where the line with the remote is, when it is not the first */
val GridLanding = 69.dp

val HeadingHeight = 33.dp

/** A poster and its texts */
val LineHeight = 198.dp

/** From one line to the next */
val LineStep = 224.dp

/** Some posters next to each other. [first] is the number of the first one, and [heading] is over them when they start a new part */
data class GridLine(val heading: String?, val first: Int, val items: List<Item>)

/** A new heading starts a new line */
fun gridLines(items: List<Item>, heading: (Item) -> String?): List<GridLine> = buildList {
    var from = 0
    var last: String? = null

    while (from < items.size) {
        val current = heading(items[from])
        var to = from + 1
        while (to < items.size && to - from < COLUMNS && heading(items[to]) == current) to++

        add(GridLine(current.takeIf { it != last }, from, items.subList(from, to)))
        last = current
        from = to
    }
}

/** In pixels. The line with the remote is at [landing], except for the first one, which is at [top], under the header */
class GridSizes(density: Density, val height: Int) {
    val top = with(density) { GridTop.roundToPx() }
    val landing = with(density) { GridLanding.roundToPx() }
    val line = with(density) { LineHeight.roundToPx() }
    val step = with(density) { LineStep.roundToPx() }
    val heading = with(density) { HeadingHeight.roundToPx() }
    val bottom = with(density) { 24.dp.roundToPx() }
}

/** Where each line is in the whole grid */
class GridPlan(val lines: List<GridLine>, private val sizes: GridSizes) {
    private val tops = IntArray(lines.size)
    private val furthest: Int

    init {
        var top = sizes.top
        lines.forEachIndexed { number, line ->
            tops[number] = top
            top += sizes.step + heightOfHeading(line)
        }
        furthest = (top - (sizes.step - sizes.line) + sizes.bottom - sizes.height).coerceAtLeast(0)
    }

    /** The lines whose posters are on the screen before the remote moves */
    val atStart = lines.filterIndexed { number, line -> tops[number] + heightOfHeading(line) < sizes.height }

    fun top(line: Int) = tops[line]

    /** How far the grid has moved up when the remote is on this line */
    fun scroll(line: Int) = if (line <= 0) 0 else (tops[line] - sizes.landing).coerceIn(0, furthest)

    /** Whether the grid still moves on after this line */
    fun movesOn(line: Int) = line in 1 until lines.lastIndex && scroll(line) < furthest

    /** The line of a poster */
    fun lineOf(index: Int) = lines.binarySearchBy(index) { it.first }.let { if (it >= 0) it else (-it - 2).coerceAtLeast(0) }

    /** The first line that is not gone, when the grid has moved up this far */
    fun firstShown(scroll: Int): Int {
        val gone = scroll + sizes.landing - sizes.step
        val at = tops.binarySearch(gone)
        return if (at >= 0) at + 1 else -at - 1
    }

    private fun heightOfHeading(line: GridLine) = if (line.heading == null) 0 else sizes.heading
}

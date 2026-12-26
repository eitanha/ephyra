package ephyra.tv.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.home.HomeRow
import ephyra.tv.ui.Places

/** The place of the first screen, among the names of the rows */
private const val FIRST_SCREEN = ""

/** The rows of Home, and which of them is the current one. On the first screen none is, and the first of them looks in at the bottom */
class RowsState(
    private val places: Places,
    private val texts: HomeTexts,
    private val tools: RowTools,
    step: Int,
) {
    private val place = places["rows of Home"]
    private var shown = emptyList<HomeRow>()
    private var remoteIsHere = false

    val page = PageMotion(tools.scope, tools.remote, step).also { tools.remote.page = it }

    var rows by mutableStateOf(emptyList<RowState>())
        private set

    val current get() = row(page.selected)

    /** The rows count from 1, because 0 is the first screen */
    fun row(number: Int) = rows.getOrNull(number - 1)

    /** Rows that were there before keep their place and their pictures */
    fun show(new: List<HomeRow>) {
        if (new == shown) return

        shown = new
        val before = current
        val known = rows.associateBy { it.name }
        rows = new.mapIndexed { index, row ->
            val name = texts.row(row.type)
            val aside = if (index == 0) Aside.Peeking else Aside.Next
            val state = known[name]?.takeIf { it.aside == aside }
                ?: RowState(name, row.type == HomeRowType.ContinueWatching, aside, places[name], tools)
            state.also { it.show(row) }
        }
        page.show(rows.size, place.startIn(listOf(FIRST_SCREEN) + rows.map { it.name }))
        if (remoteIsHere && current !== before) {
            before?.motion?.leave()
            enter()
        }
    }

    /** The remote came in, from above */
    fun enter() {
        remoteIsHere = true
        select(page.selected.coerceAtLeast(1))
        current?.motion?.enter()
    }

    fun leave() {
        remoteIsHere = false
        rows.forEach { it.motion.leave() }
    }

    fun toFirstScreen() = select(0)

    /** One row up or down, if there is one */
    fun change(by: Int) {
        if (row(page.selected + by) == null) return

        current?.motion?.leave()
        select(page.selected + by)
        current?.motion?.enter()
    }

    private fun select(number: Int) {
        page.select(number)
        place.set(row(number)?.name ?: FIRST_SCREEN, number)
    }

    /** Has the cards near the screen ready, for as long as Home is open */
    suspend fun keepReady() = snapshotFlow(::wanted).collect { wanted ->
        val near = wanted.map { it.row }
        for (row in rows) if (row !in near) row.drop()
        for ((row, _, cards) in wanted) row.prepare(cards)
    }

    /** [parts] is only there to notice when the row gets other ones */
    private data class Wanted(val row: RowState, val parts: RowParts, val cards: IntRange)

    /** The row above the current one, also while it still leaves, and the two after it */
    private fun wanted(): List<Wanted> {
        val selected = page.selected
        val above = minOf(page.at.toInt(), selected - 1)

        return (above..selected + 2).mapNotNull { number ->
            val row = row(number) ?: return@mapNotNull null
            val cards = when (number) {
                selected -> row.ahead()
                selected + 1 -> row.motion.visibleSmall()
                else -> row.motion.visibleCurrent() // As many as it shows first when it comes in
            }
            Wanted(row, row.parts, cards)
        }
    }
}

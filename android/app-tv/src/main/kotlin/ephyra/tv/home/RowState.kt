package ephyra.tv.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.home.HomeRow
import ephyra.shared.ui.theme.Colors
import ephyra.tv.ui.Place
import ephyra.tv.ui.Remote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** How big the cards are in the current row, compared with the first screen */
const val CurrentScale = 1.3125f

/** How a row looks while it is not the current one: its cards, compared with the first screen, and its title, compared with the current row */
enum class Aside(val scale: Float, val titleScale: Float, val cardsTop: Dp, val color: Color) {
    /** The first row, which looks in at the bottom of the first screen */
    Peeking(1f, 1f, 25.dp, Colors.Text),

    /** The one after the current row */
    Next(.8958333f, 24f / 28f, 23.dp, Colors.Secondary),
}

/** What every row needs. [width] is the screen's, in pixels */
class RowTools(val scope: CoroutineScope, val remote: Remote, val studio: Studio, private val density: Density, private val width: Int) {
    fun sizes(scale: Float) = RowSizes(density, scale, width)
}

/**
 * One row of Home: what is in it, where it is, and what its cards have ready. It stays the same while its items change.
 * [withProgress] shows on the cards how far each item is.
 */
class RowState(
    val name: String,
    val withProgress: Boolean,
    val aside: Aside,
    private val place: Place,
    private val tools: RowTools,
) {
    val motion = RowMotion(tools.scope, tools.remote, tools.sizes(CurrentScale), tools.sizes(aside.scale))

    private var row by mutableStateOf<HomeRow?>(null)
    private var cards by mutableStateOf(emptyList<RowCard>())
    var parts by mutableStateOf(parts(emptyList()))
        private set
    var title by mutableStateOf<TextPicture?>(null)
        private set

    val selected: RowCard? get() = cards.getOrNull(motion.selected)

    fun show(row: HomeRow) {
        if (row == this.row) return

        this.row = row
        cards = row.items.zip(row.titles, RowCard::Of) + if (row.hasMore) listOf(RowCard.SeeAll) else emptyList()
        parts = parts(cards, before = parts)
        motion.show(cards.size, place.startIn(cards.map { it.key }))
    }

    /** Does what the selected card is for */
    fun press(open: (Item) -> Unit, seeAll: (HomeRowType) -> Unit) {
        when (val card = selected) {
            is RowCard.Of -> open(card.item)
            RowCard.SeeAll -> row?.let { seeAll(it.type) }
            null -> Unit
        }
    }

    fun step(by: Int) {
        if (motion.step(by)) place.set(cards[motion.selected].key, motion.selected)
    }

    /** The cards on the screen, one before them and three after, because the remote is here */
    fun ahead() = motion.visibleCurrent().let { visible ->
        (visible.first - 1).coerceAtLeast(0)..(visible.last + 3).coerceAtMost(cards.lastIndex)
    }

    fun prepare(cards: IntRange) {
        parts.prepare(cards)
        if (title == null) tools.scope.launch { title = tools.studio.rowTitle(name) }
    }

    fun drop() = parts.prepare(IntRange.EMPTY)

    /** Its cards, with nothing ready */
    fun withoutParts() = parts(cards)

    private val RowCard.key get() = if (this is RowCard.Of) item.id else "see all"

    private fun parts(cards: List<RowCard>, before: RowParts? = null) = RowParts(cards, withProgress, tools.studio, tools.scope, before)
}

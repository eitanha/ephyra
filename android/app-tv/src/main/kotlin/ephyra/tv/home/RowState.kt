package ephyra.tv.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ephyra.core.Item
import ephyra.shared.home.HomeRow
import ephyra.shared.home.RowTitle
import ephyra.tv.ui.Place
import ephyra.tv.ui.Remote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What every row needs. Rows are [current] while the remote is in them, and [small] when they are the next one */
class RowTools(
    val scope: CoroutineScope,
    val remote: Remote,
    val studio: Studio,
    val current: RowSizes,
    val small: RowSizes = current,
)

/** One row of Home: what is in it, where it is, and what its cards have ready. It stays the same while its items change */
class RowState(
    val name: String,
    private val style: CardStyle,
    private val place: Place,
    private val tools: RowTools,
) {
    val motion = RowMotion(tools.scope, tools.remote, tools.current, tools.small)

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
        cards = row.items.map(RowCard::Of) + if (row.hasMore) listOf(RowCard.SeeAll) else emptyList()
        parts = parts(cards, before = parts)
        motion.show(cards.size, place.startIn(cards.map { it.key }))
    }

    /** Does what the selected card is for */
    fun press(open: (Item) -> Unit, seeAll: (RowTitle) -> Unit) {
        when (val card = selected) {
            is RowCard.Of -> open(card.item)
            RowCard.SeeAll -> row?.let { seeAll(it.title) }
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
        if (title == null) tools.scope.launch { title = tools.studio.title(name) }
    }

    fun drop() = parts.prepare(IntRange.EMPTY)

    /** Its cards, with nothing ready */
    fun withoutParts() = parts(cards)

    private val RowCard.key get() = if (this is RowCard.Of) item.id else "see all"

    private fun parts(cards: List<RowCard>, before: RowParts? = null) = RowParts(cards, style, tools.studio, tools.scope, before)
}

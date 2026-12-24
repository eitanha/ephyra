package ephyra.tv.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ephyra.core.Item
import ephyra.tv.ui.Place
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

    var items by mutableStateOf(emptyList<Item>())
        private set
    var parts by mutableStateOf(parts(emptyList()))
        private set
    var title by mutableStateOf<TextPicture?>(null)
        private set

    val selected: Item? get() = items.getOrNull(motion.selected)

    fun show(items: List<Item>) {
        if (items == this.items) return

        this.items = items
        parts = parts(items, before = parts)
        motion.show(items.size, place.startIn(items.map(Item::id)).index)
    }

    fun step(by: Int) {
        if (motion.step(by)) place.set(items[motion.selected].id, motion.selected)
    }

    /** The cards on the screen, one before them and three after, because the remote is here */
    fun ahead() = motion.visibleCurrent().let { cards ->
        (cards.first - 1).coerceAtLeast(0)..(cards.last + 3).coerceAtMost(items.lastIndex)
    }

    fun prepare(cards: IntRange) {
        parts.prepare(cards)
        if (title == null) tools.scope.launch { title = tools.studio.title(name) }
    }

    fun drop() = parts.prepare(IntRange.EMPTY)

    /** Its cards, with nothing ready */
    fun withoutParts() = parts(items)

    private fun parts(items: List<Item>, before: RowParts? = null) = RowParts(items, style, tools.studio, tools.scope, before)
}

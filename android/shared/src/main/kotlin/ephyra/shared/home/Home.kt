package ephyra.shared.home

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Sort

/** What Home shows. It opens with [featured], and the [rows] are below it. None of them is empty */
data class Home(val featured: Featured?, val rows: List<HomeRow>)

/** What Home opens with. For an episode, [about] is its series and [play] is the episode. Otherwise they are the same */
data class Featured(val about: Item, val play: Item)

/**
 * [about] has what each of the [items] belongs to: its series for an episode, and otherwise the item itself. [hasMore] when a page
 * of its own shows more than these.
 */
data class HomeRow(val title: RowTitle, val items: List<Item>, val about: List<Item> = items, val hasMore: Boolean = false)

/** What a row is called. The app puts it into words */
sealed interface RowTitle {
    data object ContinueWatching : RowTitle
    data class Added(override val kind: Kind) : OfKind
    data class Genre(val name: String, override val kind: Kind) : OfKind

    /** A row with the newest items of one kind */
    sealed interface OfKind : RowTitle {
        val kind: Kind
    }
}

/** What such a row shows the start of */
fun RowTitle.OfKind.filter() = Filter(kinds = listOf(kind), genre = (this as? RowTitle.Genre)?.name, sort = Sort.ADDED)

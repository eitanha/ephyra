package ephyra.shared.features.home

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.shared.features.HomeRowType

/** What Home shows. It opens with [featured], and the [rows] are below it. None of them is empty */
data class Home(val featured: Featured?, val rows: List<HomeRow>)

/** What Home opens with. For an episode, [title] is its series and [playItem] is the episode. Otherwise they are the same */
data class Featured(val title: Item, val playItem: Item)

/**
 * [titles] has what each of the [items] belongs to: its series for an episode, and otherwise the item itself. [hasMore] when a page
 * of its own shows more than these.
 */
data class HomeRow(val type: HomeRowType, val items: List<Item>, val titles: List<Item> = items, val hasMore: Boolean = false)

package ephyra.shared.home

import ephyra.core.Item
import ephyra.core.Kind

/** What Home shows. The first of the [rows] is on its first screen, below [featured]. None of them is empty */
data class Home(val featured: Featured?, val rows: List<HomeRow>)

/** What Home opens with. For an episode, [about] is its series and [play] is the episode. Otherwise they are the same */
data class Featured(val about: Item, val play: Item)

data class HomeRow(val title: RowTitle, val items: List<Item>)

/** What a row is called. The app puts it into words */
sealed interface RowTitle {
    data object ContinueWatching : RowTitle
    data class Added(val kind: Kind) : RowTitle
    data class Genre(val name: String, val kind: Kind) : RowTitle
}

package ephyra.shared.features

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Sort

/** What a row is called. The app puts it into words */
sealed interface HomeRowType {
    data object ContinueWatching : HomeRowType
    data class RecentlyAdded(override val kind: Kind) : ByKind
    data class Genre(val name: String, override val kind: Kind) : ByKind

    /** A row with the newest items of one kind */
    sealed interface ByKind : HomeRowType {
        val kind: Kind
    }
}

/** What such a row shows the start of */
fun HomeRowType.ByKind.filter() = Filter(kinds = listOf(kind), genre = (this as? HomeRowType.Genre)?.name, sort = Sort.ADDED)

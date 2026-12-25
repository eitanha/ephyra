package ephyra.shared.texts

import android.content.res.Resources
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.shared.R

/** Whether the cards have headings over them, one for each year */
val Sort.hasHeadings get() = this == Sort.YEAR

/** What the user reads on the pages with all items of one [kind], in their language */
class BrowseTexts(private val resources: Resources, private val kind: Kind) {
    private val items = ItemTexts(resources)

    fun card(item: Item) = items.short(item)

    /** Such as "Name A–Z · 28 shows" */
    fun sorted(sort: Sort, count: Int?) = line(sort(sort), count?.let(::count))

    fun count(count: Int): String =
        resources.getQuantityString(if (isMovies) R.plurals.browse_movies else R.plurals.browse_shows, count, count)

    fun sort(sort: Sort): String = resources.getString(
        when (sort) {
            Sort.NAME -> R.string.browse_by_name
            Sort.YEAR -> R.string.browse_by_year
            Sort.ADDED -> R.string.browse_by_added
        },
    )

    /** Over the cards of one year */
    fun heading(item: Item, sort: Sort): String? =
        if (sort.hasHeadings) item.year?.toString() ?: resources.getString(R.string.browse_no_year) else null

    val noMatch: String get() = resources.getString(if (isMovies) R.string.browse_no_movies_match else R.string.browse_no_shows_match)
    val nothing: String get() = resources.getString(if (isMovies) R.string.browse_no_movies else R.string.browse_no_shows)

    private val isMovies get() = kind == Kind.MOVIE
}

package ephyra.shared.texts

import android.content.res.Resources
import ephyra.core.Kind
import ephyra.shared.R
import ephyra.shared.home.RowTitle

/** What the rows of Home are called, in the user's language */
class RowTexts(private val resources: Resources) {
    fun title(row: RowTitle): String = when (row) {
        RowTitle.ContinueWatching -> resources.getString(R.string.row_continue_watching)
        is RowTitle.Added -> resources.getString(row.kind.pick(R.string.row_added_movies, R.string.row_added_shows))
        is RowTitle.Genre -> resources.getString(row.kind.pick(R.string.row_genre_movies, R.string.row_genre_shows), row.name)
    }

    private fun Kind.pick(movies: Int, shows: Int) = if (this == Kind.MOVIE) movies else shows
}

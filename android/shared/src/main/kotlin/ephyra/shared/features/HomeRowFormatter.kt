package ephyra.shared.features

import android.content.res.Resources
import ephyra.core.Kind
import ephyra.shared.R

/** What the rows of Home are called, in the user's language */
class HomeRowFormatter(private val resources: Resources) {
    fun title(type: HomeRowType): String = when (type) {
        HomeRowType.ContinueWatching -> resources.getString(R.string.row_continue_watching)
        is HomeRowType.RecentlyAdded -> resources.getString(type.kind.select(R.string.row_added_movies, R.string.row_added_shows))
        is HomeRowType.Genre -> resources.getString(type.kind.select(R.string.row_genre_movies, R.string.row_genre_shows), type.name)
    }

    private fun Kind.select(movies: Int, shows: Int) = if (this == Kind.MOVIE) movies else shows
}

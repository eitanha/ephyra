package ephyra.tv.home

import android.content.res.Resources
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.shared.home.RowTitle
import ephyra.tv.R
import ephyra.tv.components.ItemTexts

/** What the user reads on Home, in their language */
class HomeTexts(private val resources: Resources) {
    private val items = ItemTexts(resources)

    fun row(title: RowTitle): String = when (title) {
        RowTitle.ContinueWatching -> resources.getString(R.string.row_continue_watching)
        is RowTitle.Added -> resources.getString(ofKind(title.kind, R.string.row_added_movies, R.string.row_added_shows))
        is RowTitle.Genre -> resources.getString(ofKind(title.kind, R.string.row_genre_movies, R.string.row_genre_shows), title.name)
    }

    /** What the button plays, such as "Resume S5 · E9" */
    fun play(item: Item): String {
        if (item.positionMs == 0UL) return resources.getString(R.string.home_play)

        val episode = items.episode(item) ?: return resources.getString(R.string.home_resume)
        return resources.getString(R.string.home_resume_episode, episode)
    }

    /** For screen readers, which cannot see the cards */
    fun card(item: Item, withProgress: Boolean): String {
        val name = items.title(item)
        val more = if (withProgress) items.progress(item) else items.facts(item)
        return if (more.isEmpty()) name else resources.getString(R.string.home_card, name, more)
    }

    /** The current row and the card in it, for the same */
    fun selected(row: String, item: Item?): String =
        if (item == null) row else resources.getString(R.string.home_card, row, card(item, withProgress = false))

    private fun ofKind(kind: Kind, movies: Int, shows: Int) = if (kind == Kind.MOVIE) movies else shows
}

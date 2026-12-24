package ephyra.tv.components

import android.content.res.Resources
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.tv.R

private const val MINUTE = 60_000L
private const val DOT = " · "

/** What the user reads about an item, in their language */
class ItemTexts(private val resources: Resources) {

    /** An episode goes by the name of its series */
    fun title(item: Item) = item.series ?: item.name

    /** Such as "2008–2013 · TV-MA · 5 seasons · Crime, Drama" */
    fun facts(item: Item) = line(
        years(item),
        item.rating,
        item.seasons?.toInt()?.let { resources.getQuantityString(R.plurals.item_seasons, it, it) },
        item.lengthMs?.takeIf { item.kind == Kind.MOVIE }?.let { length(it.toLong()) },
        item.genres.take(2).joinToString().ifEmpty { null },
    )

    /** Such as "S5 · E9", when it is an episode */
    fun episode(item: Item): String? {
        val season = item.season?.toInt() ?: return null
        val episode = item.episode?.toInt() ?: return null
        return resources.getString(R.string.item_episode, season, episode)
    }

    /** Such as "S5 · E9 · 31 min left" */
    fun progress(item: Item) = line(episode(item), left(item))

    private fun left(item: Item): String? {
        val whole = item.lengthMs?.toLong() ?: return null
        val left = whole - item.positionMs.toLong()
        return if (left <= 0) null else resources.getString(R.string.item_left, length(left))
    }

    private fun years(item: Item): String? {
        val first = item.year?.toInt() ?: return null
        val last = item.lastYear?.toInt()
        return if (last == null || last == first) "$first" else resources.getString(R.string.item_years, first, last)
    }

    /** Rounded up, so that something short never takes 0 minutes */
    private fun length(ms: Long): String {
        val minutes = ((ms + MINUTE - 1) / MINUTE).toInt()
        val hours = minutes / 60
        return when (hours) {
            0 -> resources.getString(R.string.item_minutes, minutes)
            else -> resources.getString(R.string.item_hours, hours, minutes % 60)
        }
    }

    private fun line(vararg parts: String?) = parts.filterNotNull().filter { it.isNotEmpty() }.joinToString(DOT)
}

package ephyra.shared.ui.format

import android.content.res.Resources
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.shared.R

private const val MINUTE = 60_000L
private const val DOT = " · "

/** Puts the parts of a line together that there are */
fun joinParts(vararg parts: String?) = parts.filterNotNull().filter { it.isNotEmpty() }.joinToString(DOT)

/** What the user reads about an item, in their language */
class ItemFormatter(private val resources: Resources) {

    /** On the last card of a row that has more */
    val seeAll: String get() = resources.getString(R.string.browse_see_all)

    /** An episode goes by the name of its series */
    fun title(item: Item) = item.seriesName ?: item.name

    /** Such as "2008–2013 · TV-MA · 5 seasons · Crime, Drama" */
    fun facts(item: Item) = joinParts(
        years(item),
        item.rating,
        item.seasonCount?.toInt()?.let { resources.getQuantityString(R.plurals.item_seasons, it, it) },
        item.durationMs?.takeIf { item.kind == Kind.MOVIE }?.let { duration(it.toLong()) },
        item.genres.take(2).joinToString().ifEmpty { null },
    )

    /** Such as "2008 · 5 seasons" or "2014 · 1 h 52 min", for the line under a poster */
    fun summary(item: Item) = joinParts(
        item.year?.toString(),
        item.seasonCount?.toInt()?.let { resources.getQuantityString(R.plurals.item_seasons, it, it) },
        item.durationMs?.takeIf { item.kind == Kind.MOVIE }?.let { duration(it.toLong()) },
    )

    /** Such as "S5 · E9", when it is an episode */
    fun episodeNumber(item: Item): String? {
        val season = item.seasonNumber?.toInt() ?: return null
        val episode = item.episodeNumber?.toInt() ?: return null
        return resources.getString(R.string.item_episode, season, episode)
    }

    /** Such as "S5 · E9 · 31 min left", or "S5 · E9 · 48 min" when it was not started */
    fun progress(item: Item) = joinParts(episodeNumber(item), remainingDuration(item))

    /** Such as "9. Blood Money", in a list of its season */
    fun episodeTitle(episode: Item): String {
        val number = episode.episodeNumber?.toInt() ?: return episode.name
        return resources.getString(R.string.item_episode_title, number, episode.name)
    }

    /** What is left of it, such as "31 min left", or how long it is when it was not started */
    fun remainingDuration(item: Item) = if (item.positionMs > 0UL) remaining(item) else item.durationMs?.let { duration(it.toLong()) }

    /** What the button plays, such as "Resume S5 · E9". [withEpisode] is for where the page does not say which */
    fun playButton(item: Item, withEpisode: Boolean = true): String {
        val episode = if (withEpisode) episodeNumber(item) else null
        return when {
            item.positionMs > 0UL && episode != null -> resources.getString(R.string.resume_episode, episode)
            item.positionMs > 0UL -> resources.getString(R.string.resume)
            episode != null -> resources.getString(R.string.play_episode, episode)
            else -> resources.getString(R.string.play)
        }
    }

    /** Such as "31 min left" */
    fun remaining(item: Item): String? {
        val whole = item.durationMs?.toLong() ?: return null
        val left = whole - item.positionMs.toLong()
        return if (left <= 0) null else resources.getString(R.string.item_left, duration(left))
    }

    private fun years(item: Item): String? {
        val first = item.year?.toInt() ?: return null
        val last = item.lastYear?.toInt()
        return if (last == null || last == first) "$first" else resources.getString(R.string.item_years, first, last)
    }

    /** Such as "1 h 14 min". Rounded up, so that something short never takes 0 minutes */
    fun duration(ms: Long): String {
        val minutes = ((ms + MINUTE - 1) / MINUTE).toInt()
        val hours = minutes / 60
        return when (hours) {
            0 -> resources.getString(R.string.item_minutes, minutes)
            else -> resources.getString(R.string.item_hours, hours, minutes % 60)
        }
    }

}

/** How much of it is watched, from 0 to 1 */
fun Item.progress(): Float {
    val whole = durationMs?.toFloat()?.takeIf { it > 0 } ?: return 0f
    return (positionMs.toFloat() / whole).coerceAtMost(1f)
}

package ephyra.shared.ui.format

import android.content.res.Resources
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.shared.R
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toKotlinDuration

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
        item.duration?.takeIf { item.kind == Kind.MOVIE }?.let { duration(it.toKotlinDuration()) },
        item.genres.take(2).joinToString().ifEmpty { null },
    )

    /** Such as "2008 · 5 seasons" or "2014 · 1 h 52 min", for the line under a poster */
    fun summary(item: Item) = joinParts(
        item.year?.toString(),
        item.seasonCount?.toInt()?.let { resources.getQuantityString(R.plurals.item_seasons, it, it) },
        item.duration?.takeIf { item.kind == Kind.MOVIE }?.let { duration(it.toKotlinDuration()) },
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
    fun remainingDuration(item: Item) = if (item.isStarted) remaining(item) else item.duration?.let { duration(it.toKotlinDuration()) }

    /** What the button plays, such as "Resume S5 · E9". [withEpisode] is for where the page does not say which */
    fun playButton(item: Item, withEpisode: Boolean = true): String {
        val episode = if (withEpisode) episodeNumber(item) else null
        return when {
            item.isStarted && episode != null -> resources.getString(R.string.resume_episode, episode)
            item.isStarted -> resources.getString(R.string.resume)
            episode != null -> resources.getString(R.string.play_episode, episode)
            else -> resources.getString(R.string.play)
        }
    }

    /** Such as "31 min left" */
    fun remaining(item: Item): String? {
        val remaining = item.duration?.minus(item.position)?.toKotlinDuration() ?: return null
        return if (remaining.isPositive()) resources.getString(R.string.item_left, duration(remaining)) else null
    }

    private fun years(item: Item): String? {
        val first = item.year?.toInt() ?: return null
        val last = item.lastYear?.toInt()
        return if (last == null || last == first) "$first" else resources.getString(R.string.item_years, first, last)
    }

    /** Such as "1 h 14 min". Rounded up, so that something short never takes 0 minutes */
    fun duration(duration: Duration): String {
        val minutes = ceil(duration / 1.minutes).toInt()
        val hours = minutes / 60
        return when (hours) {
            0 -> resources.getString(R.string.item_minutes, minutes)
            else -> resources.getString(R.string.item_hours, hours, minutes % 60)
        }
    }

}

/** Whether the user has watched a part of it, and can go on from there */
val Item.isStarted get() = !position.isZero

/** How much of it is watched, from 0 to 1 */
fun Item.progress(): Float {
    val duration = duration?.toKotlinDuration()?.takeIf { it.isPositive() } ?: return 0f
    return (position.toKotlinDuration() / duration).toFloat().coerceAtMost(1f)
}

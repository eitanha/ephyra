package ephyra.shared.features.details

import android.content.res.Resources
import androidx.annotation.StringRes
import ephyra.core.Chapter
import ephyra.core.Details
import ephyra.core.Extra
import ephyra.core.ExtraKind
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Person
import ephyra.core.PersonJob
import ephyra.shared.R
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.format.formatTimestamp
import ephyra.shared.ui.format.joinParts
import java.text.NumberFormat
import kotlin.time.toKotlinDuration

/** What the user reads on Details besides About, in their language */
class DetailsFormatter(private val resources: Resources) {
    private val itemFormatter = ItemFormatter(resources)
    private val aboutFormatter = AboutFormatter(resources)
    private val scores = NumberFormat.getNumberInstance(resources.configuration.locales[0]).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }

    /** An episode says its day, where a movie or a series has its years */
    fun facts(details: Details): String {
        val item = details.item
        if (item.kind != Kind.EPISODE) return itemFormatter.facts(item)
        return joinParts(itemFormatter.episodeNumber(item), aboutFormatter.date(details.releaseDate), item.rating, duration(item))
    }

    fun score(score: Float): String = scores.format(score)

    /** [next] is what plays. Only a series has to say which episode that is */
    fun playButton(item: Item, next: Item) = itemFormatter.playButton(next, withEpisode = item.kind == Kind.SERIES)

    fun progress(item: Item, next: Item) = joinParts(next.name.takeIf { item.kind == Kind.SERIES }, remaining(next))

    /** Such as "31 min left" */
    fun remaining(next: Item) = itemFormatter.remaining(next)

    /** Such as "16 episodes · 8 left to watch" */
    fun episodeCount(episodes: List<Item>): String {
        if (episodes.isEmpty()) return ""

        val unwatched = episodes.count { !it.watched }
        val remaining = when (unwatched) {
            0 -> resources.getString(R.string.details_all_watched)
            else -> resources.getString(R.string.details_unwatched, unwatched)
        }
        return joinParts(resources.getQuantityString(R.plurals.item_episodes, episodes.size, episodes.size), remaining)
    }

    fun episodeTitle(episode: Item) = itemFormatter.episodeTitle(episode)

    fun episodeDetail(episode: Item, isCurrent: Boolean) =
        joinParts(resources.getString(R.string.details_this_episode).takeIf { isCurrent }, itemFormatter.remainingDuration(episode))

    /** Where the chapter starts, such as "0:14:32" */
    fun startTime(chapter: Chapter) = formatTimestamp(chapter.start.toKotlinDuration(), withHours = true)

    /** Such as "Trailer · 2 min" */
    fun extraDetail(extra: Extra) =
        joinParts(resources.getString(extra.kind.label()), extra.duration?.let { itemFormatter.duration(it.toKotlinDuration()) })

    /** Whom they play, or what they did */
    fun role(person: Person) = person.role ?: person.jobs.joinToString { resources.getString(it.label()) }

    private fun duration(item: Item) = item.duration?.let { itemFormatter.duration(it.toKotlinDuration()) }
}

@StringRes
private fun ExtraKind.label() = when (this) {
    ExtraKind.TRAILER -> R.string.extra_trailer
    ExtraKind.BEHIND_THE_SCENES -> R.string.extra_behind_the_scenes
    ExtraKind.DELETED_SCENE -> R.string.extra_deleted_scene
    ExtraKind.INTERVIEW -> R.string.extra_interview
    ExtraKind.SCENE -> R.string.extra_scene
    ExtraKind.CLIP -> R.string.extra_clip
    ExtraKind.FEATURETTE -> R.string.extra_featurette
    ExtraKind.SHORT -> R.string.extra_short
    ExtraKind.OTHER -> R.string.extra_other
}

@StringRes
private fun PersonJob.label() = when (this) {
    PersonJob.CREATOR -> R.string.job_creator
    PersonJob.DIRECTOR -> R.string.job_director
    PersonJob.WRITER -> R.string.job_writer
    PersonJob.PRODUCER -> R.string.job_producer
    PersonJob.COMPOSER -> R.string.job_composer
}

/** Such as "VG" for Vince Gilligan */
fun initials(name: String): String {
    val words = name.split(' ').filter { it.isNotEmpty() }
    return listOfNotNull(words.firstOrNull(), words.drop(1).lastOrNull()).joinToString("") { it.take(1).uppercase() }
}

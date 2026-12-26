package ephyra.shared.texts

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
import java.text.NumberFormat

/** What the user reads on Details besides About, in their language */
class DetailsTexts(private val resources: Resources) {
    private val items = ItemTexts(resources)
    private val about = AboutTexts(resources)
    private val scores = NumberFormat.getNumberInstance(resources.configuration.locales[0]).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }

    /** An episode says its day, where a movie or a series has its years */
    fun facts(details: Details): String {
        val item = details.item
        if (item.kind != Kind.EPISODE) return items.facts(item)
        return line(items.episode(item), about.day(details.releaseDate), item.rating, length(item))
    }

    fun score(score: Float): String = scores.format(score)

    /** [next] is what plays. Only a series has to say which episode that is */
    fun play(item: Item, next: Item) = items.play(next, withEpisode = item.kind == Kind.SERIES)

    fun progress(item: Item, next: Item) = line(next.name.takeIf { item.kind == Kind.SERIES }, left(next))

    /** Such as "31 min left" */
    fun left(next: Item) = items.left(next)

    /** Such as "16 episodes · 8 left to watch" */
    fun count(episodes: List<Item>): String {
        if (episodes.isEmpty()) return ""

        val unwatched = episodes.count { !it.watched }
        val left = when (unwatched) {
            0 -> resources.getString(R.string.details_all_watched)
            else -> resources.getString(R.string.details_unwatched, unwatched)
        }
        return line(resources.getQuantityString(R.plurals.item_episodes, episodes.size, episodes.size), left)
    }

    fun episodeTitle(episode: Item) = items.episodeTitle(episode)

    fun episodeDetail(episode: Item, current: Boolean) =
        line(resources.getString(R.string.details_this_episode).takeIf { current }, items.time(episode))

    /** Where the chapter starts, such as "0:14:32" */
    fun time(chapter: Chapter) = clock(chapter.startMs.toLong(), withHours = true)

    /** Such as "Trailer · 2 min" */
    fun extra(extra: Extra) = line(resources.getString(extra.kind.text()), extra.durationMs?.let { items.length(it.toLong()) })

    /** Whom they play, or what they did */
    fun role(person: Person) = person.role ?: person.jobs.joinToString { resources.getString(it.text()) }

    private fun length(item: Item) = item.durationMs?.let { items.length(it.toLong()) }
}

@StringRes
private fun ExtraKind.text() = when (this) {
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
private fun PersonJob.text() = when (this) {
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

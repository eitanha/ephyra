package ephyra.tv.details

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Chapter
import ephyra.core.Extra
import ephyra.core.Item
import ephyra.core.Person
import ephyra.shared.details.DetailsSection
import ephyra.shared.look.HeadAndShoulders
import ephyra.shared.texts.DetailsTexts
import ephyra.shared.texts.initials
import ephyra.shared.texts.progress
import ephyra.tv.components.CardContent
import ephyra.tv.components.CardLook
import ephyra.tv.ui.TextStyles

/** The kinds of cards on Details that only it has */
object DetailsLooks {
    val Episode = CardLook(DpSize(200.dp, 112.5.dp), withAbout = true)
    val Chapter = CardLook(DpSize(160.dp, 90.dp))
    val Extra = CardLook(DpSize(200.dp, 112.5.dp))
    val Person = CardLook(
        DpSize(100.dp, 100.dp),
        width = 112.dp,
        gap = 8.dp,
        round = true,
        title = TextStyles.PersonName,
        detail = TextStyles.PersonRole,
        change = HeadAndShoulders,
    )

    /** Null when it has no cards */
    fun of(section: DetailsSection) = when (section) {
        is DetailsSection.Seasons -> Episode
        is DetailsSection.Similar -> CardLook.Poster
        is DetailsSection.Chapters -> Chapter
        is DetailsSection.Cast -> Person
        is DetailsSection.Extras -> Extra
        DetailsSection.About -> null
    }
}

/** What the cards of each section show */
class DetailsCards(private val texts: DetailsTexts) {
    /** On the page of an episode, [page], that one has an outline */
    fun episode(episode: Item, page: Item): CardContent {
        val current = episode.id == page.id
        return CardContent(
            episode.id,
            texts.episodeTitle(episode),
            texts.episodeDetail(episode, current),
            episode.backdrop,
            about = episode.overview.orEmpty(),
            watched = episode.watched,
            progress = if (episode.positionMs > 0UL) episode.progress() else 0f,
            current = current,
        )
    }

    fun similar(item: Item) = CardContent(item.id, item.name, item.year?.toString().orEmpty(), item.poster)
    fun chapter(chapter: Chapter) = CardContent("${chapter.startMs}", chapter.name, texts.time(chapter), chapter.picture)
    fun extra(extra: Extra) = CardContent(extra.id, extra.name, texts.extra(extra), extra.picture, plays = true)

    fun person(person: Person, number: Int) =
        CardContent("$number ${person.name}", person.name, texts.role(person), person.picture, initials(person.name))
}

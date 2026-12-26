package ephyra.tv.details

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Chapter
import ephyra.core.Extra
import ephyra.core.Item
import ephyra.core.Person
import ephyra.shared.features.details.DetailsFormatter
import ephyra.shared.features.details.initials
import ephyra.shared.ui.components.PortraitCrop
import ephyra.shared.ui.format.isStarted
import ephyra.shared.ui.format.progress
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
        change = PortraitCrop,
    )
}

/** What the cards of each section show */
class DetailsCards(private val texts: DetailsFormatter) {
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
            progress = if (episode.isStarted) episode.progress() else 0f,
            current = current,
        )
    }

    fun similar(item: Item) = CardContent(item.id, item.name, item.year?.toString().orEmpty(), item.poster)
    fun chapter(chapter: Chapter) = CardContent("${chapter.start}", chapter.name, texts.startTime(chapter), chapter.image)
    fun extra(extra: Extra) = CardContent(extra.id, extra.name, texts.extraDetail(extra), extra.image, plays = true)

    fun person(person: Person, number: Int) =
        CardContent("$number ${person.name}", person.name, texts.role(person), person.image, initials(person.name))
}

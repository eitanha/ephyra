package ephyra.shared.features.details

import ephyra.core.Chapter
import ephyra.core.Extra
import ephyra.core.Item
import ephyra.core.Person
import ephyra.shared.features.SeasonEpisodes

/** What is below the top of a page */
sealed interface DetailsSection {
    /** The seasons of a series, and the episodes of one of them. The row opens at the card [initialIndex] */
    data class Seasons(val episodes: SeasonEpisodes, val initialIndex: Int) : DetailsSection

    data class Similar(val items: List<Item>) : DetailsSection

    data class Chapters(val chapters: List<Chapter>) : DetailsSection

    data class Cast(val people: List<Person>) : DetailsSection

    data class Extras(val extras: List<Extra>) : DetailsSection

    data object About : DetailsSection
}

/**
 * Those the page has something for, in their order. None comes after one that is not here yet, so nothing moves away when it comes.
 * [DetailsSection.About] is always the last
 */
fun DetailsPage.sections(): List<DetailsSection> = buildList {
    val episodes = episodes ?: return@buildList
    if (episodes.seasons.isNotEmpty()) {
        val nextIndex = episodes.episodes.orEmpty().indexOfFirst { it.id == playItem?.id }
        add(DetailsSection.Seasons(episodes, nextIndex.coerceAtLeast(0)))
    }

    val similar = similar ?: return@buildList
    if (similar.isNotEmpty()) add(DetailsSection.Similar(similar))
    if (details.chapters.isNotEmpty()) add(DetailsSection.Chapters(details.chapters))
    if (details.people.isNotEmpty()) add(DetailsSection.Cast(details.people))
    if (details.extras.isNotEmpty()) add(DetailsSection.Extras(details.extras))
    add(DetailsSection.About)
}

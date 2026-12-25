package ephyra.shared.details

import ephyra.core.Chapter
import ephyra.core.Extra
import ephyra.core.Image
import ephyra.core.Item
import ephyra.core.Person

/** What is below the top of a page, with what its cards show */
sealed interface DetailsSection {
    /** Those on its cards. Null until they are known */
    val pictures: List<Image?>?

    /** The card at which its row opens */
    val opensAt: Int get() = 0

    /** The seasons of a series, and the episodes of one of them */
    data class Seasons(val episodes: Episodes, override val opensAt: Int) : DetailsSection {
        override val pictures get() = episodes.items?.map { it.backdrop }
    }

    data class Similar(val items: List<Item>) : DetailsSection {
        override val pictures get() = items.map { it.poster }
    }

    data class Chapters(val chapters: List<Chapter>) : DetailsSection {
        override val pictures get() = chapters.map { it.picture }
    }

    data class Cast(val people: List<Person>) : DetailsSection {
        override val pictures get() = people.map { it.picture }
    }

    data class Extras(val extras: List<Extra>) : DetailsSection {
        override val pictures get() = extras.map { it.picture }
    }

    /** A text, without cards */
    data object About : DetailsSection {
        override val pictures get() = emptyList<Image?>()
    }
}

/**
 * Those the page has something for, in their order. None comes after one that is not here yet, so nothing moves away when it comes.
 * [DetailsSection.About] is always the last, so without it a part of the page is still missing.
 */
fun DetailsPage.sections(): List<DetailsSection> = buildList {
    val episodes = episodes ?: return@buildList
    if (episodes.seasons.isNotEmpty()) {
        val next = episodes.items.orEmpty().indexOfFirst { it.id == play?.id }
        add(DetailsSection.Seasons(episodes, next.coerceAtLeast(0)))
    }

    val similar = similar ?: return@buildList
    if (similar.isNotEmpty()) add(DetailsSection.Similar(similar))
    if (details.chapters.isNotEmpty()) add(DetailsSection.Chapters(details.chapters))
    if (details.people.isNotEmpty()) add(DetailsSection.Cast(details.people))
    if (details.extras.isNotEmpty()) add(DetailsSection.Extras(details.extras))
    add(DetailsSection.About)
}

package ephyra.shared.details

import ephyra.core.Image

enum class SectionKind { Episodes, Similar, Chapters, Cast, Extras, About }

/** What comes first below the top of a page: the [pictures] of its cards, and the card at which its row opens */
data class FirstSection(val kind: SectionKind, val pictures: List<Image?> = emptyList(), val opensAt: Int = 0)

/** Null while it is not known, because a part of the page is still missing. The sections are in the order in which both apps show them */
fun DetailsPage.firstSection(): FirstSection? {
    val episodes = episodes ?: return null
    if (episodes.seasons.isNotEmpty()) return episodes.items?.let { items ->
        val next = items.indexOfFirst { it.id == play?.id }.coerceAtLeast(0)
        FirstSection(SectionKind.Episodes, items.map { it.backdrop }, next)
    }

    val similar = similar ?: return null
    return when {
        similar.isNotEmpty() -> FirstSection(SectionKind.Similar, similar.map { it.poster })
        details.chapters.isNotEmpty() -> FirstSection(SectionKind.Chapters, details.chapters.map { it.picture })
        details.people.isNotEmpty() -> FirstSection(SectionKind.Cast, details.people.map { it.picture })
        details.extras.isNotEmpty() -> FirstSection(SectionKind.Extras, details.extras.map { it.picture })
        else -> FirstSection(SectionKind.About)
    }
}

package ephyra.shared.details

import ephyra.core.Image

enum class SectionKind { Episodes, Similar, Chapters, Cast, Extras, About }

/** The [pictures] on the cards of one section below the top of a page, and the card at which its row opens */
data class SectionPictures(val kind: SectionKind, val pictures: List<Image?> = emptyList(), val opensAt: Int = 0)

/**
 * Those of the sections that are known, in the order in which both apps show them. [SectionKind.About] is always the last, so without it
 * a part of the page is still missing
 */
fun DetailsPage.sectionPictures(): List<SectionPictures> = buildList {
    val episodes = episodes ?: return@buildList
    if (episodes.seasons.isNotEmpty()) {
        val items = episodes.items ?: return@buildList
        val next = items.indexOfFirst { it.id == play?.id }.coerceAtLeast(0)
        add(SectionPictures(SectionKind.Episodes, items.map { it.backdrop }, next))
    }

    val similar = similar ?: return@buildList
    if (similar.isNotEmpty()) add(SectionPictures(SectionKind.Similar, similar.map { it.poster }))
    if (details.chapters.isNotEmpty()) add(SectionPictures(SectionKind.Chapters, details.chapters.map { it.picture }))
    if (details.people.isNotEmpty()) add(SectionPictures(SectionKind.Cast, details.people.map { it.picture }))
    if (details.extras.isNotEmpty()) add(SectionPictures(SectionKind.Extras, details.extras.map { it.picture }))
    add(SectionPictures(SectionKind.About))
}

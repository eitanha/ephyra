package ephyra.shared.details

import ephyra.core.Details
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.MediaVersion
import ephyra.core.PlaybackTracks

/**
 * What the page of a movie, a series or an episode shows. [play] is the item itself, or a series' episode to go on with.
 *
 * [episodes] and [similar] are null until they are here. What such a page never has, is empty.
 */
data class DetailsPage(
    val details: Details,
    val play: Item?,
    val episodes: Episodes?,
    val similar: List<Item>?,
    val file: ChosenFile? = null,
)

/** The version and the tracks that will play. A series has none */
data class ChosenFile(val version: MediaVersion, val tracks: PlaybackTracks)

/**
 * The seasons of a series, and the episodes of the [current] one. Until those are here, [items] are the ones of the season
 * before, or null
 */
data class Episodes(val seasons: List<Item>, val current: Item?, val items: List<Item>?) {
    /** The season that the [items] are of. A season starts with the specials that aired in it, which say another one */
    val shown: ItemId? get() = items?.lastOrNull()?.seasonId

    companion object {
        val None = Episodes(emptyList(), null, emptyList())
    }
}

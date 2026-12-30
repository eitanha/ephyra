package ephyra.shared.features.details

import ephyra.core.Details
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.shared.features.SeasonEpisodes

/**
 * What the page of a movie, a series or an episode shows. [playItem] is the item itself, or a series' episode to go on with.
 *
 * [episodes] and [similar] are null until they are here. What such a page never has, is empty.
 */
data class DetailsPage(
    val details: Details,
    val playItem: Item?,
    val episodes: SeasonEpisodes?,
    val similar: List<Item>?,
    val media: SelectedMedia? = null,
)

/** The version and the tracks that will play. [selections] are only those that the user chose here. A series has none */
data class SelectedMedia(val version: MediaVersion, val tracks: PlaybackTracks, val selections: List<PlaybackSelection> = emptyList())

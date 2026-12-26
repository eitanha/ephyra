package ephyra.shared.features

import ephyra.core.ItemId
import ephyra.core.PlaybackTracks

/**
 * What the user wants to play. Without a [versionId] or [tracks], the core takes the ones of their account, and without
 * [startMs] it goes on where they stopped
 */
data class PlaybackRequest(
    val itemId: ItemId,
    val versionId: String? = null,
    val tracks: PlaybackTracks? = null,
    val startMs: ULong? = null,
)

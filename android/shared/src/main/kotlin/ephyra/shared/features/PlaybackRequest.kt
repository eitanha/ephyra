package ephyra.shared.features

import ephyra.core.ItemId
import ephyra.core.PlaybackTracks
import kotlin.time.Duration

/**
 * What the user wants to play. Without a [versionId] or [tracks], the core takes the ones of their account, and without
 * [start] it goes on where they stopped
 */
data class PlaybackRequest(
    val itemId: ItemId,
    val versionId: String? = null,
    val tracks: PlaybackTracks? = null,
    val start: Duration? = null,
)

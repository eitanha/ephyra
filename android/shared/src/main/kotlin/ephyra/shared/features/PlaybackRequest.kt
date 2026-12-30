package ephyra.shared.features

import ephyra.core.ItemId
import ephyra.core.PlaybackSelection
import kotlin.time.Duration

/**
 * What the user wants to play. Without a [versionId], the core takes the one of their account, and so it does for the
 * tracks that are not in [selections]. Without [start] it goes on where they stopped
 */
data class PlaybackRequest(
    val itemId: ItemId,
    val versionId: String? = null,
    val selections: List<PlaybackSelection> = emptyList(),
    val start: Duration? = null,
)

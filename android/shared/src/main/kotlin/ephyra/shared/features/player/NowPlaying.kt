package ephyra.shared.features.player

import ephyra.core.Chapter
import ephyra.core.Item
import ephyra.core.MediaVersion

/** What plays, the file of it, and the episodes before and after it */
data class NowPlaying(
    val item: Item,
    val version: MediaVersion,
    val chapters: List<Chapter>,
    val previous: Item?,
    val next: Item?,
    val hasEnded: Boolean = false,
)
